package com.miniclip.challenge.generator;

import com.miniclip.challenge.common.kafka.KafkaWait;
import com.miniclip.challenge.common.log.JsonLog;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.locks.LockSupport;

/** Entry point: waits for Kafka, then sends events at the configured rate until stopped. */
public final class Main {

  private Main() {}

  /**
   * Starts the service.
   *
   * @param args ignored; settings come from environment variables
   * @throws InterruptedException when interrupted while shutting down
   */
  public static void main(String[] args) throws InterruptedException {
    AppConfig config = AppConfig.fromEnv(System.getenv());
    Clock clock = Clock.systemUTC();
    JsonLog log = new JsonLog(System.out, clock, "generator");
    log.info(
        "starting",
        Map.of(
            "topic", config.topic(),
            "eventsPerSecond", config.eventsPerSecond(),
            "seed", config.simulation().seed()));

    KafkaWait.await(
        KafkaWait.brokerProbe(config.bootstrapServers()),
        Duration.ofMillis(500),
        Duration.ofSeconds(10),
        60,
        d -> sleep(d),
        attempt -> log.warn("kafka not reachable, retrying", Map.of("attempt", attempt)));

    StopFlag stop = new StopFlag();
    try (KafkaEventSink sink =
        new KafkaEventSink(KafkaEventSink.newProducer(config.bootstrapServers()), config.topic())) {
      // docker stop sends SIGTERM and the JVM exits as soon as the hooks end. The hook therefore
      // waits for this thread, which flushes the producer and sends the delayed events on close().
      Thread main = Thread.currentThread();
      Runtime.getRuntime()
          .addShutdownHook(
              new Thread(
                  () -> {
                    stop.request();
                    try {
                      main.join(Duration.ofSeconds(20).toMillis());
                    } catch (InterruptedException e) {
                      Thread.currentThread().interrupt();
                    }
                  }));
      Thread reporter = counterReporter(sink, log, stop);
      reporter.start();
      new EventLoop(
              new GameSimulator(config.simulation(), clock),
              sink,
              config.eventsPerSecond(),
              System::nanoTime,
              LockSupport::parkNanos)
          .run(stop::running);
      log.info("stopping", sink.counters());
    }
  }

  private static Thread counterReporter(KafkaEventSink sink, JsonLog log, StopFlag stop) {
    Thread reporter =
        new Thread(
            () -> {
              while (stop.running()) {
                sleep(Duration.ofSeconds(10));
                log.info(
                    "progress",
                    Map.of(
                        "sent", sink.counters().get("sent"),
                        "failed", sink.counters().get("failed"),
                        "lastError", sink.lastError()));
              }
            });
    reporter.setDaemon(true);
    return reporter;
  }

  private static void sleep(Duration duration) {
    try {
      Thread.sleep(duration.toMillis());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  /** Stop flag shared with the shutdown hook. */
  private static final class StopFlag {
    private volatile boolean running = true;

    boolean running() {
      return running;
    }

    void request() {
      running = false;
    }
  }
}
