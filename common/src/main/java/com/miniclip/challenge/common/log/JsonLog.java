package com.miniclip.challenge.common.log;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.PrintStream;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;

/** Writes one JSON object per line, so logs are structured. Never pass sensitive data to it. */
public final class JsonLog {

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private final PrintStream out;
  private final Clock clock;
  private final String service;

  /**
   * Creates a logger.
   *
   * @param out where lines are written
   * @param clock source of the timestamp
   * @param service name added to every line
   */
  public JsonLog(PrintStream out, Clock clock, String service) {
    this.out = out;
    this.clock = clock;
    this.service = service;
  }

  /**
   * Writes one line.
   *
   * @param level for example INFO or WARN
   * @param message what happened
   * @param fields extra key-value pairs, for example counters
   */
  public void log(String level, String message, Map<String, ?> fields) {
    Map<String, Object> line = new LinkedHashMap<>();
    line.put("ts", clock.instant().toString());
    line.put("level", level);
    line.put("service", service);
    line.put("message", message);
    line.putAll(fields);
    try {
      out.println(MAPPER.writeValueAsString(line));
    } catch (JsonProcessingException e) {
      out.println("{\"level\":\"ERROR\",\"message\":\"cannot serialize log line\"}");
    }
  }

  /** Writes an INFO line. */
  public void info(String message, Map<String, ?> fields) {
    log("INFO", message, fields);
  }

  /** Writes a WARN line. */
  public void warn(String message, Map<String, ?> fields) {
    log("WARN", message, fields);
  }
}
