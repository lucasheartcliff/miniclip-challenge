package com.miniclip.challenge.normalizer;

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
    KafkaStreams streams = StreamsRunner.create(config, "normalizer", stats);
    CountDownLatch stopped = new CountDownLatch(1);
    streams.setStateListener(
        (now, before) -> log.info("state", Map.of("from", before.name(), "to", now.name())));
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
}
