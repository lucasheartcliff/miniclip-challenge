package com.miniclip.challenge.streaming;

import org.apache.spark.sql.streaming.StateOperatorProgress;
import org.apache.spark.sql.streaming.StreamingQueryProgress;

/** Counts the events Spark dropped because they were later than the watermark. */
public final class DroppedEvents {

  private DroppedEvents() {}

  /**
   * Rows dropped for being later than the watermark in one micro-batch.
   *
   * @param progress progress of a micro-batch
   * @return the number of rows dropped by every stateful operator of the query
   */
  public static long in(StreamingQueryProgress progress) {
    long dropped = 0;
    for (StateOperatorProgress operator : progress.stateOperators()) {
      dropped += operator.numRowsDroppedByWatermark();
    }
    return dropped;
  }
}
