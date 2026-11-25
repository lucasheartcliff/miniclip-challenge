package com.miniclip.challenge.common.testing;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.ServerSocket;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Collectors;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.KafkaProducer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.PartitionInfo;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.testcontainers.containers.FixedHostPortGenericContainer;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/**
 * A real Kafka broker in a container, shared by the integration tests of every module. It uses the
 * same image as {@code docker-compose.yml} and creates topics with several partitions, like the
 * Compose stack does.
 */
public final class KafkaTestEnv {

  private static final int CONTAINER_PORT = 29092;
  private static GenericContainer<?> kafka;
  private static String bootstrapServers;

  private KafkaTestEnv() {}

  /**
   * Starts the broker once per JVM and returns its bootstrap servers.
   *
   * <p>The container is configured like the Compose service. The host port is chosen first and
   * advertised, because the broker must announce an address the test can reach.
   */
  @SuppressWarnings("resource")
  public static synchronized String bootstrapServers() {
    if (kafka == null) {
      int hostPort = freePort();
      kafka =
          new FixedHostPortGenericContainer<>("apache/kafka:3.9.0")
              .withFixedExposedPort(hostPort, CONTAINER_PORT)
              .withEnv("KAFKA_NODE_ID", "1")
              .withEnv("KAFKA_PROCESS_ROLES", "broker,controller")
              .withEnv("KAFKA_CONTROLLER_QUORUM_VOTERS", "1@localhost:9093")
              .withEnv("KAFKA_CONTROLLER_LISTENER_NAMES", "CONTROLLER")
              .withEnv("KAFKA_LISTENERS", "INTERNAL://:9092,EXTERNAL://:29092,CONTROLLER://:9093")
              .withEnv(
                  "KAFKA_ADVERTISED_LISTENERS",
                  "INTERNAL://localhost:9092,EXTERNAL://localhost:" + hostPort)
              .withEnv(
                  "KAFKA_LISTENER_SECURITY_PROTOCOL_MAP",
                  "INTERNAL:PLAINTEXT,EXTERNAL:PLAINTEXT,CONTROLLER:PLAINTEXT")
              .withEnv("KAFKA_INTER_BROKER_LISTENER_NAME", "INTERNAL")
              .withEnv("KAFKA_AUTO_CREATE_TOPICS_ENABLE", "true")
              .withEnv("KAFKA_NUM_PARTITIONS", "6")
              .withEnv("KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR", "1")
              .withEnv("KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR", "1")
              .withEnv("KAFKA_TRANSACTION_STATE_LOG_MIN_ISR", "1")
              .withEnv("KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS", "0")
              .waitingFor(Wait.forLogMessage(".*Kafka Server started.*\\n", 1))
              .withStartupTimeout(Duration.ofSeconds(90));
      kafka.start();
      bootstrapServers = "localhost:" + hostPort;
    }
    return bootstrapServers;
  }

  private static int freePort() {
    try (ServerSocket socket = new ServerSocket(0)) {
      return socket.getLocalPort();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** A topic name that no other test uses. */
  public static String uniqueTopic(String prefix) {
    return prefix + "-" + System.nanoTime();
  }

  /** Creates a topic with the given number of partitions and waits until it exists. */
  public static void createTopic(String topic, int partitions) throws Exception {
    try (AdminClient admin = AdminClient.create(Map.of("bootstrap.servers", bootstrapServers()))) {
      admin.createTopics(List.of(new NewTopic(topic, partitions, (short) 1))).all().get();
    }
  }

  /**
   * Sends records and waits until the broker has them.
   *
   * @param topic destination topic
   * @param records pairs of key and value
   */
  public static void send(String topic, List<Map.Entry<byte[], byte[]>> records) {
    Properties props = new Properties();
    props.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers());
    props.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class.getName());
    props.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, ByteArraySerializer.class.getName());
    props.put(ProducerConfig.ENABLE_IDEMPOTENCE_CONFIG, true);
    try (KafkaProducer<byte[], byte[]> producer = new KafkaProducer<>(props)) {
      for (Map.Entry<byte[], byte[]> record : records) {
        producer.send(new ProducerRecord<>(topic, record.getKey(), record.getValue()));
      }
      producer.flush();
    }
  }

  /** True when the topic exists on the broker. */
  public static boolean topicExists(String topic) throws Exception {
    try (AdminClient admin = AdminClient.create(Map.of("bootstrap.servers", bootstrapServers()))) {
      return admin.listTopics().names().get().contains(topic);
    }
  }

  /** Number of partitions of an existing topic. */
  public static int partitionCount(String topic) {
    try (KafkaConsumer<byte[], byte[]> consumer = consumer()) {
      return consumer.partitionsFor(topic).size();
    }
  }

  /**
   * Reads every record that the topic holds at the time of the call, across all partitions: it
   * remembers the end offsets first and reads until it reaches them, so it never depends on how
   * long the broker or the consumer take to answer.
   *
   * @param topic topic to read
   * @return the records, partition by partition in offset order
   */
  public static List<ConsumerRecord<byte[], byte[]>> readAll(String topic) {
    List<ConsumerRecord<byte[], byte[]>> all = new ArrayList<>();
    try (KafkaConsumer<byte[], byte[]> consumer = consumer()) {
      List<TopicPartition> partitions =
          partitionsWhenCreated(consumer, topic).stream()
              .map((PartitionInfo p) -> new TopicPartition(topic, p.partition()))
              .collect(Collectors.toList());
      consumer.assign(partitions);
      consumer.seekToBeginning(partitions);
      Map<TopicPartition, Long> end = consumer.endOffsets(partitions);
      long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
      while (!reached(consumer, end)) {
        if (System.nanoTime() > deadline) {
          throw new IllegalStateException("Timed out reading " + topic + " up to " + end);
        }
        consumer.poll(Duration.ofMillis(200)).forEach(all::add);
      }
    }
    return all;
  }

  private static boolean reached(
      KafkaConsumer<byte[], byte[]> consumer, Map<TopicPartition, Long> end) {
    return end.entrySet().stream().allMatch(e -> consumer.position(e.getKey()) >= e.getValue());
  }

  /** A topic created automatically can be briefly invisible to a consumer; wait for it. */
  private static List<PartitionInfo> partitionsWhenCreated(
      KafkaConsumer<byte[], byte[]> consumer, String topic) {
    long deadline = System.nanoTime() + Duration.ofSeconds(20).toNanos();
    List<PartitionInfo> partitions = consumer.partitionsFor(topic);
    while ((partitions == null || partitions.isEmpty()) && System.nanoTime() < deadline) {
      try {
        Thread.sleep(200);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        break;
      }
      partitions = consumer.partitionsFor(topic);
    }
    if (partitions == null || partitions.isEmpty()) {
      throw new IllegalStateException("Topic " + topic + " has no partitions");
    }
    return partitions;
  }

  private static KafkaConsumer<byte[], byte[]> consumer() {
    Properties props = new Properties();
    props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers());
    // Exactly-once producers write in transactions; a reader must only see committed records.
    props.put(ConsumerConfig.ISOLATION_LEVEL_CONFIG, "read_committed");
    props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class.getName());
    props.put(
        ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ByteArrayDeserializer.class.getName());
    return new KafkaConsumer<>(props);
  }
}
