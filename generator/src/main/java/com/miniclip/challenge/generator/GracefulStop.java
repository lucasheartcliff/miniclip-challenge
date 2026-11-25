package com.miniclip.challenge.generator;

import java.time.Duration;

/**
 * What the shutdown hook runs on SIGTERM ({@code docker stop}): ask the main loop to stop, then
 * wait for the main thread, which flushes the producer and sends the delayed events when it closes
 * the sink. Without the wait the JVM exits as soon as the hook returns and that work is lost.
 */
final class GracefulStop implements Runnable {

  private final Runnable requestStop;
  private final Thread worker;
  private final Duration maxWait;

  /**
   * Creates the hook body.
   *
   * @param requestStop makes the main loop end
   * @param worker the thread that must finish its clean-up
   * @param maxWait the longest wait for it
   */
  GracefulStop(Runnable requestStop, Thread worker, Duration maxWait) {
    this.requestStop = requestStop;
    this.worker = worker;
    this.maxWait = maxWait;
  }

  @Override
  public void run() {
    requestStop.run();
    try {
      worker.join(maxWait.toMillis());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
