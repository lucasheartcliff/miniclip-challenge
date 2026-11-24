package com.miniclip.challenge.e2e;

import java.time.Duration;
import java.util.Optional;
import java.util.function.Supplier;

/** Polling helper: repeats a check until it yields a value or the time runs out. */
final class Wait {

  private static final Duration POLL = Duration.ofSeconds(2);

  private Wait() {}

  /**
   * Calls {@code check} until it returns a value.
   *
   * @param what what is awaited, used in the failure message
   * @param timeout how long to keep trying
   * @param check returns a value when the condition holds, empty otherwise; an exception counts as
   *     "not yet" and is reported if the time runs out
   * @return the value
   * @throws AssertionError when the condition does not hold in time
   */
  static <T> T until(String what, Duration timeout, Supplier<Optional<T>> check) {
    long deadline = System.nanoTime() + timeout.toNanos();
    Exception lastError = null;
    while (true) {
      try {
        Optional<T> value = check.get();
        if (value.isPresent()) {
          return value.get();
        }
        lastError = null;
      } catch (RuntimeException e) {
        lastError = e;
      }
      if (System.nanoTime() > deadline) {
        AssertionError error =
            new AssertionError("Timed out after " + timeout + " waiting for " + what);
        if (lastError != null) {
          error.initCause(lastError);
        }
        throw error;
      }
      pause(POLL);
    }
  }

  /** Sleeps; used only where no observable signal exists, and always with a reason at the call. */
  static void pause(Duration duration) {
    try {
      Thread.sleep(duration.toMillis());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted", e);
    }
  }
}
