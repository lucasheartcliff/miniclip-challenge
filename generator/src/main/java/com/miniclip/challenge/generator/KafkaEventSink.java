package com.miniclip.challenge.generator;

import com.miniclip.challenge.common.event.GameEvent;
import com.miniclip.challenge.common.event.InAppPurchaseEvent;
import com.miniclip.challenge.common.event.InitEvent;
import com.miniclip.challenge.common.event.MatchEvent;
import com.miniclip.challenge.common.json.EventJson;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.ConcurrentSkipListMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.Producer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.serialization.StringSerializer;

/**
 * Publishes events to a Kafka topic.
 *
 * <p>The key is the user id ({@code user-a} for a match), so one user's events stay in one
 * partition, in order. Events with a delay are handed to a scheduler and sent later, from the same
 * producer. Closing the sink sends the delayed events still pending at once.
 */
public final class KafkaEventSink implements EventSink, AutoCloseable {

  private final Producer<String, byte[]> producer;
  private final String topic;
  private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
  private final AtomicLong sent = new AtomicLong();
  private final AtomicLong failed = new AtomicLong();
  private final AtomicLong sequence = new AtomicLong();
  private final AtomicReference<String> lastError = new AtomicReference<>("");
  // Delayed events not yet sent, in arrival order. close() sends whatever is still here.
  private final ConcurrentSkipListMap<Long, GameEvent> pending = new ConcurrentSkipListMap<>();

  /**
   * Creates a sink with an existing producer.
   *
   * @param producer the Kafka producer
   * @param topic destination topic
   */
  public KafkaEventSink(Producer<String, byte[]> producer, String topic) {
    this.producer = producer;
    this.topic = topic;
  }

  /**
   * Producer settings tuned for throughput without losing events or order: idempotent, all replicas
   * acknowledge, batched and compressed.
   *
   * @param bootstrapServers Kafka bootstrap servers
   * @return a producer
   */
  public static Producer<String, byte[]> newProducer(String bootstrapServers) {
    Properties props = new Properties();
    props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
    props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class.getName());
    props.put(
        ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG,
        org.apache.kafka.common.serialization.ByteArraySerializer.class.getName());
    props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
    props.put(ProducerConfig.ACKS_CONFIG, "all");
    props.put(ProducerConfig.LINGER_MS_CONFIG, 5);
    props.put(ProducerConfig.BATCH_SIZE_CONFIG, 64 * 1024);
    props.put(ProducerConfig.COMPRESSION_TYPE_CONFIG, "lz4");
    props.put(ProducerConfig.RETRY_BACKOFF_MS_CONFIG, 200);
    props.put(ProducerConfig.RETRY_BACKOFF_MAX_MS_CONFIG, 5_000);
    props.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 120_000);
    return new KafkaProducer<>(props);
  }

  @Override
  public void send(ScheduledEvent scheduled) {
    if (scheduled.isLate()) {
      long id = sequence.incrementAndGet();
      pending.put(id, scheduled.event());
      scheduler.schedule(
          () -> publishPending(id), scheduled.delay().toMillis(), TimeUnit.MILLISECONDS);
    } else {
      publish(scheduled.event());
    }
  }

  /** Sends a delayed event unless close() already did. Removing it from the map is the claim. */
  private void publishPending(long id) {
    GameEvent event = pending.remove(id);
    if (event != null) {
      try {
        publish(event);
      } catch (RuntimeException e) {
        // The scheduler would swallow this exception and the event would vanish without a trace
        // (for example a send that times out while Kafka is down). Count it like any failed send.
        failed.incrementAndGet();
        lastError.set(e.toString());
      }
    }
  }

  private void publish(GameEvent event) {
    producer.send(
        new ProducerRecord<>(topic, keyOf(event), EventJson.toBytes(event)),
        (metadata, error) -> {
          if (error == null) {
            sent.incrementAndGet();
          } else {
            failed.incrementAndGet();
            lastError.set(error.toString());
          }
        });
  }

  /** The Kafka key of an event: the user it belongs to. */
  static String keyOf(GameEvent event) {
    return switch (event) {
      case InitEvent init -> init.userId();
      case InAppPurchaseEvent purchase -> purchase.userId();
      case MatchEvent match -> match.userA();
    };
  }

  /** The most recent send error, empty when none happened. For the log, never for decisions. */
  public String lastError() {
    return lastError.get();
  }

  /** Counters for the log: events acknowledged by Kafka and events that failed for good. */
  public Map<String, Long> counters() {
    return Map.of("sent", sent.get(), "failed", failed.get());
  }

  /**
   * Stops the sink. Delayed events still waiting are sent right away instead of being dropped or
   * waited for (a delay can be minutes), then the producer is flushed and closed.
   */
  @Override
  public void close() {
    scheduler.shutdownNow();
    pending.keySet().forEach(this::publishPending);
    producer.close();
  }
}
