package com.miniclip.challenge.normalizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Map;
import org.apache.kafka.streams.StreamsConfig;
import org.junit.jupiter.api.Test;

class AppConfigTest {

  @Test
  void usesDefaultsWhenNothingIsSet() {
    AppConfig config = AppConfig.fromEnv(Map.of());

    assertEquals("localhost:29092", config.bootstrapServers());
    assertEquals("game-events", config.rawTopic());
    assertEquals("game-events-clean", config.cleanTopic());
    assertEquals("game-events-unknown", config.unknownTopic());
    assertEquals(6, config.streamThreads());
  }

  @Test
  void readsEveryVariable() {
    AppConfig config =
        AppConfig.fromEnv(
            Map.of(
                "KAFKA_BOOTSTRAP_SERVERS", "kafka:9092",
                "NORMALIZER_RAW_TOPIC", "r",
                "NORMALIZER_CLEAN_TOPIC", "c",
                "NORMALIZER_UNKNOWN_TOPIC", "u",
                "NORMALIZER_STREAM_THREADS", "3"));

    assertEquals(new AppConfig("kafka:9092", "r", "c", "u", 3), config);
  }

  @Test
  void rejectsAThreadCountThatIsNotAPositiveInteger() {
    for (String bad : new String[] {"0", "-1", "x", "1.5"}) {
      assertThrows(
          IllegalArgumentException.class,
          () -> AppConfig.fromEnv(Map.of("NORMALIZER_STREAM_THREADS", bad)));
    }
    assertEquals(6, AppConfig.fromEnv(Map.of("NORMALIZER_STREAM_THREADS", " ")).streamThreads());
  }

  @Test
  void streamsRunnerUsesExactlyOnceAndSingleReplicaInternalTopics() {
    var props = StreamsRunner.properties(AppConfig.fromEnv(Map.of()), "app");

    assertEquals(
        StreamsConfig.EXACTLY_ONCE_V2, props.get(StreamsConfig.PROCESSING_GUARANTEE_CONFIG));
    assertEquals("app", props.get(StreamsConfig.APPLICATION_ID_CONFIG));
    assertEquals(1, props.get(StreamsConfig.REPLICATION_FACTOR_CONFIG));
    assertEquals(6, props.get(StreamsConfig.NUM_STREAM_THREADS_CONFIG));
  }
}
