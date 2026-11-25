package com.miniclip.challenge.streaming;

import com.miniclip.challenge.common.log.JsonLog;
import java.util.Map;
import org.apache.spark.sql.streaming.StreamingQueryListener;

/** Logs the progress of each query as JSON, including the events dropped as too late. */
public final class ProgressLogger extends StreamingQueryListener {

  private final JsonLog log;

  /**
   * Creates the listener.
   *
   * @param log where lines are written
   */
  public ProgressLogger(JsonLog log) {
    this.log = log;
  }

  @Override
  public void onQueryStarted(QueryStartedEvent event) {
    log.info("query started", Map.of("name", String.valueOf(event.name())));
  }

  @Override
  public void onQueryProgress(QueryProgressEvent event) {
    var progress = event.progress();
    if (progress.numInputRows() == 0) {
      return;
    }
    log.info(
        "progress",
        Map.of(
            "name", String.valueOf(progress.name()),
            "inputRows", progress.numInputRows(),
            "inputRowsPerSecond", progress.inputRowsPerSecond(),
            "droppedAsLate", DroppedEvents.in(progress)));
  }

  @Override
  public void onQueryTerminated(QueryTerminatedEvent event) {
    log.warn(
        "query terminated",
        Map.of("error", event.exception().isDefined() ? event.exception().get() : "none"));
  }
}
