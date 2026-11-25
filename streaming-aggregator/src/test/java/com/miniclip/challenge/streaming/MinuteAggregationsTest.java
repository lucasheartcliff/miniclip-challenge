package com.miniclip.challenge.streaming;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.apache.spark.sql.Dataset;
import org.apache.spark.sql.Encoders;
import org.apache.spark.sql.Row;
import org.apache.spark.sql.types.DataTypes;
import org.junit.jupiter.api.Test;

/** The aggregation logic on static data. The watermark has no effect here (see the ITs). */
class MinuteAggregationsTest {

  private static final Duration WM = Duration.ofMinutes(2);
  private static final long M0 = Instant.parse("2026-11-24T12:00:00Z").toEpochMilli();
  private static final long M1 = Instant.parse("2026-11-24T12:01:00Z").toEpochMilli();

  private static String init(long time, String user) {
    return "{\"event-type\":\"init\",\"time\":"
        + time
        + ",\"user-id\":\""
        + user
        + "\",\"country_name\":\"BRAZIL\",\"platform\":\"ANDROID\"}";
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

  private static Dataset<Row> parsed(String... json) {
    return StreamEvents.parse(
        SparkTestSession.get().createDataset(Arrays.asList(json), Encoders.STRING()).toDF("value"));
  }

  private static EnrichedEvent enriched(
      long time, String kind, String country, String amount, String matchKey) {
    EnrichedEvent e = new EnrichedEvent();
    e.setEventTime(new Timestamp(time));
    e.setKind(kind);
    e.setCountryName(country);
    e.setAmount(amount == null ? null : new BigDecimal(amount));
    e.setMatchKey(matchKey);
    return e;
  }

  private static Dataset<EnrichedEvent> enrichedDs(EnrichedEvent... events) {
    return SparkTestSession.get()
        .createDataset(Arrays.asList(events), Encoders.bean(EnrichedEvent.class));
  }

  private static Instant minute(Row row) {
    return row.<Timestamp>getAs("minute").toInstant();
  }

  // UT-S-1
  @Test
  void countsPurchasesPerMinute() {
    List<Row> rows =
        MinuteAggregations.global(
                parsed(
                    purchase(M0 + 1_000, "u1", "1.00"),
                    purchase(M0 + 2_000, "u2", "1.00"),
                    purchase(M1 + 1_000, "u1", "1.00")),
                WM)
            .orderBy("minute")
            .collectAsList();

    assertEquals(2, rows.size());
    assertEquals(Instant.ofEpochMilli(M0), minute(rows.get(0)));
    assertEquals(2L, rows.get(0).<Long>getAs("purchases"));
    assertEquals(1L, rows.get(1).<Long>getAs("purchases"));
  }

  // UT-S-2
  @Test
  void revenueIsAnExactDecimalNeverRounded() {
    Dataset<Row> result =
        MinuteAggregations.global(
            parsed(purchase(M0, "u1", "0.10"), purchase(M0 + 1, "u2", "0.20")), WM);

    assertEquals(DataTypes.createDecimalType(38, 18), result.schema().apply("revenue").dataType());
    assertEquals(
        new BigDecimal("0.30"),
        result.first().<BigDecimal>getAs("revenue").setScale(2),
        "0.1 + 0.2 must be 0.30");
  }

  @Test
  void aMinuteWithOnlyInitsHasZeroRevenueAndZeroPurchases() {
    Row row = MinuteAggregations.global(parsed(init(M0, "u1")), WM).first();

    assertEquals(0L, row.<Long>getAs("purchases"));
    assertEquals(new BigDecimal("0.00"), row.<BigDecimal>getAs("revenue").setScale(2));
    assertEquals(1L, row.<Long>getAs("distinct_users"));
  }

  // UT-S-3
  @Test
  void distinctUsersCoverInitPurchaseAndBothMatchPlayers() {
    Row row =
        MinuteAggregations.global(
                parsed(
                    init(M0, "u1"),
                    purchase(M0 + 1, "u1", "1.00"),
                    purchase(M0 + 2, "u2", "1.00"),
                    // user-b has no post-match info in this payload and still counts
                    match(M0 + 3, "u3", "u4"),
                    match(M0 + 4, "u1", "u4")),
                WM)
            .first();

    assertEquals(4L, row.<Long>getAs("distinct_users"));
  }

  @Test
  void aUserIsCountedOncePerMinuteButAgainInTheNextMinute() {
    List<Row> rows =
        MinuteAggregations.global(parsed(init(M0, "u1"), init(M0 + 5, "u1"), init(M1, "u1")), WM)
            .orderBy("minute")
            .collectAsList();

    assertEquals(1L, rows.get(0).<Long>getAs("distinct_users"));
    assertEquals(1L, rows.get(1).<Long>getAs("distinct_users"));
  }

  @Test
  void eventsThatAreNotValidAreIgnored() {
    List<Row> rows =
        MinuteAggregations.global(
                parsed("garbage", "{\"event-type\":\"init\"}", init(M0, "u1")), WM)
            .collectAsList();

    assertEquals(1, rows.size());
    assertEquals(1L, rows.get(0).<Long>getAs("distinct_users"));
  }

  // UT-S-4
  @Test
  void countryRevenueSumsThePurchasesOfThatCountryPerMinute() {
    List<Row> rows =
        MinuteAggregations.byCountry(
                enrichedDs(
                    enriched(M0 + 1, "purchase", "BRAZIL", "5.00", null),
                    enriched(M0 + 2, "purchase", "BRAZIL", "3.00", null),
                    enriched(M0 + 3, "purchase", "JAPAN", "1.00", null),
                    enriched(M1 + 1, "purchase", "BRAZIL", "2.00", null)),
                WM)
            .orderBy("minute", "country_name")
            .collectAsList();

    assertEquals(
        List.of("BRAZIL=8.00", "JAPAN=1.00", "BRAZIL=2.00"),
        rows.stream()
            .map(
                r ->
                    r.<String>getAs("country_name")
                        + "="
                        + r.<BigDecimal>getAs("revenue").setScale(2))
            .collect(Collectors.toList()));
  }

  // UT-S-5
  @Test
  void aMatchCountsOnceForEachPlayerCountryAndOnceWhenTheyShareACountry() {
    List<Row> rows =
        MinuteAggregations.byCountry(
                enrichedDs(
                    // match m1: a Brazilian against a Japanese player
                    enriched(M0 + 1, "match", "BRAZIL", null, "m1"),
                    enriched(M0 + 1, "match", "JAPAN", null, "m1"),
                    // match m2: two Brazilians
                    enriched(M0 + 2, "match", "BRAZIL", null, "m2"),
                    enriched(M0 + 2, "match", "BRAZIL", null, "m2")),
                WM)
            .orderBy("country_name")
            .collectAsList();

    assertEquals(2L, rows.get(0).<Long>getAs("matches"));
    assertEquals("BRAZIL", rows.get(0).<String>getAs("country_name"));
    assertEquals(1L, rows.get(1).<Long>getAs("matches"));
    assertEquals("JAPAN", rows.get(1).<String>getAs("country_name"));
    assertEquals(new BigDecimal("0.00"), rows.get(0).<BigDecimal>getAs("revenue").setScale(2));
  }

  // UT-S-6
  @Test
  void usersWithoutACountryCountGloballyAndInNoCountryRow() {
    Dataset<Row> perCountry =
        MinuteAggregations.byCountry(
            enrichedDs(
                enriched(M0 + 1, "purchase", null, "9.00", null),
                enriched(M0 + 2, "match", null, null, "m1"),
                enriched(M0 + 3, "purchase", "BRAZIL", "1.00", null)),
            WM);

    Set<String> countries =
        perCountry.collectAsList().stream()
            .map(r -> r.<String>getAs("country_name"))
            .collect(Collectors.toSet());
    assertEquals(Set.of("BRAZIL"), countries);
    assertEquals(
        new BigDecimal("1.00"), perCountry.first().<BigDecimal>getAs("revenue").setScale(2));

    Row global =
        MinuteAggregations.global(
                parsed(purchase(M0 + 1, "ghost", "9.00"), purchase(M0 + 3, "u1", "1.00")), WM)
            .first();
    assertEquals(2L, global.<Long>getAs("purchases"));
    assertEquals(new BigDecimal("10.00"), global.<BigDecimal>getAs("revenue").setScale(2));
  }

  @Test
  void outputColumnsAreTheDocumentedOnes() {
    assertEquals(
        List.of("minute", "purchases", "revenue", "distinct_users"),
        List.of(MinuteAggregations.global(parsed(init(M0, "u")), WM).columns()));
    assertEquals(
        List.of("minute", "country_name", "revenue", "matches"),
        List.of(
            MinuteAggregations.byCountry(
                    enrichedDs(enriched(M0, "purchase", "BRAZIL", "1.00", null)), WM)
                .columns()));
  }

  /** A schema-valid event with a huge time must not break the job: it overflowed before. */
  @Test
  void eventsWithATimeOutsideTheAcceptedRangeAreIgnoredInsteadOfFailing() {
    String huge = init(Long.MAX_VALUE, "huge");
    String negative = init(-1, "negative");
    String hugePurchase = purchase(Long.MAX_VALUE, "huge", "99.00");
    String hugeMatch = match(Long.MAX_VALUE, "a", "b");

    Row row =
        MinuteAggregations.global(
                parsed(huge, negative, hugePurchase, hugeMatch, init(M0, "u1")), WM)
            .first();

    assertEquals(1L, row.<Long>getAs("distinct_users"));
    assertEquals(0L, row.<Long>getAs("purchases"));
    assertEquals(
        1L,
        StreamEvents.perUser(parsed(huge, negative, hugePurchase, hugeMatch, init(M0, "u1")))
            .count());
  }

  @Test
  void theLatestAcceptedTimeIsStillCounted() {
    Row row =
        MinuteAggregations.global(parsed(init(StreamEvents.MAX_EVENT_TIME_MS, "u1")), WM).first();

    assertEquals(1L, row.<Long>getAs("distinct_users"));
  }

  /** ADR 0024: the value is kept as sent; rounding is the job of the presentation layer. */
  @Test
  void valuesWithMoreThanTwoDecimalsAreKeptExactlyAsSent() {
    for (String value :
        List.of("0.999", "0.005", "12.345", "0.1234567890123456", "1234567890.123456789")) {
      Row row = MinuteAggregations.global(parsed(purchase(M0, "u1", value)), WM).first();

      assertEquals(
          0,
          new BigDecimal(value).compareTo(row.<BigDecimal>getAs("revenue")),
          value + " must be kept, was " + row.<BigDecimal>getAs("revenue"));
      assertEquals(1L, row.<Long>getAs("purchases"));
    }
  }

  @Test
  void aSumOfValuesWithManyDecimalsIsExact() {
    Row row =
        MinuteAggregations.global(
                parsed(purchase(M0, "u1", "0.333"), purchase(M0 + 1, "u2", "0.667")), WM)
            .first();

    assertEquals(0, BigDecimal.ONE.compareTo(row.<BigDecimal>getAs("revenue")));
  }

  @Test
  void countryRevenueKeepsEveryDecimalToo() {
    Row row =
        MinuteAggregations.byCountry(
                enrichedDs(enriched(M0, "purchase", "BRAZIL", "12.345", null)), WM)
            .first();

    assertEquals(0, new BigDecimal("12.345").compareTo(row.<BigDecimal>getAs("revenue")));
  }

  /** The sum of a minute must not overflow, which fails the job again after every restart. */
  @Test
  void twoVeryLargeValuesInTheSameMinuteDoNotOverflowTheSum() {
    String largest = "9999999999.999999999999999999"; // 10 integer digits, 18 decimals
    Row row =
        MinuteAggregations.global(
                parsed(purchase(M0, "u1", largest), purchase(M0 + 1, "u2", largest)), WM)
            .first();

    assertEquals(
        0,
        new BigDecimal(largest)
            .multiply(BigDecimal.TWO)
            .compareTo(row.<BigDecimal>getAs("revenue")));
    assertEquals(2L, row.<Long>getAs("purchases"));
  }

  /** ADR 0024: beyond 10 integer digits the amount is read as missing; the job must not fail. */
  @Test
  void aValueBeyondTheRepresentableRangeIsReadAsMissingInsteadOfFailingTheJob() {
    String absurd = "99999999999999999999"; // 20 integer digits

    Row row =
        MinuteAggregations.global(
                parsed(purchase(M0, "u1", absurd), purchase(M0 + 1, "u2", absurd)), WM)
            .first();

    assertEquals(2L, row.<Long>getAs("purchases"));
    assertEquals(0, BigDecimal.ZERO.compareTo(row.<BigDecimal>getAs("revenue")));
  }
}
