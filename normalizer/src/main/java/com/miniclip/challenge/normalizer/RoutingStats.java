package com.miniclip.challenge.normalizer;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Counters of where events went, for the log: {@code clean} and one per {@code reason}. */
public final class RoutingStats {

  private final Map<String, AtomicLong> counts = new ConcurrentHashMap<>();

  /** Counts one event sent to the clean topic. */
  public void clean() {
    increment("clean");
  }

  /**
   * Counts one event sent to the unknown topic.
   *
   * @param reason why it is unknown
   */
  public void unknown(String reason) {
    increment("unknown." + reason);
  }

  private void increment(String key) {
    counts.computeIfAbsent(key, k -> new AtomicLong()).incrementAndGet();
  }

  /** A snapshot of the counters. */
  public Map<String, Long> snapshot() {
    Map<String, Long> copy = new java.util.TreeMap<>();
    counts.forEach((key, value) -> copy.put(key, value.get()));
    return copy;
  }
}
