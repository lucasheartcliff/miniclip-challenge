package com.miniclip.challenge.normalizer;

import com.miniclip.challenge.common.schema.EventSchemaValidator;
import com.miniclip.challenge.normalizer.rules.Normalizer;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.streams.Topology;

/** The Kafka Streams topology: raw topic in, clean and unknown topics out. */
public final class NormalizerTopology {

  private NormalizerTopology() {}

  /**
   * Builds the topology.
   *
   * @param rawTopic topic to read
   * @param cleanTopic topic for events that passed every rule
   * @param unknownTopic topic for events that could not be cleaned
   * @param validator schema validator of the raw events
   * @param normalizer the data-quality rules
   * @param stats counters updated as events are routed
   * @return the topology
   */
  public static Topology build(
      String rawTopic,
      String cleanTopic,
      String unknownTopic,
      EventSchemaValidator validator,
      Normalizer normalizer,
      RoutingStats stats) {
    Topology topology = new Topology();
    topology.addSource(
        "raw-source", new ByteArrayDeserializer(), new ByteArrayDeserializer(), rawTopic);
    topology.addProcessor(
        "router", () -> new RoutingProcessor(validator, normalizer, stats), "raw-source");
    topology.addSink(
        RoutingProcessor.CLEAN_SINK,
        cleanTopic,
        new ByteArraySerializer(),
        new ByteArraySerializer(),
        "router");
    topology.addSink(
        RoutingProcessor.UNKNOWN_SINK,
        unknownTopic,
        new ByteArraySerializer(),
        new ByteArraySerializer(),
        "router");
    return topology;
  }
}
