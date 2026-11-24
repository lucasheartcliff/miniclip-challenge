package com.miniclip.challenge.e2e;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.stream.Collectors;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.PartitionInfo;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.header.Header;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;

/** A Kafka client on the host: publishes the known events and reads the topics back. */
final class Kafka {

  /** A record read from a topic. */
  record Message(String key, String value, String reason) {}

  /** A record to publish. */
  record Out(String key, String value) {}

  private final String bootstrapServers;

  Kafka(String bootstrapServers) {
    this.bootstrapServers = bootstrapServers;
  }

  /** Publishes the records, in order, and waits until the broker has them. */
  void publish(String topic, List<Out> records) {
    Properties props = new Properties();
    props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
    props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class.getName());
    props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class.getName());
    props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
    try (KafkaProducer<byte[], byte[]> producer = new KafkaProducer<>(props)) {
      for (Out record : records) {
        producer.send(
            new ProducerRecord<>(
                topic,
                record.key().getBytes(StandardCharsets.UTF_8),
                record.value().getBytes(StandardCharsets.UTF_8)));
      }
      producer.flush();
    }
  }

  /**
   * Everything the topic holds now (committed records only, because the normalizer writes in
   * transactions). An absent topic is an empty list.
   */
  List<Message> readAll(String topic) {
    try (KafkaConsumer<byte[], byte[]> consumer = consumer()) {
      List<PartitionInfo> info = consumer.partitionsFor(topic, Duration.ofSeconds(5));
      if (info == null || info.isEmpty()) {
        return List.of();
      }
      List<TopicPartition> partitions =
          info.stream()
              .map(p -> new TopicPartition(topic, p.partition()))
              .collect(Collectors.toList());
      consumer.assign(partitions);
      consumer.seekToBeginning(partitions);
      Map<TopicPartition, Long> end = consumer.endOffsets(partitions);
      List<Message> all = new ArrayList<>();
      long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
      while (!reached(consumer, end)) {
        if (System.nanoTime() > deadline) {
          throw new IllegalStateException("Timed out reading " + topic);
        }
        for (ConsumerRecord<byte[], byte[]> r : consumer.poll(Duration.ofMillis(200))) {
          all.add(toMessage(r));
        }
      }
      return all;
    }
  }

  /** Number of committed records in the topic now. */
  int count(String topic) {
    return readAll(topic).size();
  }

  /** Waits until the topic holds exactly {@code expected} records, then returns them. */
  List<Message> awaitCount(String topic, int expected, Duration timeout) {
    return Wait.until(
        topic + " to hold " + expected + " records",
        timeout,
        () -> {
          List<Message> all = readAll(topic);
          return all.size() == expected ? Optional.of(all) : Optional.empty();
        });
  }

  private static boolean reached(
      KafkaConsumer<byte[], byte[]> consumer, Map<TopicPartition, Long> end) {
    return end.entrySet().stream().allMatch(e -> consumer.position(e.getKey()) >= e.getValue());
  }

  private static Message toMessage(ConsumerRecord<byte[], byte[]> record) {
    Header reason = record.headers().lastHeader("reason");
    return new Message(
        record.key() == null ? null : new String(record.key(), StandardCharsets.UTF_8),
        record.value() == null ? null : new String(record.value(), StandardCharsets.UTF_8),
        reason == null ? null : new String(reason.value(), StandardCharsets.UTF_8));
  }

  private KafkaConsumer<byte[], byte[]> consumer() {
    Properties props = new Properties();
    props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
    props.put(ConsumerConfig.ISOLATION_LEVEL_CONFIG, "read_committed");
    props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class.getName());
    props.put(
        ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class.getName());
    return new KafkaConsumer<>(props);
  }
}
