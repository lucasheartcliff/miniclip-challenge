package com.miniclip.challenge.normalizer;

import com.miniclip.challenge.common.kafka.KafkaWait;
import com.miniclip.challenge.common.log.JsonLog;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import org.apache.kafka.streams.KafkaStreams;

/** Entry point: runs the normalizer until stopped and logs the routing counters every 10 s. */
public final class Main {

  private Main() {}

  /**
   * Starts the service.
   *
   * @param args ignored; settings come from environment variables
   * @throws InterruptedException when interrupted while waiting
   */
  public static void main(String[] args) throws InterruptedException {
    AppConfig config = AppConfig.fromEnv(System.getenv());
    JsonLog log = new JsonLog(System.out, Clock.systemUTC(), "normalizer");
    RoutingStats stats = new RoutingStats();
    // Kafka Streams goes to ERROR and stays dead when its source topic does not exist yet, and the
    // generator that creates it may start after this service, so wait for it first.
    KafkaWait.await(
        KafkaWait.topicProbe(config.bootstrapServers(), config.rawTopic()),
        Duration.ofSeconds(1),
        Duration.ofSeconds(10),
        120,
        d -> pause(d),
        attempt ->
            log.warn(
                "source topic not found, retrying",
                Map.of("topic", config.rawTopic(), "attempt", attempt)));
    KafkaStreams streams = StreamsRunner.create(config, "normalizer", stats);
    CountDownLatch stopped = new CountDownLatch(1);
    streams.setStateListener(
        (now, before) -> {
          log.info("state", Map.of("from", before.name(), "to", now.name()));
          if (now == KafkaStreams.State.ERROR) {
            // A dead Kafka Streams in a live JVM looks healthy to Docker. halt() skips the shutdown
            // hook, which would wait for the stream threads from inside one of them.
            log.warn("fatal error, exiting so that Docker restarts the service", Map.of());
            Runtime.getRuntime().halt(1);
          }
        });
    Runtime.getRuntime()
        .addShutdownHook(
            new Thread(
                () -> {
                  streams.close(Duration.ofSeconds(30));
                  stopped.countDown();
                }));
    log.info(
        "starting",
        Map.of(
            "raw", config.rawTopic(),
            "clean", config.cleanTopic(),
            "unknown", config.unknownTopic(),
            "threads", config.streamThreads()));
    streams.start();
    while (!stopped.await(10, java.util.concurrent.TimeUnit.SECONDS)) {
      log.info("progress", stats.snapshot());
    }
  }

  private static void pause(Duration duration) {
    try {
      Thread.sleep(duration.toMillis());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
