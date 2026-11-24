package com.miniclip.challenge.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.miniclip.challenge.e2e.Kafka.Out;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * A fixed input with hand-computed output, shared by the known-input and resilience tests.
 *
 * <p>All events are on 2026-01-10 (UTC). Minutes are 10:00 (m0) and 10:01 (m1). The watermark of
 * the stack is the default of 120 seconds, wider than the 70 seconds the events span, so the order
 * in which micro-batches pick them up cannot drop any. A last purchase at 10:10 moves the watermark
 * past m0 and m1 so both are written; its own minute stays open and has no row.
 *
 * <pre>
 * m0  init u1 BR android, init u2 BR android, init u3 US android, init u1 again (same combination)
 *     purchase u1 0.10, purchase u2 0.20
 * m1  init u3 US ios, purchase u3 0.20, purchase u4 5.00 (u4 never sent init)
 *     match u1-u3 (BR, US), match u1-u2 (BR, BR), match u4-u2 (unknown, BR)
 * </pre>
 */
final class KnownScenario {

  static final LocalDate DAY = LocalDate.parse("2026-01-10");
  static final Instant M0 = Instant.parse("2026-01-10T10:00:00Z");
  static final Instant M1 = Instant.parse("2026-01-10T10:01:00Z");

  /** Events of the first phase: the country of the users, and three dirty events. */
  static final int INITS_CLEAN = 4;

  static final int DIRTY = 3;

  /** Valid events that reach the clean topic. */
  static final int CLEAN_TOTAL = 13;

  private KnownScenario() {}

  private static Instant at(int minute, int second) {
    return Instant.parse("2026-01-10T10:00:00Z").plusSeconds(minute * 60L + second);
  }

  /** Phase 1: {@code init} events and the dirty events (schema-invalid, unmapped, malformed). */
  static List<Out> inits() {
    return List.of(
        Events.init(at(0, 5), "u1", "BR", "android"),
        Events.init(at(0, 10), "u2", "BR", "android"),
        Events.init(at(0, 20), "u3", "US", "android"),
        Events.init(at(0, 30), "u1", "BR", "android"),
        // schema-invalid: a purchase without product-id
        new Out(
            "dirty-1",
            "{\"event-type\":\"in-app-purchase\",\"time\":%d,\"user-id\":\"dirty-1\",\"purchase_value\":9.99}"
                .formatted(at(0, 45).toEpochMilli())),
        // unmapped-id: ZZ is not an ISO 3166-1 code
        Events.init(at(0, 46), "dirty-2", "ZZ", "android"),
        // malformed: not JSON
        new Out("dirty-3", "this is not json {"));
  }

  /** Phase 2, first half: three purchases and the second {@code init} of u3. */
  static List<Out> activityFirstHalf() {
    return List.of(
        Events.purchase(at(0, 40), "u1", "0.10"),
        Events.purchase(at(0, 50), "u2", "0.20"),
        Events.init(at(1, 5), "u3", "US", "ios"),
        Events.purchase(at(1, 10), "u3", "0.20"));
  }

  /** Phase 2, second half: a purchase of a user with no init and three matches. */
  static List<Out> activitySecondHalf() {
    return List.of(
        Events.purchase(at(1, 15), "u4", "5.00"),
        Events.match(at(1, 20), "u1", "u3"),
        Events.match(at(1, 40), "u1", "u2"),
        Events.match(at(1, 50), "u4", "u2"));
  }

  /** Phase 3: moves the watermark past m0 and m1. */
  static List<Out> closer() {
    return List.of(Events.purchase(at(10, 0), "u1", "1.00"));
  }

  static List<Out> activity() {
    return java.util.stream.Stream.concat(
            activityFirstHalf().stream(), activitySecondHalf().stream())
        .toList();
  }

  /** Polls until the stack's Parquet output holds the expected number of rows, then returns it. */
  static Output awaitOutput(Stack stack, int global, int byCountry, int daily) {
    java.util.concurrent.atomic.AtomicReference<String> lastSeen =
        new java.util.concurrent.atomic.AtomicReference<>("nothing was read");
    try {
      return Wait.until(
          "Parquet output with %d global, %d country and %d daily rows"
              .formatted(global, byCountry, daily),
          Duration.ofMinutes(4),
          () -> {
            Output output = Output.read(stack.copyOutput());
            lastSeen.set(
                "%d global, %d country, %d daily rows%nglobal=%s%ncountry=%s%ndaily=%s"
                    .formatted(
                        output.global().size(),
                        output.byCountry().size(),
                        output.daily().size(),
                        output.global(),
                        output.byCountry(),
                        output.daily()));
            boolean ready =
                output.global().size() == global
                    && output.byCountry().size() == byCountry
                    && output.daily().size() == daily;
            return ready ? Optional.of(output) : Optional.empty();
          });
    } catch (AssertionError e) {
      // Without this the failure only says "timed out", which does not tell which dataset is off.
      throw new AssertionError(e.getMessage() + "\nLast snapshot seen: " + lastSeen.get(), e);
    }
  }

  /** The hand-computed output, compared with what the stack wrote (E2E-3). */
  static void assertExpected(Output output) {
    assertEquals(
        List.of(
            new Output.Global(M0, 2, new BigDecimal("0.30"), 3),
            new Output.Global(M1, 2, new BigDecimal("5.20"), 4)),
        output.global());
    assertEquals(
        List.of(
            new Output.Country(M0, "BRAZIL", new BigDecimal("0.30"), 0),
            new Output.Country(M1, "BRAZIL", new BigDecimal("0.00"), 3),
            new Output.Country(M1, "UNITED STATES", new BigDecimal("0.20"), 1)),
        output.byCountry());
    assertEquals(
        List.of(
            new Output.Daily(DAY, "BRAZIL", "ANDROID", 2),
            new Output.Daily(DAY, "UNITED STATES", "ANDROID", 1),
            new Output.Daily(DAY, "UNITED STATES", "IOS", 1)),
        output.daily());
  }
}
