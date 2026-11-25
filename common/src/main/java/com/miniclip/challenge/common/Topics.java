package com.miniclip.challenge.common;

/** Names of the Kafka topics of the pipeline (ADR 0003). */
public final class Topics {

  /** Raw events, as sent by the generator. */
  public static final String RAW = "game-events";

  /** Events after every data-quality rule was applied. */
  public static final String CLEAN = "game-events-clean";

  /** Events that could not be fully cleaned, kept unchanged with a {@code reason} header. */
  public static final String UNKNOWN = "game-events-unknown";

  /** Name of the record header that says why an event is in {@link #UNKNOWN}. */
  public static final String REASON_HEADER = "reason";

  private Topics() {}
}
