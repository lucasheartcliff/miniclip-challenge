package com.miniclip.challenge.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Encoders;
import org.apache.spark.sql.Row;
import org.junit.jupiter.api.Test;

/**
 * Differential and metamorphic tests of the daily aggregation. A plain Java model computes the
 * expected result of random event streams (fixed seeds, so a failure is reproducible) and Spark
 * must agree with it; then properties that must hold whatever the data is are checked: the order of
 * the events does not matter, and repeating events does not change the number of distinct users.
 */
class DailyDistinctUsersPropertyTest {

  private static final LocalDate FIRST_DAY = LocalDate.parse("2026-11-24");
  private static final int DAYS = 3;
  private static final List<String> COUNTRIES =
      List.of("BRAZIL", "UNITED STATES", "JAPAN", "GERMANY", "INDIA", "TURKIYE", "CANADA", "EGYPT");
  private static final List<String> PLATFORMS = List.of("ANDROID", "IOS");

  /** One generated event and what it contributes to the model. */
  private record Generated(
      String json, LocalDate day, String country, String platform, String user) {}

  private static List<Generated> randomStream(long seed, int size) {
    Random random = new Random(seed);
    long start = FIRST_DAY.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
    long span = DAYS * 86_400_000L;
    List<Generated> events = new ArrayList<>();
    for (int i = 0; i < size; i++) {
      long time = start + (long) (random.nextDouble() * span);
      LocalDate day = Instant.ofEpochMilli(time).atZone(ZoneOffset.UTC).toLocalDate();
      String user = "u" + random.nextInt(150);
      int kind = random.nextInt(100);
      if (kind < 55) {
        String country = COUNTRIES.get(random.nextInt(COUNTRIES.size()));
        String platform = PLATFORMS.get(random.nextInt(PLATFORMS.size()));
        events.add(
            new Generated(
                "{\"event-type\":\"init\",\"time\":%d,\"user-id\":\"%s\",\"country_name\":\"%s\",\"platform\":\"%s\"}"
                    .formatted(time, user, country, platform),
                day,
                country,
                platform,
                user));
      } else if (kind < 80) {
        events.add(
            new Generated(
                "{\"event-type\":\"in-app-purchase\",\"time\":%d,\"user-id\":\"%s\",\"purchase_value\":1.5}"
                    .formatted(time, user),
                day,
                null,
                null,
                null));
      } else if (kind < 95) {
        events.add(
            new Generated(
                "{\"event-type\":\"match\",\"time\":%d,\"user-a\":\"%s\",\"user-b\":\"x\"}"
                    .formatted(time, user),
                day,
                null,
                null,
                null));
      } else {
        events.add(new Generated("not json " + i, day, null, null, null));
      }
    }
    return events;
  }

  /** The model: users of init events only, per day, country and platform. */
  private static Map<LocalDate, Set<String>> expected(List<Generated> events) {
    Map<LocalDate, Map<String, Set<String>>> users = new HashMap<>();
    for (Generated g : events) {
      if (g.user() != null) {
        users
            .computeIfAbsent(g.day(), d -> new HashMap<>())
            .computeIfAbsent(g.country() + "/" + g.platform(), k -> new HashSet<>())
            .add(g.user());
      }
    }
    Map<LocalDate, Set<String>> rows = new HashMap<>();
    users.forEach(
        (day, byKey) ->
            rows.put(
                day,
                byKey.entrySet().stream()
                    .map(e -> e.getKey() + "=" + e.getValue().size())
                    .collect(Collectors.toSet())));
    return rows;
  }

  private static Set<String> actual(List<Generated> events, LocalDate day) {
    List<String> json = events.stream().map(Generated::json).collect(Collectors.toList());
    Dataset<Row> raw = SparkTestSession.get().createDataset(json, Encoders.STRING()).toDF("value");
    return DailyDistinctUsers.compute(CleanEvents.parse(raw), day).collectAsList().stream()
        .map(r -> r.getString(1) + "/" + r.getString(2) + "=" + r.getLong(3))
        .collect(Collectors.toSet());
  }

  @Test
  void sparkAgreesWithTheModelOnRandomStreams() {
    for (long seed : new long[] {1, 2, 3}) {
      List<Generated> events = randomStream(seed, 2_500);
      Map<LocalDate, Set<String>> model = expected(events);

      for (int d = 0; d < DAYS; d++) {
        LocalDate day = FIRST_DAY.plusDays(d);
        assertEquals(
            model.getOrDefault(day, Set.of()), actual(events, day), "seed " + seed + " day " + day);
      }
    }
  }

  @Test
  void theOrderOfTheEventsDoesNotChangeTheResult() {
    List<Generated> events = randomStream(7, 2_500);
    List<Generated> shuffled = new ArrayList<>(events);
    Collections.shuffle(shuffled, new Random(99));

    assertEquals(actual(events, FIRST_DAY), actual(shuffled, FIRST_DAY));
  }

  @Test
  void repeatingEveryEventDoesNotChangeTheNumberOfDistinctUsers() {
    List<Generated> events = randomStream(11, 2_500);
    List<Generated> twice = new ArrayList<>(events);
    twice.addAll(events);

    for (int d = 0; d < DAYS; d++) {
      LocalDate day = FIRST_DAY.plusDays(d);
      assertEquals(actual(events, day), actual(twice, day), "day " + day);
    }
  }

  @Test
  void noDayAppearsInTheResultOfAnotherDay() {
    List<Generated> events = randomStream(5, 1_500);
    Set<String> day2 = actual(events, FIRST_DAY.plusDays(1));

    List<Generated> onlyOtherDays =
        events.stream()
            .filter(g -> !g.day().equals(FIRST_DAY.plusDays(1)))
            .collect(Collectors.toList());

    assertEquals(Set.of(), actual(onlyOtherDays, FIRST_DAY.plusDays(1)));
    assertEquals(model(events).get(FIRST_DAY.plusDays(1)), day2);
  }

  private static Map<LocalDate, Set<String>> model(List<Generated> events) {
    return expected(events);
  }

  @Test
  void aSingleUserInEveryCombinationIsCountedOncePerCombination() {
    List<String> json = new ArrayList<>();
    long time = FIRST_DAY.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() + 1000;
    for (String country : COUNTRIES) {
      for (String platform : PLATFORMS) {
        json.add(
            "{\"event-type\":\"init\",\"time\":%d,\"user-id\":\"only\",\"country_name\":\"%s\",\"platform\":\"%s\"}"
                .formatted(time, country, platform));
      }
    }
    Dataset<Row> raw = SparkTestSession.get().createDataset(json, Encoders.STRING()).toDF("value");

    List<Row> rows = DailyDistinctUsers.compute(CleanEvents.parse(raw), FIRST_DAY).collectAsList();

    assertEquals(COUNTRIES.size() * PLATFORMS.size(), rows.size());
    assertEquals(
        Arrays.asList(1L),
        rows.stream().map(r -> r.getLong(3)).distinct().collect(Collectors.toList()));
  }
}
