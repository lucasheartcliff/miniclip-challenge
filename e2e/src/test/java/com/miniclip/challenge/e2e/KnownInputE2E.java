package com.miniclip.challenge.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniclip.challenge.e2e.Kafka.Message;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * A fixed set of events through the real stack, with hand-computed results (E2E-3, E2E-4, E2E-5,
 * E2E-6, E2E-9). The generator is not started: the only events are the ones published here.
 */
class KnownInputE2E {

  private static final Duration TIMEOUT = Duration.ofMinutes(3);
  private static final ObjectMapper JSON = new ObjectMapper();

  private static Stack stack;
  private static Kafka kafka;
  private static Output output;
  private static List<Message> clean;
  private static List<Message> unknown;

  @BeforeAll
  static void runScenario() {
    stack = new Stack("known-input", Map.of(), "kafka", "normalizer", "streaming-aggregator");
    stack.start();
    kafka = new Kafka(stack.bootstrapServers());

    // The init events must be on the clean topic before the activity is published, so that every
    // micro-batch that sees a purchase or a match has already seen the country of its users.
    kafka.publish("game-events", KnownScenario.inits());
    kafka.awaitCount("game-events-clean", KnownScenario.INITS_CLEAN, TIMEOUT);
    unknown = kafka.awaitCount("game-events-unknown", KnownScenario.DIRTY, TIMEOUT);

    kafka.publish("game-events", KnownScenario.activity());
    kafka.awaitCount("game-events-clean", KnownScenario.INITS_CLEAN + 8, TIMEOUT);

    kafka.publish("game-events", KnownScenario.closer());
    clean = kafka.awaitCount("game-events-clean", KnownScenario.CLEAN_TOTAL, TIMEOUT);

    stack.runBatch(KnownScenario.DAY.toString());
    output = KnownScenario.awaitOutput(stack, 2, 3, 3);
  }

  @AfterAll
  static void tearDown() {
    if (stack != null) {
      stack.close();
    }
  }

  /** E2E-3: known input gives exactly the hand-computed daily and per-minute rows. */
  @Test
  void e2e3_knownInputGivesTheExpectedRows() {
    KnownScenario.assertExpected(output);
  }

  /**
   * E2E-4: the per-minute totals equal totals computed independently from the clean topic, using
   * only the minutes the job has closed.
   */
  @Test
  void e2e4_perMinuteTotalsEqualTheTotalsFromTheCleanTopic() {
    Set<Instant> closedMinutes =
        output.global().stream().map(Output.Global::minute).collect(Collectors.toSet());
    long purchases = 0;
    BigDecimal revenue = BigDecimal.ZERO;
    for (Message message : clean) {
      JsonNode event = parse(message.value());
      Instant minute =
          Instant.ofEpochMilli(event.get("time").asLong())
              .truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
      if ("in-app-purchase".equals(event.get("event-type").asText())
          && closedMinutes.contains(minute)) {
        purchases++;
        revenue = revenue.add(event.get("purchase_value").decimalValue());
      }
    }
    assertEquals(purchases, output.global().stream().mapToLong(Output.Global::purchases).sum());
    assertEquals(
        0,
        revenue.compareTo(
            output.global().stream()
                .map(Output.Global::revenue)
                .reduce(BigDecimal.ZERO, BigDecimal::add)));
  }

  /** E2E-5: dirty events are in the unknown topic with their reason, and in no report. */
  @Test
  void e2e5_dirtyEventsNeverReachTheReports() {
    Map<String, String> reasonByKey =
        unknown.stream().collect(Collectors.toMap(Message::key, Message::reason));
    assertEquals(
        Map.of("dirty-1", "schema-invalid", "dirty-2", "unmapped-id", "dirty-3", "malformed"),
        reasonByKey);
    assertEquals(
        "this is not json {",
        unknown.stream().filter(m -> m.key().equals("dirty-3")).findFirst().orElseThrow().value());
    assertTrue(
        clean.stream().noneMatch(m -> m.value().contains("dirty-")),
        "no dirty event on the clean topic");
    // The dirty purchase (9.99) and the dirty init (country ZZ) would change these rows.
    assertEquals(new BigDecimal("0.30"), output.global().get(0).revenue());
    assertTrue(
        output.byCountry().stream()
            .allMatch(r -> Set.of("BRAZIL", "UNITED STATES").contains(r.countryName())));
    assertTrue(
        output.daily().stream()
            .allMatch(r -> Set.of("BRAZIL", "UNITED STATES").contains(r.countryName())));
  }

  /**
   * E2E-6: a purchase or a match of a user with no init counts in the global minute dataset and in
   * no country row.
   */
  @Test
  void e2e6_usersWithoutInitAreNotInTheCountryDatasets() {
    // u4 has no init: its 5.00 purchase is in the global revenue of m1 (5.20 = 0.20 + 5.00) ...
    assertEquals(new BigDecimal("5.20"), output.global().get(1).revenue());
    // ... and country revenue only holds purchases of users with a known country.
    BigDecimal countryRevenue =
        output.byCountry().stream()
            .map(Output.Country::revenue)
            .reduce(BigDecimal.ZERO, BigDecimal::add);
    assertEquals(0, new BigDecimal("0.50").compareTo(countryRevenue));
    assertTrue(output.byCountry().stream().noneMatch(r -> r.countryName() == null));
    assertTrue(
        output.byCountry().stream().noneMatch(r -> r.countryName().equalsIgnoreCase("UNKNOWN")));
  }

  /** E2E-9: a user with init in BR shows up as BRAZIL in the daily, revenue and match datasets. */
  @Test
  void e2e9_countryNameIsUsedInEveryDataset() {
    assertTrue(output.daily().stream().anyMatch(r -> r.countryName().equals("BRAZIL")));
    assertTrue(
        output.byCountry().stream()
            .anyMatch(r -> r.countryName().equals("BRAZIL") && r.revenue().signum() > 0));
    assertTrue(
        output.byCountry().stream()
            .anyMatch(r -> r.countryName().equals("BRAZIL") && r.matches() > 0));
    assertFalse(output.daily().stream().anyMatch(r -> r.countryName().equals("BR")));
    assertFalse(output.byCountry().stream().anyMatch(r -> r.countryName().equals("BR")));
  }

  private static JsonNode parse(String json) {
    try {
      return JSON.readTree(json);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
