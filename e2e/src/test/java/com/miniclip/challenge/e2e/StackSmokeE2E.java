package com.miniclip.challenge.e2e;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

/**
 * The whole stack with the generator running at a low rate (20 events/s): every service starts
 * (E2E-1) and generated events flow to both Parquet datasets (E2E-2).
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class StackSmokeE2E {

  private static final List<String> SERVICES =
      List.of("kafka", "generator", "normalizer", "streaming-aggregator");

  private static Stack stack;
  private static Kafka kafka;

  @BeforeAll
  static void start() {
    // A 10 second watermark makes the first minutes close about a minute after they start.
    stack =
        new Stack(
            "stack-smoke",
            Map.of("STREAMING_WATERMARK_SECONDS", "10"),
            "kafka",
            "generator",
            "normalizer",
            "streaming-aggregator");
    stack.start();
    kafka = new Kafka(stack.bootstrapServers());
  }

  @AfterAll
  static void stop() {
    if (stack != null) {
      stack.close();
    }
  }

  /**
   * E2E-1: after {@code docker compose up} every service is running, the broker is healthy and no
   * container restarted. Only Kafka has a health check in the compose file, so for the others
   * "healthy" means running and not restarting for a while; E2E-2 proves they work.
   */
  @Test
  @Order(1)
  void e2e1_everyServiceIsUpAndStaysUp() {
    Wait.pause(Duration.ofSeconds(20)); // gives a crash loop time to show in the restart count
    for (String service : SERVICES) {
      assertTrue(stack.isRunning(service), service + " is running");
      assertEquals(0, stack.restartCount(service), service + " did not restart");
    }
  }

  /**
   * E2E-2: generated events reach the clean topic, and both Parquet datasets get rows within a
   * bounded time; the daily batch of today then reads them.
   */
  @Test
  @Order(2)
  void e2e2_generatedEventsReachBothParquetDatasetsAndTheBatch() {
    Wait.until(
        "events on game-events-clean",
        Duration.ofMinutes(2),
        () -> kafka.count("game-events-clean") > 0 ? Optional.of(true) : Optional.empty());

    Output output =
        Wait.until(
            "rows in minute_global and minute_by_country",
            Duration.ofMinutes(6),
            () -> {
              Output snapshot = Output.read(stack.copyOutput());
              boolean ready = !snapshot.global().isEmpty() && !snapshot.byCountry().isEmpty();
              return ready ? Optional.of(snapshot) : Optional.empty();
            });
    assertTrue(output.global().stream().allMatch(r -> r.purchases() >= 0 && r.distinctUsers() > 0));
    assertTrue(output.byCountry().stream().noneMatch(r -> r.countryName().length() == 2));

    stack.runBatch(LocalDate.now(ZoneOffset.UTC).toString());
    Output withDaily = Output.read(stack.copyOutput());
    assertFalse(withDaily.daily().isEmpty(), "the daily batch wrote rows");
    assertTrue(
        withDaily.daily().stream()
            .allMatch(r -> r.countryName().equals(r.countryName().toUpperCase())));
  }
}
