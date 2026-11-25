package com.miniclip.challenge.normalizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.miniclip.challenge.common.log.JsonLog;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicInteger;
import org.apache.kafka.streams.KafkaStreams.State;
import org.junit.jupiter.api.Test;

/** A dead Kafka Streams in a live JVM looks healthy to Docker; the process must end instead. */
class FatalErrorPolicyTest {

  private final ByteArrayOutputStream out = new ByteArrayOutputStream();
  private final AtomicInteger halts = new AtomicInteger();
  private final FatalErrorPolicy policy =
      new FatalErrorPolicy(
          new JsonLog(new PrintStream(out, true, StandardCharsets.UTF_8), Clock.systemUTC(), "t"),
          halts::incrementAndGet);

  @Test
  void endsTheProcessWhenKafkaStreamsReachesError() {
    policy.onChange(State.ERROR, State.PENDING_ERROR);

    assertEquals(1, halts.get());
    assertTrue(out.toString(StandardCharsets.UTF_8).contains("exiting so that Docker restarts"));
  }

  @Test
  void keepsRunningInEveryOtherState() {
    policy.onChange(State.REBALANCING, State.CREATED);
    policy.onChange(State.RUNNING, State.REBALANCING);
    policy.onChange(State.PENDING_SHUTDOWN, State.RUNNING);
    policy.onChange(State.NOT_RUNNING, State.PENDING_SHUTDOWN);

    assertEquals(0, halts.get());
  }

  @Test
  void logsEveryStateChange() {
    policy.onChange(State.RUNNING, State.REBALANCING);

    assertTrue(out.toString(StandardCharsets.UTF_8).contains("\"to\":\"RUNNING\""));
  }
}
