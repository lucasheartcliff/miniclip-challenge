package com.miniclip.challenge.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Encoders;
import org.apache.spark.sql.Row;
import org.junit.jupiter.api.Test;

class DailyDistinctUsersTest {

  private static final LocalDate DAY = LocalDate.parse("2026-11-24");
  private static final long NOON = Instant.parse("2026-11-24T12:00:00Z").toEpochMilli();

  private static String init(long time, String user, String country, String platform) {
    return "{\"event-type\":\"init\",\"time\":"
        + time
        + ",\"user-id\":\""
        + user
        + "\",\"country\":\"XX\",\"country_name\":\""
        + country
        + "\",\"platform\":\""
        + platform
        + "\"}";
  }

  private static Dataset<Row> events(String... json) {
    Dataset<Row> raw =
        SparkTestSession.get().createDataset(Arrays.asList(json), Encoders.STRING()).toDF("value");
    return CleanEvents.parse(raw);
  }

  /** Rows as "COUNTRY/PLATFORM=n". */
  private static Set<String> rows(Dataset<Row> result) {
    return result.collectAsList().stream()
        .map(r -> r.getString(1) + "/" + r.getString(2) + "=" + r.getLong(3))
        .collect(Collectors.toSet());
  }

  // UT-B-1
  @Test
  void countsDistinctUsersPerCountryAndPlatform() {
    Dataset<Row> result =
        DailyDistinctUsers.compute(
            events(
                init(NOON, "u1", "BRAZIL", "ANDROID"),
                init(NOON, "u2", "BRAZIL", "ANDROID"),
                init(NOON, "u3", "BRAZIL", "IOS"),
                init(NOON, "u4", "UNITED STATES", "ANDROID")),
            DAY);

    assertEquals(
        Set.of("BRAZIL/ANDROID=2", "BRAZIL/IOS=1", "UNITED STATES/ANDROID=1"), rows(result));
  }

  // UT-B-2
  @Test
  void aUserWithSeveralInitsInTheSameCombinationCountsOnce() {
    Dataset<Row> result =
        DailyDistinctUsers.compute(
            events(
                init(NOON, "u1", "BRAZIL", "ANDROID"),
                init(NOON + 1000, "u1", "BRAZIL", "ANDROID"),
                init(NOON + 2000, "u1", "BRAZIL", "ANDROID")),
            DAY);

    assertEquals(Set.of("BRAZIL/ANDROID=1"), rows(result));
  }

  // UT-B-3
  @Test
  void aUserInTwoCombinationsCountsInEachSoRowsCanOverlap() {
    Dataset<Row> result =
        DailyDistinctUsers.compute(
            events(init(NOON, "u1", "BRAZIL", "ANDROID"), init(NOON, "u1", "BRAZIL", "IOS")), DAY);

    assertEquals(Set.of("BRAZIL/ANDROID=1", "BRAZIL/IOS=1"), rows(result));
  }

  // UT-B-4
  @Test
  void theDayBoundariesAreUtc() {
    long lastMsOfDay = Instant.parse("2026-11-24T23:59:59.999Z").toEpochMilli();
    long firstMsOfNextDay = Instant.parse("2026-11-25T00:00:00.000Z").toEpochMilli();
    long firstMsOfDay = Instant.parse("2026-11-24T00:00:00.000Z").toEpochMilli();
    long lastMsOfPreviousDay = Instant.parse("2026-11-23T23:59:59.999Z").toEpochMilli();

    Dataset<Row> result =
        DailyDistinctUsers.compute(
            events(
                init(firstMsOfDay, "in1", "BRAZIL", "ANDROID"),
                init(lastMsOfDay, "in2", "BRAZIL", "ANDROID"),
                init(firstMsOfNextDay, "out1", "BRAZIL", "ANDROID"),
                init(lastMsOfPreviousDay, "out2", "BRAZIL", "ANDROID")),
            DAY);

    assertEquals(Set.of("BRAZIL/ANDROID=2"), rows(result));
  }

  // UT-B-5
  @Test
  void onlyInitEventsCount() {
    String purchase =
        "{\"event-type\":\"in-app-purchase\",\"time\":"
            + NOON
            + ",\"user-id\":\"p1\",\"purchase_value\":1.5,\"product-id\":\"x\"}";
    String match =
        "{\"event-type\":\"match\",\"time\":"
            + NOON
            + ",\"user-a\":\"m1\",\"user-b\":\"m2\",\"winner\":\"m1\"}";

    Dataset<Row> result =
        DailyDistinctUsers.compute(
            events(purchase, match, init(NOON, "u1", "BRAZIL", "ANDROID")), DAY);

    assertEquals(Set.of("BRAZIL/ANDROID=1"), rows(result));
  }

  // UT-B-6
  @Test
  void anEmptyInputGivesAnEmptyResult() {
    Dataset<Row> result = DailyDistinctUsers.compute(events(), DAY);

    assertEquals(0, result.count());
    assertEquals(
        List.of("day", "country_name", "platform", "distinct_users"), List.of(result.columns()));
  }

  @Test
  void rowsThatAreNotValidEventsAreIgnored() {
    Dataset<Row> result =
        DailyDistinctUsers.compute(
            events(
                "not json at all",
                "{\"event-type\":\"init\",\"time\":" + NOON + "}",
                init(NOON, "u1", "BRAZIL", "ANDROID")),
            DAY);

    assertEquals(Set.of("BRAZIL/ANDROID=1"), rows(result));
  }

  @Test
  void theDayColumnHoldsTheComputedDay() {
    Dataset<Row> result =
        DailyDistinctUsers.compute(events(init(NOON, "u1", "BRAZIL", "ANDROID")), DAY);

    assertTrue(
        result.collectAsList().stream()
            .allMatch(r -> r.getDate(0).toString().equals("2026-11-24")));
  }
}
