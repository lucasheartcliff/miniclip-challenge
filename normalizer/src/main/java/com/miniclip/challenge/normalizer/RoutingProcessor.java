package com.miniclip.challenge.normalizer;

import com.fasterxml.jackson.databind.JsonNode;
import com.miniclip.challenge.common.Topics;
import com.miniclip.challenge.common.json.EventJson;
import com.miniclip.challenge.common.schema.EventSchemaValidator;
import com.miniclip.challenge.normalizer.rules.NormalizationResult;
import com.miniclip.challenge.normalizer.rules.Normalizer;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import org.apache.kafka.common.header.Headers;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.apache.kafka.streams.processor.api.Processor;
import org.apache.kafka.streams.processor.api.ProcessorContext;
import org.apache.kafka.streams.processor.api.Record;

/**
 * Sends each event to exactly one of two sinks: the clean sink with the cleaned payload, or the
 * unknown sink with the original bytes and a {@code reason} header (ADR 0005).
 *
 * <p>The value is read as raw bytes, so a payload that is not JSON never raises a deserialization
 * error that could stop the application: it is simply routed as {@code malformed}.
 */
final class RoutingProcessor implements Processor<byte[], byte[], byte[], byte[]> {

  static final String CLEAN_SINK = "clean-sink";
  static final String UNKNOWN_SINK = "unknown-sink";

  static final String MALFORMED = "malformed";
  static final String SCHEMA_INVALID = "schema-invalid";
  static final String PROCESSING_ERROR = "processing-error";

  private final EventSchemaValidator validator;
  private final Normalizer normalizer;
  private final RoutingStats stats;
  private ProcessorContext<byte[], byte[]> context;

  RoutingProcessor(EventSchemaValidator validator, Normalizer normalizer, RoutingStats stats) {
    this.validator = validator;
    this.normalizer = normalizer;
    this.stats = stats;
  }

  @Override
  public void init(ProcessorContext<byte[], byte[]> context) {
    this.context = context;
  }

  /** Where an event goes, decided before anything is sent. */
  private sealed interface Routing {
    /** The cleaned payload for the clean topic. */
    record Clean(byte[] value) implements Routing {}

    /** The event stays unchanged on the unknown topic, with this reason. */
    record Unknown(String reason) implements Routing {}
  }

  @Override
  public void process(Record<byte[], byte[]> record) {
    Routing routing;
    try {
      routing = decide(record.value());
    } catch (RuntimeException e) {
      // A bug or an input nobody foresaw must not stop the application: the same record would be
      // read again after every restart. The event is kept, unchanged, for inspection.
      routing = new Routing.Unknown(PROCESSING_ERROR);
    }
    // Sending happens outside the try block on purpose. An error from the Kafka Streams producer
    // (a failed earlier send, a fenced producer, a migrated task) must reach Streams, which has its
    // own recovery for it; turning it into "processing-error" would hide it and misroute the event.
    switch (routing) {
      case Routing.Clean clean -> {
        stats.clean();
        context.forward(record.withValue(clean.value()), CLEAN_SINK);
      }
      case Routing.Unknown unknown -> unknown(record, unknown.reason());
    }
  }

  private Routing decide(byte[] value) {
    JsonNode event = parse(value);
    if (event == null) {
      return new Routing.Unknown(MALFORMED);
    }
    if (!validator.validate(event).isValid()) {
      return new Routing.Unknown(SCHEMA_INVALID);
    }
    return switch (normalizer.normalize(event)) {
      case NormalizationResult.Clean clean -> new Routing.Clean(EventJson.toBytes(clean.event()));
      case NormalizationResult.Unknown unknown -> new Routing.Unknown(unknown.reason());
    };
  }

  /** The parsed event, or null when the payload is not JSON. */
  private static JsonNode parse(byte[] value) {
    if (value == null) {
      return null;
    }
    try {
      JsonNode node = EventJson.readTree(value);
      return node.isMissingNode() ? null : node;
    } catch (UncheckedIOException e) {
      return null;
    }
  }

  private void unknown(Record<byte[], byte[]> record, String reason) {
    stats.unknown(reason);
    Headers headers = new RecordHeaders(record.headers().toArray());
    headers.remove(Topics.REASON_HEADER);
    headers.add(Topics.REASON_HEADER, reason.getBytes(StandardCharsets.UTF_8));
    context.forward(record.withHeaders(headers), UNKNOWN_SINK);
  }
}
