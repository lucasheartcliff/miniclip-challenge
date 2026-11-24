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

  @Override
  public void process(Record<byte[], byte[]> record) {
    try {
      route(record);
    } catch (RuntimeException e) {
      // A bug or an input nobody foresaw must not stop the application: the same record would be
      // read again after every restart. The event is kept, unchanged, for inspection.
      unknown(record, PROCESSING_ERROR);
    }
  }

  private void route(Record<byte[], byte[]> record) {
    JsonNode event = parse(record.value());
    if (event == null) {
      unknown(record, MALFORMED);
    } else if (!validator.validate(event).isValid()) {
      unknown(record, SCHEMA_INVALID);
    } else {
      switch (normalizer.normalize(event)) {
        case NormalizationResult.Clean clean -> {
          stats.clean();
          context.forward(record.withValue(EventJson.toBytes(clean.event())), CLEAN_SINK);
        }
        case NormalizationResult.Unknown unknown -> unknown(record, unknown.reason());
      }
    }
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
