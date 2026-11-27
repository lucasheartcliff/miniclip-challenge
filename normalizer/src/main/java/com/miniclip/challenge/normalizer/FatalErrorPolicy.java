package com.miniclip.challenge.normalizer;

import com.miniclip.challenge.common.log.JsonLog;
import java.util.Map;
import org.apache.kafka.streams.KafkaStreams;

/**
 * A Kafka Streams application that reaches {@code ERROR} is dead, but its JVM stays alive, so
 * Docker sees a healthy container and never restarts it. This listener ends the process in that
 * case.
 */
final class FatalErrorPolicy implements KafkaStreams.StateListener {

  private final JsonLog log;
  private final Runnable halt;

  /**
   * Creates the listener.
   *
   * @param log where state changes are logged
   * @param halt ends the process at once ({@code Runtime.halt(1)} in production: the normal
   *     shutdown hook would wait for the stream threads from inside one of them)
   */
  FatalErrorPolicy(JsonLog log, Runnable halt) {
    this.log = log;
    this.halt = halt;
  }

  @Override
  public void onChange(KafkaStreams.State newState, KafkaStreams.State oldState) {
    log.info("state", Map.of("from", oldState.name(), "to", newState.name()));
    if (newState == KafkaStreams.State.ERROR) {
      log.warn("fatal error, exiting so that Docker restarts the service", Map.of());
      halt.run();
    }
  }
}
