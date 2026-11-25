package com.miniclip.challenge.streaming;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Encoders;
import org.apache.spark.sql.Row;
import org.junit.jupiter.api.Test;

/**
 * Differential and metamorphic tests of the per-minute aggregations: a plain Java model computes
 * the expected rows of random streams (fixed seeds) and Spark must agree; then order and repetition
 * properties are checked. Also the odd matches the schema allows.
 */
class MinuteAggregationsPropertyTest {

  private static final Duration WM = Duration.ofMinutes(2);
  private static final long START = 1_767_996_000_000L; // 2026-01-09T22:00:00Z, a whole minute
  private static final List<String> COUNTRIES = List.of("BRAZIL", "JAPAN", "GERMANY", "INDIA");

  private record Generated(
      String json, long minute, String purchaseUser, BigDecimal amount, Set<String> users) {}

  private static List<Generated> randomStream(long seed, int size) {
    Random random = new Random(seed);
    List<Generated> events = new ArrayList<>();
    for (int i = 0; i < size; i++) {
      long time = START + random.nextInt(8 * 60_000);
      long minute = Math.floorDiv(time, 60_000L) * 60_000L;
      String user = "u" + random.nextInt(120);
      int kind = random.nextInt(100);
      if (kind < 30) {
        events.add(
            new Generated(
                "{\"event-type\":\"init\",\"time\":%d,\"user-id\":\"%s\",\"country_name\":\"BRAZIL\"}"
                    .formatted(time, user),
                minute,
                null,
                null,
                Set.of(user)));
      } else if (kind < 70) {
        // up to three decimals: the value must be kept as sent (ADR 0024)
        BigDecimal amount =
            new BigDecimal(random.nextInt(5_000_000)).movePointLeft(random.nextInt(4));
        events.add(
            new Generated(
                "{\"event-type\":\"in-app-purchase\",\"time\":%d,\"user-id\":\"%s\",\"purchase_value\":%s}"
                    .formatted(time, user, amount.toPlainString()),
                minute,
                user,
                amount,
                Set.of(user)));
      } else if (kind < 95) {
        String other = "u" + random.nextInt(120);
        events.add(
            new Generated(
                "{\"event-type\":\"match\",\"time\":%d,\"user-a\":\"%s\",\"user-b\":\"%s\"}"
                    .formatted(time, user, other),
                minute,
                null,
                null,
                new HashSet<>(List.of(user, other))));
      } else {
        events.add(new Generated("garbage " + i, minute, null, null, Set.of()));
      }
    }
    return events;
  }

  /** minute -> "purchases|revenue|distinctUsers", revenue written without trailing zeros. */
  private static Map<Long, String> model(List<Generated> events) {
    Map<Long, long[]> purchases = new TreeMap<>();
    Map<Long, BigDecimal> revenue = new HashMap<>();
    Map<Long, Set<String>> users = new HashMap<>();
    for (Generated g : events) {
      if (g.users().isEmpty()) {
        continue;
      }
      purchases.computeIfAbsent(g.minute(), m -> new long[1]);
      users.computeIfAbsent(g.minute(), m -> new HashSet<>()).addAll(g.users());
      revenue.merge(g.minute(), BigDecimal.ZERO, BigDecimal::add);
      if (g.purchaseUser() != null) {
        purchases.get(g.minute())[0]++;
        revenue.merge(g.minute(), g.amount(), BigDecimal::add);
      }
    }
    Map<Long, String> rows = new TreeMap<>();
    purchases.forEach(
        (minute, count) ->
            rows.put(
                minute,
                count[0] + "|" + plain(revenue.get(minute)) + "|" + users.get(minute).size()));
    return rows;
  }

  private static String plain(BigDecimal value) {
    return value.compareTo(BigDecimal.ZERO) == 0 ? "0" : value.stripTrailingZeros().toPlainString();
  }

  private static Map<Long, String> actual(List<Generated> events) {
    List<String> json = events.stream().map(Generated::json).collect(Collectors.toList());
    Dataset<Row> parsed =
        StreamEvents.parse(
            SparkTestSession.get().createDataset(json, Encoders.STRING()).toDF("value"));
    Map<Long, String> rows = new TreeMap<>();
    for (Row r : MinuteAggregations.global(parsed, WM).collectAsList()) {
      rows.put(
          r.<Timestamp>getAs("minute").getTime(),
          r.<Long>getAs("purchases")
              + "|"
              + plain(r.<BigDecimal>getAs("revenue"))
              + "|"
              + r.<Long>getAs("distinct_users"));
    }
    return rows;
  }

  @Test
  void sparkAgreesWithTheModelOnRandomStreamsEvenWithManyDecimals() {
    for (long seed : new long[] {1, 2, 3}) {
      List<Generated> events = randomStream(seed, 2_500);

      assertEquals(model(events), actual(events), "seed " + seed);
    }
  }

  @Test
  void theOrderOfTheEventsDoesNotChangeTheRows() {
    List<Generated> events = randomStream(7, 2_500);
    List<Generated> shuffled = new ArrayList<>(events);
    Collections.shuffle(shuffled, new Random(5));

    assertEquals(actual(events), actual(shuffled));
  }

