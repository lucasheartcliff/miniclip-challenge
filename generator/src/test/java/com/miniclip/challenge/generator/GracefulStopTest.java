package com.miniclip.challenge.generator;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/** The SIGTERM path: the hook must wait for the main thread, or the sink is never closed. */
class GracefulStopTest {

  @Test
  void waitsForTheMainThreadToFinishItsCleanUp() throws Exception {
    AtomicBoolean stopRequested = new AtomicBoolean();
    AtomicBoolean cleanedUp = new AtomicBoolean();
    Thread main =
        new Thread(
            () -> {
              while (!stopRequested.get()) {
                Thread.onSpinWait();
              }
              pause(150); // closing the producer and sending the delayed events takes a while
              cleanedUp.set(true);
            });
    main.start();

    new GracefulStop(() -> stopRequested.set(true), main, Duration.ofSeconds(10)).run();

    assertTrue(stopRequested.get());
    assertTrue(cleanedUp.get(), "the hook returned before the clean-up finished");
  }

  @Test
  void givesUpAfterTheMaximumWaitWhenTheMainThreadNeverEnds() throws Exception {
    Thread stuck = new Thread(() -> pause(5_000));
    stuck.setDaemon(true);
    stuck.start();
    long start = System.nanoTime();

    new GracefulStop(() -> {}, stuck, Duration.ofMillis(200)).run();

    long waitedMillis = (System.nanoTime() - start) / 1_000_000;
    assertTrue(waitedMillis < 2_000, "waited " + waitedMillis + " ms");
    assertTrue(stuck.isAlive());
  }

  @Test
  void asksTheLoopToStopBeforeWaiting() throws Exception {
    AtomicBoolean requested = new AtomicBoolean();
    Thread finished = new Thread(() -> {});
    finished.start();
    finished.join();

    new GracefulStop(() -> requested.set(true), finished, Duration.ofSeconds(1)).run();

    assertTrue(requested.get());
    assertFalse(finished.isAlive());
  }

  private static void pause(long millis) {
    try {
      Thread.sleep(millis);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
