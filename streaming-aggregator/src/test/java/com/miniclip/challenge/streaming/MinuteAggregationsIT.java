package com.miniclip.challenge.streaming;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.miniclip.challenge.common.testing.KafkaTestEnv;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.streaming.StreamingQuery;
import org.apache.spark.sql.streaming.StreamingQueryListener;
import org.apache.spark.sql.types.DataTypes;
import org.apache.spark.sql.types.StructType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The per-minute job against a real Kafka (IT-S-1 to IT-S-5, UT-S-9, UT-S-10, CT-4). */
class MinuteAggregationsIT {

  private static final Instant BASE = Instant.parse("2026-11-24T12:00:00Z");

  @TempDir Path dir;

  /** Folder of the current run; a scenario that starts twice with the same label reuses it. */
  private Path work;

  private final List<StreamingQuery> queries = new ArrayList<>();
  private final AtomicLong dropped = new AtomicLong();
  private final StreamingQueryListener droppedCounter =
      new StreamingQueryListener() {
        @Override
        public void onQueryStarted(QueryStartedEvent event) {}

        @Override
        public void onQueryProgress(QueryProgressEvent event) {
          dropped.addAndGet(DroppedEvents.in(event.progress()));
        }

        @Override
        public void onQueryTerminated(QueryTerminatedEvent event) {}
      };

  /** Event time: seconds after 12:00:00 UTC. */
  private static long at(long seconds) {
    return BASE.plusSeconds(seconds).toEpochMilli();
  }

  private static String init(long time, String user, String country) {
    return "{\"event-type\":\"init\",\"time\":"
        + time
        + ",\"user-id\":\""
        + user
        + "\",\"country\":\"XX\",\"country_name\":\""
        + country
        + "\",\"platform\":\"ANDROID\"}";
  }

  private static String purchase(long time, String user, String value) {
    return "{\"event-type\":\"in-app-purchase\",\"time\":"
        + time
        + ",\"user-id\":\""
        + user
        + "\",\"purchase_value\":"
        + value
        + ",\"product-id\":\"p\"}";
  }

  private static String match(long time, String a, String b) {
    return "{\"event-type\":\"match\",\"time\":"
        + time
        + ",\"user-a\":\""
        + a
        + "\",\"user-b\":\""
        + b
        + "\",\"winner\":\""
        + a
        + "\"}";
  }

  private static void publish(String topic, String... events) {
    List<Map.Entry<byte[], byte[]>> records = new ArrayList<>();
    for (String event : events) {
      records.add(
          Map.entry("k".getBytes(StandardCharsets.UTF_8), event.getBytes(StandardCharsets.UTF_8)));
    }
    KafkaTestEnv.send(topic, records);
  }

  private void start(String topic, Duration watermark) throws Exception {
    start(topic, watermark, "run");
  }

  private void start(String topic, Duration watermark, String label) throws Exception {
    work = dir.resolve(label);
    StreamingConfig config =
        new StreamingConfig(
            KafkaTestEnv.bootstrapServers(),
            topic,
            watermark,
            Duration.ofHours(24),
            work.resolve("out").toString(),
            work.resolve("checkpoints").toString(),
            Duration.ofSeconds(1),
            8);
    SparkTestSession.get().streams().addListener(droppedCounter);
    queries.addAll(StreamingJob.start(SparkTestSession.get(), config));
  }

  private void stop() {
    queries.forEach(
        q -> {
          try {
            q.stop();
          } catch (Exception e) {
            // already stopped
          }
        });
    queries.clear();
  }

  @AfterEach
  void tearDown() {
    stop();
    SparkTestSession.get().streams().removeListener(droppedCounter);
  }

  private List<Row> read(String dataset, String orderBy) {
    try {
      return SparkTestSession.get()
          .read()
          .parquet(work.resolve("out").resolve(dataset).toString())
          .orderBy(orderBy)
          .collectAsList();
    } catch (Exception e) {
      return List.of(); // nothing written yet
    }
  }

  private List<Row> global() {
    return read(StreamingJob.GLOBAL_DATASET, "minute");
  }

  private List<Row> byCountry() {
    return read(StreamingJob.COUNTRY_DATASET, "minute");
  }

  private static void await(Supplier<Boolean> condition, String what) throws Exception {
    long deadline = System.nanoTime() + Duration.ofSeconds(90).toNanos();
    while (!condition.get()) {
      if (System.nanoTime() > deadline) {
        throw new IllegalStateException("timed out waiting for " + what);
      }
      Thread.sleep(500);
    }
  }