  @Test
  void repeatingEveryEventKeepsDistinctUsersAndDoublesPurchasesAndRevenue() {
    List<Generated> events = randomStream(11, 1_500);
    List<Generated> twice = new ArrayList<>(events);
    twice.addAll(events);
    Map<Long, String> once = actual(events);
    Map<Long, String> doubled = actual(twice);

    assertEquals(once.keySet(), doubled.keySet());
    for (Long minute : once.keySet()) {
      String[] a = once.get(minute).split("\\|");
      String[] b = doubled.get(minute).split("\\|");
      assertEquals(Long.parseLong(a[0]) * 2, Long.parseLong(b[0]), "purchases " + minute);
      assertEquals(
          0,
          new BigDecimal(a[1]).multiply(BigDecimal.TWO).compareTo(new BigDecimal(b[1])),
          "revenue " + minute);
      assertEquals(a[2], b[2], "distinct users " + minute);
    }
  }

  // ---- by country ----

  private static EnrichedEvent enriched(
      long time, String kind, String country, String amount, String key) {
    EnrichedEvent e = new EnrichedEvent();
    e.setEventTime(new Timestamp(time));
    e.setKind(kind);
    e.setCountryName(country);
    e.setAmount(amount == null ? null : new BigDecimal(amount));
    e.setMatchKey(key);
    return e;
  }

  @Test
  void countryRevenueAndMatchesAgreeWithTheModelOnRandomEvents() {
    Random random = new Random(42);
    List<EnrichedEvent> events = new ArrayList<>();
    Map<String, BigDecimal> revenue = new TreeMap<>();
    Map<String, Set<String>> matches = new TreeMap<>();
    for (int i = 0; i < 3_000; i++) {
      long time = START + random.nextInt(6 * 60_000);
      long minute = Math.floorDiv(time, 60_000L) * 60_000L;
      String country =
          random.nextInt(10) == 0 ? null : COUNTRIES.get(random.nextInt(COUNTRIES.size()));
      if (random.nextBoolean()) {
        String amount =
            new BigDecimal(random.nextInt(900_000))
                .movePointLeft(random.nextInt(4))
                .toPlainString();
        events.add(enriched(time, "purchase", country, amount, null));
        if (country != null) {
          revenue.merge(minute + "|" + country, new BigDecimal(amount), BigDecimal::add);
        }
      } else {
        String key = "m" + random.nextInt(400); // players of one match share its key
        events.add(enriched(time, "match", country, null, key));
        if (country != null) {
          matches
              .computeIfAbsent(minute + "|" + country, k -> new HashSet<>())
              .add(key + "@" + minute);
        }
      }
    }
    Dataset<EnrichedEvent> ds =
        SparkTestSession.get().createDataset(events, Encoders.bean(EnrichedEvent.class));

    Map<String, String> got = new TreeMap<>();
    for (Row r : MinuteAggregations.byCountry(ds, WM).collectAsList()) {
      got.put(
          r.<Timestamp>getAs("minute").getTime() + "|" + r.<String>getAs("country_name"),
          plain(r.<BigDecimal>getAs("revenue")) + "|" + r.<Long>getAs("matches"));
    }
    Map<String, String> want = new TreeMap<>();
    Set<String> keys = new HashSet<>(revenue.keySet());
    keys.addAll(matches.keySet());
    for (String k : keys) {
      want.put(
          k,
          plain(revenue.getOrDefault(k, BigDecimal.ZERO))
              + "|"
              + matches.getOrDefault(k, Set.of()).size());
    }
    // A match key is only unique within the minute it happened in, as in the real job.
    assertEquals(want.keySet(), got.keySet());
    for (String k : want.keySet()) {
      String[] w = want.get(k).split("\\|");
      String[] g = got.get(k).split("\\|");
      assertEquals(0, new BigDecimal(w[0]).compareTo(new BigDecimal(g[0])), "revenue " + k);
      assertEquals(w[1], g[1], "matches " + k);
    }
  }

  // ---- odd matches the schema allows ----

  private static Dataset<Row> parsed(String... json) {
    return StreamEvents.parse(
        SparkTestSession.get().createDataset(List.of(json), Encoders.STRING()).toDF("value"));
  }

  @Test
  void aMatchOfAUserAgainstThemselvesIsOneDistinctUserAndOneMatch() {
    Row row =
        MinuteAggregations.global(
                parsed(
                    "{\"event-type\":\"match\",\"time\":"
                        + START
                        + ",\"user-a\":\"solo\",\"user-b\":\"solo\"}"),
                WM)
            .first();

    assertEquals(1L, row.<Long>getAs("distinct_users"));
    assertEquals(0L, row.<Long>getAs("purchases"));
  }

  /** A known limit: the match key is time|a|b, and the schema gives no match id. */
  @Test
  void twoMatchesOfTheSamePlayersInTheSameMillisecondShareOneMatchKey() {
    String match =
        "{\"event-type\":\"match\",\"time\":" + START + ",\"user-a\":\"a\",\"user-b\":\"b\"}";

    long distinctKeys =
        StreamEvents.perUser(parsed(match, match)).select("matchKey").distinct().count();

    assertEquals(1, distinctKeys, "two real matches would be counted as one");
  }
}
