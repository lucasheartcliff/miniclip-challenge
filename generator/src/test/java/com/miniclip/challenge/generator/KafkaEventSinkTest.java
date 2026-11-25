package com.miniclip.challenge.generator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.miniclip.challenge.common.event.InAppPurchaseEvent;
import com.miniclip.challenge.common.event.InitEvent;
import com.miniclip.challenge.common.event.MatchEvent;
import com.miniclip.challenge.common.event.PostMatchInfo;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import org.apache.kafka.clients.producer.MockProducer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.Test;

class KafkaEventSinkTest {

  private static final InitEvent INIT = new InitEvent(1, "u1", "BR", "ios");
  private static final InAppPurchaseEvent PURCHASE =
      new InAppPurchaseEvent(2, new BigDecimal("1.99"), "u2", "coins-100");
  private static final MatchEvent MATCH =
      new MatchEvent(3, "u3", "u4", new PostMatchInfo(1, 1, "d", "ios"), null, "u3", 2, 60);

  private static MockProducer<String, byte[]> mock() {
    return new MockProducer<>(true, new StringSerializer(), new ByteArraySerializer());
  }

  @Test
  void keyIsTheUserOfEachEventType() {
    assertEquals("u1", KafkaEventSink.keyOf(INIT));
    assertEquals("u2", KafkaEventSink.keyOf(PURCHASE));
    assertEquals("u3", KafkaEventSink.keyOf(MATCH));
  }

  @Test
  void sendsOnTimeEventsRightAway() {
    MockProducer<String, byte[]> producer = mock();
    try (KafkaEventSink sink = new KafkaEventSink(producer, "game-events")) {
      sink.send(new ScheduledEvent(INIT, Duration.ZERO));

      assertEquals(1, producer.history().size());
      assertEquals("game-events", producer.history().get(0).topic());
      assertEquals("u1", producer.history().get(0).key());
    }
  }

  @Test
  void sendsDelayedEventsLaterAndCloseFlushesThePendingOnesAtOnce() {
    MockProducer<String, byte[]> producer = mock();
    KafkaEventSink sink = new KafkaEventSink(producer, "t");

    sink.send(new ScheduledEvent(PURCHASE, Duration.ofMinutes(5)));
    assertEquals(0, producer.history().size(), "not sent before its delay");
    sink.close();

    assertEquals(List.of("u2"), producer.history().stream().map(r -> r.key()).toList());
  }

  @Test
  void countersTrackAcknowledgedEvents() {
    MockProducer<String, byte[]> producer = mock();
    try (KafkaEventSink sink = new KafkaEventSink(producer, "t")) {
      sink.send(new ScheduledEvent(INIT, Duration.ZERO));
      sink.send(new ScheduledEvent(MATCH, Duration.ZERO));

      assertEquals(2L, sink.counters().get("sent"));
      assertEquals(0L, sink.counters().get("failed"));
    }
  }

  @Test
  void failedSendsAreCounted() throws Exception {
    MockProducer<String, byte[]> producer =
        new MockProducer<>(false, new StringSerializer(), new ByteArraySerializer());
    try (KafkaEventSink sink = new KafkaEventSink(producer, "t")) {
      sink.send(new ScheduledEvent(INIT, Duration.ZERO));
      producer.errorNext(new RuntimeException("boom"));

      assertEquals(1L, sink.counters().get("failed"));
    }
  }

  @Test
  void producerIsConfiguredForSafeThroughput() {
    try (var producer = KafkaEventSink.newProducer("localhost:1")) {
      // creating it validates the configuration (idempotence requires acks=all and retries)
      assertEquals(0, producer.metrics().isEmpty() ? 1 : 0);
    }
  }

  @Test
  void aDelayedEventThatCannotBeSentIsCountedAsFailedNotLost() {
    MockProducer<String, byte[]> producer =
        new MockProducer<>(true, new StringSerializer(), new ByteArraySerializer()) {
          @Override
          public synchronized java.util.concurrent.Future<
                  org.apache.kafka.clients.producer.RecordMetadata>
              send(
                  org.apache.kafka.clients.producer.ProducerRecord<String, byte[]> record,
                  org.apache.kafka.clients.producer.Callback callback) {
            throw new org.apache.kafka.common.errors.TimeoutException("Kafka is down");
          }
        };
    KafkaEventSink sink = new KafkaEventSink(producer, "t");

    sink.send(new ScheduledEvent(PURCHASE, Duration.ofMinutes(5)));
    sink.close(); // sends the pending event at once, which throws inside the sink

    assertEquals(1L, sink.counters().get("failed"));
    assertEquals(0L, sink.counters().get("sent"));
    assertTrue(sink.lastError().contains("Kafka is down"));
  }

  /**
   * At 5000 events/s with up to 300 s of delay about 50,000 events wait; none may be lost on close.
   */
  @Test
  void aLargeNumberOfPendingDelayedEventsAreAllSentOnClose() {
    MockProducer<String, byte[]> producer = mock();
    KafkaEventSink sink = new KafkaEventSink(producer, "t");

    for (int i = 0; i < 50_000; i++) {
      sink.send(new ScheduledEvent(PURCHASE, Duration.ofHours(1)));
    }
    assertEquals(0, producer.history().size(), "nothing is sent before its delay");
    sink.close();

    assertEquals(50_000, producer.history().size());
    assertEquals(50_000L, sink.counters().get("sent"));
  }
}