  /** Gives the query time to read what was published and to run the next batch. */
  private static void settle() throws Exception {
    Thread.sleep(4_000);
  }

  private static Instant minute(Row row) {
    return row.<Timestamp>getAs("minute").toInstant();
  }

  // IT-S-1, IT-S-2, IT-S-5 and CT-4
  @Test
  void knownEventsGiveTheExpectedGlobalAndCountryRowsAndEmptyMinutesHaveNoRow() throws Exception {
    String topic = KafkaTestEnv.uniqueTopic("minute-it");
    publish(
        topic,
        init(at(5), "u1", "BRAZIL"),
        purchase(at(10), "u1", "5.00"),
        purchase(at(20), "ghost", "2.00"),
        match(at(30), "u1", "ghost"),
        init(at(185), "u3", "JAPAN"),
        purchase(at(190), "u3", "4.00"),
        // Moves the watermark past the minutes above; its own minute stays open. It is a purchase
        // because only purchases and matches advance the watermark of the by-country query.
        purchase(at(1200), "u3", "0.01"));
    start(topic, Duration.ofMinutes(2));

    await(() -> global().size() >= 2 && byCountry().size() >= 2, "both datasets");
    settle();

    // global: purchases, revenue and distinct users per minute
    List<Row> global = global();
    assertEquals(2, global.size(), "minutes 12:01 and 12:02 had no event and must have no row");
    assertEquals(BASE, minute(global.get(0)));
    assertEquals(2L, global.get(0).<Long>getAs("purchases"));
    assertEquals(new BigDecimal("7.00"), global.get(0).<BigDecimal>getAs("revenue").setScale(2));
    assertEquals(2L, global.get(0).<Long>getAs("distinct_users"));
    assertEquals(BASE.plusSeconds(180), minute(global.get(1)));
    assertEquals(1L, global.get(1).<Long>getAs("purchases"));
    assertEquals(new BigDecimal("4.00"), global.get(1).<BigDecimal>getAs("revenue").setScale(2));
    assertEquals(1L, global.get(1).<Long>getAs("distinct_users"));

    // by country: the user without a country is left out, nothing like UNKNOWN appears
    List<String> country =
        byCountry().stream()
            .map(
                r ->
                    minute(r)
                        + " "
                        + r.<String>getAs("country_name")
                        + " "
                        + r.<BigDecimal>getAs("revenue").setScale(2)
                        + " "
                        + r.<Long>getAs("matches"))
            .collect(Collectors.toList());
    assertEquals(
        List.of(BASE + " BRAZIL 5.00 1", BASE.plusSeconds(180) + " JAPAN 4.00 0"), country);

    // CT-4: the Parquet schemas are the documented ones
    StructType globalSchema =
        SparkTestSession.get()
            .read()
            .parquet(work.resolve("out").resolve(StreamingJob.GLOBAL_DATASET).toString())
            .schema();
    assertEquals(
        List.of("minute", "purchases", "revenue", "distinct_users"),
        List.of(globalSchema.fieldNames()));
    assertEquals(DataTypes.TimestampType, globalSchema.apply("minute").dataType());
    assertEquals(DataTypes.LongType, globalSchema.apply("purchases").dataType());
    assertEquals(DataTypes.createDecimalType(38, 18), globalSchema.apply("revenue").dataType());
    assertEquals(DataTypes.LongType, globalSchema.apply("distinct_users").dataType());
    StructType countrySchema =
        SparkTestSession.get()
            .read()
            .parquet(work.resolve("out").resolve(StreamingJob.COUNTRY_DATASET).toString())
            .schema();
    assertEquals(
        List.of("minute", "country_name", "revenue", "matches"),
        List.of(countrySchema.fieldNames()));
    assertEquals(DataTypes.StringType, countrySchema.apply("country_name").dataType());
    assertEquals(DataTypes.createDecimalType(38, 18), countrySchema.apply("revenue").dataType());
    assertEquals(DataTypes.LongType, countrySchema.apply("matches").dataType());
  }

