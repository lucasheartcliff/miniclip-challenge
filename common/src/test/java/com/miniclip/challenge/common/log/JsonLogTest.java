package com.miniclip.challenge.common.log;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** NF-2: logs are one JSON object per line. */
class JsonLogTest {

  @Test
  void writesOneJsonObjectPerLineWithTheFields() throws Exception {
    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
    JsonLog log =
        new JsonLog(
            new PrintStream(buffer, true, StandardCharsets.UTF_8),
            Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC),
            "generator");

    log.info("progress", Map.of("sent", 5));
    log.warn("retrying", Map.of("attempt", 2));

    String[] lines = buffer.toString(StandardCharsets.UTF_8).split("\n");
    assertEquals(2, lines.length);
    JsonNode first = new ObjectMapper().readTree(lines[0]);
    assertEquals("INFO", first.get("level").asText());
    assertEquals("generator", first.get("service").asText());
    assertEquals("progress", first.get("message").asText());
    assertEquals("2026-01-01T00:00:00Z", first.get("ts").asText());
    assertEquals(5, first.get("sent").asInt());
    assertEquals("WARN", new ObjectMapper().readTree(lines[1]).get("level").asText());
  }
}
