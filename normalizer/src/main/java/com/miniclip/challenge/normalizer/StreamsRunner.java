package com.miniclip.challenge.normalizer;

import com.miniclip.challenge.common.schema.EventSchemaValidator;
import java.util.Properties;
import org.apache.kafka.streams.KafkaStreams;
import org.apache.kafka.streams.StreamsConfig;

/** Builds and configures the Kafka Streams application. */
public final class StreamsRunner {

  private StreamsRunner() {}

  /**
   * Streams settings: exactly-once processing (ADR 0006), one stream thread per partition, and
   * single-replica internal topics because the local broker is a single node.
   *
   * @param config service settings
   * @param applicationId consumer group and state identity; restarts must reuse it
   * @return the properties
   */
  public static Properties properties(AppConfig config, String applicationId) {
    Properties props = new Properties();
    props.put(StreamsConfig.APPLICATION_ID_CONFIG, applicationId);
    props.put(StreamsConfig.BOOTSTRAP_SERVERS_CONFIG, config.bootstrapServers());
    props.put(StreamsConfig.PROCESSING_GUARANTEE_CONFIG, StreamsConfig.EXACTLY_ONCE_V2);
    props.put(StreamsConfig.NUM_STREAM_THREADS_CONFIG, config.streamThreads());
    props.put(StreamsConfig.REPLICATION_FACTOR_CONFIG, 1);
    return props;
  }

  /**
   * Creates the application with the rules and mappings the settings name ({@link RulesLoader}) and
   * the standard schemas. The rules are checked against the clean-event contract first ({@link
   * ContractSelfTest}).
   *
   * @param config service settings
   * @param applicationId consumer group identity
   * @param stats counters updated as events are routed
   * @return a Kafka Streams instance, not started
   * @throws IllegalStateException when the rules break the clean-event contract or a rules file or
   *     mappings directory cannot be used
   * @throws IllegalArgumentException when a rule or a mapping is invalid
   */
  public static KafkaStreams create(AppConfig config, String applicationId, RoutingStats stats) {
    return new KafkaStreams(
        NormalizerTopology.build(
            config.rawTopic(),
            config.cleanTopic(),
            config.unknownTopic(),
            EventSchemaValidator.fromClasspath(),
            ContractSelfTest.verified(RulesLoader.load(config.rulesFile(), config.mappingsDir())),
            stats),
        properties(config, applicationId));
  }
}