  // IT-S-3, UT-S-9
  @Test
  void aLateEventInsideTheWatermarkUpdatesItsMinuteAndOneBeyondItIsDroppedAndCounted()
      throws Exception {
    String topic = KafkaTestEnv.uniqueTopic("minute-it");
    start(topic, Duration.ofMinutes(2));

    publish(topic, purchase(at(10), "u1", "5.00"), purchase(at(90), "u1", "1.00"));
    settle();
    publish(topic, purchase(at(20), "u1", "3.00")); // 70 s late: inside the 2 minutes
    settle();
    publish(topic, init(at(600), "flush", "JAPAN")); // closes 12:00 and 12:01
    await(() -> global().size() >= 2, "the two closed minutes");

    List<Row> before = global();
    assertEquals(2L, before.get(0).<Long>getAs("purchases"));
    assertEquals(new BigDecimal("8.00"), before.get(0).<BigDecimal>getAs("revenue").setScale(2));
    assertEquals(1L, before.get(1).<Long>getAs("purchases"));
    assertEquals(0L, dropped.get(), "nothing was dropped yet");

    publish(topic, purchase(at(30), "u1", "100.00")); // 9 minutes late: beyond the watermark
    await(() -> dropped.get() > 0, "the late event to be dropped and counted");
    settle();

    List<Row> after = global();
    assertEquals(2, after.size(), "a closed minute is final");
    assertEquals(new BigDecimal("8.00"), after.get(0).<BigDecimal>getAs("revenue").setScale(2));
    assertTrue(dropped.get() >= 1);
  }

  /** Revenue of minute 12:00 when an event arrives 6 minutes late, for a given watermark. */
  private BigDecimal revenueOfFirstMinute(Duration watermark) throws Exception {
    String topic = KafkaTestEnv.uniqueTopic("minute-it");
    start(topic, watermark, "watermark-" + watermark.toSeconds());
    publish(topic, purchase(at(10), "u1", "5.00"));
    settle();
    publish(topic, init(at(360), "u2", "JAPAN")); // event time moves to 12:06
    settle();
    publish(topic, purchase(at(30), "u1", "100.00")); // 5.5 minutes late
    settle();
    publish(topic, init(at(1800), "flush", "JAPAN")); // closes everything before
    await(() -> !global().isEmpty(), "the first minute");
    settle();
    BigDecimal revenue = global().get(0).<BigDecimal>getAs("revenue").setScale(2);
    stop();
    return revenue;
  }

  // UT-S-10: the watermark comes from the configuration and changes what is dropped
  @Test
  void aLargerWatermarkAcceptsTheEventThatTheDefaultDrops() throws Exception {
    assertEquals(new BigDecimal("5.00"), revenueOfFirstMinute(Duration.ofMinutes(2)));
    assertEquals(new BigDecimal("105.00"), revenueOfFirstMinute(Duration.ofMinutes(10)));
  }

  // IT-S-4
  @Test
  void restartingFromTheCheckpointKeepsTheStateAndNeverDuplicatesOrLosesAMinute() throws Exception {
    String topic = KafkaTestEnv.uniqueTopic("minute-it");
    publish(
        topic,
        init(at(5), "u1", "BRAZIL"),
        purchase(at(10), "u1", "5.00"),
        purchase(at(20), "ghost", "2.00"),
        match(at(30), "u1", "ghost"),
        purchase(at(190), "u1", "1.00"));
    start(topic, Duration.ofMinutes(2));
    await(() -> !global().isEmpty(), "the first closed minute");
    stop();

    // After the restart u1's country can only come from the checkpointed state: no init is sent.
    publish(topic, purchase(at(370), "u1", "4.00"), purchase(at(1200), "u1", "0.01"));
    start(topic, Duration.ofMinutes(2));
    await(() -> global().size() >= 3 && byCountry().size() >= 3, "three minutes in both datasets");
    settle();

    List<Row> global = global();
    assertEquals(3, global.size(), "no minute may be duplicated or lost");
    assertEquals(
        List.of(BASE, BASE.plusSeconds(180), BASE.plusSeconds(360)),
        global.stream().map(MinuteAggregationsIT::minute).collect(Collectors.toList()));
    assertEquals(
        List.of(new BigDecimal("7.00"), new BigDecimal("1.00"), new BigDecimal("4.00")),
        global.stream()
            .map(r -> r.<BigDecimal>getAs("revenue").setScale(2))
            .collect(Collectors.toList()));
    List<Row> country = byCountry();
    assertEquals(3, country.size());
    assertTrue(country.stream().allMatch(r -> r.<String>getAs("country_name").equals("BRAZIL")));
    assertEquals(
        List.of(new BigDecimal("5.00"), new BigDecimal("1.00"), new BigDecimal("4.00")),
        country.stream()
            .map(r -> r.<BigDecimal>getAs("revenue").setScale(2))
            .collect(Collectors.toList()));
  }
}
