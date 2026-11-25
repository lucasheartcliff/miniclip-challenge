package com.miniclip.challenge.normalizer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.miniclip.challenge.common.Samples;
import com.miniclip.challenge.common.json.EventJson;
import com.miniclip.challenge.common.schema.EventSchemaValidator;
import com.miniclip.challenge.normalizer.rules.Normalizer;
import com.miniclip.challenge.normalizer.rules.TransformationRegistry;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.apache.kafka.common.serialization.ByteArrayDeserializer;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.streams.StreamsConfig;
import org.apache.kafka.streams.TestInputTopic;
import org.apache.kafka.streams.TestOutputTopic;
import org.apache.kafka.streams.TopologyTestDriver;
import org.apache.kafka.streams.test.TestRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The routing rules, without a broker (the integration tests use a real one). */
class RoutingTopologyTest {

  private final RoutingStats stats = new RoutingStats();
  private TopologyTestDriver driver;
  private TestInputTopic<byte[], byte[]> raw;
  private TestOutputTopic<byte[], byte[]> clean;
  private TestOutputTopic<byte[], byte[]> unknown;

  @BeforeEach
  void setUp() {
    Properties props = new Properties();
    props.put(StreamsConfig.APPLICATION_ID_CONFIG, "test");
    props.put(StreamsConfig.BOOTSTRAP_SERVERS_CONFIG, "dummy:1");
    driver =
        new TopologyTestDriver(
            NormalizerTopology.build(
                "raw",
                "clean",
                "unknown",
                EventSchemaValidator.fromClasspath(),
                Normalizer.standard(),
                stats),
            props);
    raw = driver.createInputTopic("raw", new ByteArraySerializer(), new ByteArraySerializer());
    clean =
        driver.createOutputTopic("clean", new ByteArrayDeserializer(), new ByteArrayDeserializer());
    unknown =
        driver.createOutputTopic(
            "unknown", new ByteArrayDeserializer(), new ByteArrayDeserializer());
  }

  @AfterEach
  void tearDown() {
    driver.close();
  }

  private static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  private static String reason(TestRecord<byte[], byte[]> record) {
    return new String(record.headers().lastHeader("reason").value(), StandardCharsets.UTF_8);
  }

  @Test
  void aValidEventIsCleanedAndKeepsItsKey() {
    raw.pipeInput(bytes("u1"), bytes(Samples.INIT));

    TestRecord<byte[], byte[]> out = clean.readRecord();
    JsonNode event = EventJson.readTree(out.value());
    assertArrayEquals(bytes("u1"), out.key());
    assertEquals("ANDROID", event.get("platform").asText());
    assertEquals("BRAZIL", event.get("country_name").asText());
    assertTrue(unknown.isEmpty());
    assertEquals(1L, stats.snapshot().get("clean"));
  }

  @Test
  void anUnmappedCountryGoesToUnknownUnchangedWithTheReason() {
    String payload = Samples.INIT.replace("\"BR\"", "\"ZZ\"");

    raw.pipeInput(bytes("u1"), bytes(payload));

    TestRecord<byte[], byte[]> out = unknown.readRecord();
    assertArrayEquals(bytes(payload), out.value());
    assertEquals("unmapped-id", reason(out));
    assertTrue(clean.isEmpty());
  }

  @Test
  void aSchemaInvalidEventGoesToUnknownUnchanged() {
    String payload = Samples.INIT.replace(",\"country\":\"BR\"", "");

    raw.pipeInput(bytes("u1"), bytes(payload));

    TestRecord<byte[], byte[]> out = unknown.readRecord();
    assertArrayEquals(bytes(payload), out.value());
    assertEquals("schema-invalid", reason(out));
    assertTrue(clean.isEmpty());
  }

  @Test
  void bytesThatAreNotJsonGoToUnknownAsMalformed() {
    byte[] garbage = {0x00, (byte) 0xFF, 0x7B};

    raw.pipeInput(bytes("k"), garbage);

    TestRecord<byte[], byte[]> out = unknown.readRecord();
    assertArrayEquals(garbage, out.value());
    assertEquals("malformed", reason(out));
  }

  @Test
  void emptyAndNullPayloadsAreMalformed() {
    raw.pipeInput(bytes("a"), new byte[0]);
    raw.pipeInput(bytes("b"), (byte[]) null);

    assertEquals("malformed", reason(unknown.readRecord()));
    assertEquals("malformed", reason(unknown.readRecord()));
  }

  @Test
  void aJsonValueThatIsNotAnObjectIsSchemaInvalid() {
    raw.pipeInput(bytes("a"), bytes("[1,2]"));

    assertEquals("schema-invalid", reason(unknown.readRecord()));
  }

  /** A number too large for a double is read as Infinity; it must not break the application. */
  @Test
  void aNonFiniteNumberIsSchemaInvalidNotAnException() {
    String payload = Samples.PURCHASE.replace("9.99", "1e999");

    raw.pipeInput(bytes("u1"), bytes(payload));

    TestRecord<byte[], byte[]> out = unknown.readRecord();
    assertArrayEquals(bytes(payload), out.value());
    assertEquals("schema-invalid", reason(out));
  }

  @Test
  void anUnexpectedErrorInARuleSendsTheEventToUnknownInsteadOfStoppingTheApplication() {
    TransformationRegistry registry =
        TransformationRegistry.standard(java.util.Map.of())
            .register(
                "boom",
                spec ->
                    value -> {
                      throw new IllegalStateException("bug in a transformation");
                    });
    Normalizer exploding =
        Normalizer.fromJson(
            new java.io.ByteArrayInputStream(
                "{\"rules\":[{\"field\":\"platform\",\"transformation\":\"boom\",\"new-field\":false}]}"
                    .getBytes(StandardCharsets.UTF_8)),
            registry);
    Properties props = new Properties();
    props.put(StreamsConfig.APPLICATION_ID_CONFIG, "boom");
    props.put(StreamsConfig.BOOTSTRAP_SERVERS_CONFIG, "dummy:1");
    try (TopologyTestDriver boomDriver =
        new TopologyTestDriver(
            NormalizerTopology.build(
                "raw", "clean", "unknown", EventSchemaValidator.fromClasspath(), exploding, stats),
            props)) {
      boomDriver
          .createInputTopic("raw", new ByteArraySerializer(), new ByteArraySerializer())
          .pipeInput(bytes("k"), bytes(Samples.INIT));

      TestRecord<byte[], byte[]> out =
          boomDriver
              .createOutputTopic(
                  "unknown", new ByteArrayDeserializer(), new ByteArrayDeserializer())
              .readRecord();
      assertArrayEquals(bytes(Samples.INIT), out.value());
      assertEquals("processing-error", reason(out));
    }
  }

  @Test
  void anExistingReasonHeaderIsReplacedNotDuplicated() {
    TestRecord<byte[], byte[]> in = new TestRecord<>(bytes("k"), bytes("nope"));
    in.headers().add("reason", bytes("stale"));

    raw.pipeInput(in);

    TestRecord<byte[], byte[]> out = unknown.readRecord();
    assertEquals(1, out.headers().toArray().length);
    assertEquals("malformed", reason(out));
  }

  @Test
  void anEventNeverGoesToBothTopics() {
    String[] payloads = {
      Samples.INIT,
      Samples.INIT.replace("\"BR\"", "\"ZZ\""),
      Samples.PURCHASE,
      Samples.MATCH,
      "garbage",
      Samples.MATCH.replace("\"winner\":\"u1\",", "")
    };
    for (String payload : payloads) {
      raw.pipeInput(bytes("k"), bytes(payload));
    }

    assertEquals(payloads.length, clean.getQueueSize() + unknown.getQueueSize());
    assertEquals(3, clean.getQueueSize());
    assertEquals(3, unknown.getQueueSize());
  }

  /** CT-3: the clean event differs from the raw one only in the fields the rules change. */
  @Test
  void cleanEventsDifferFromRawOnlyInTheRuleFields() {
    String match = Samples.MATCH.replace("\"platform\":\"android\"", "\"platform\":\"android\"");
    for (String payload : new String[] {Samples.INIT, Samples.PURCHASE, match}) {
      raw.pipeInput(bytes("k"), bytes(payload));
      JsonNode before = Samples.tree(payload);
      JsonNode after = EventJson.readTree(clean.readRecord().value());

      before
          .fieldNames()
          .forEachRemaining(
              name -> {
                if (!java.util.Set.of("platform", "user-a-postmatch-info", "user-b-postmatch-info")
                    .contains(name)) {
                  assertEquals(before.get(name), after.get(name), "field " + name + " changed");
                }
              });
      after
          .fieldNames()
          .forEachRemaining(
              name ->
                  assertTrue(
                      before.has(name) || name.equals("country_name"), "unexpected field " + name));
    }
  }

  // ---- hostile and boundary data found by the QA review ----

  private String cleanField(String payload, String field) {
    raw.pipeInput(bytes("k"), bytes(payload));
    return EventJson.readTree(clean.readRecord().value()).get(field).asText();
  }

  @Test
  void aLowerCaseCountryCodeIsUnmappedBecauseTheMappingIsCaseSensitive() {
    raw.pipeInput(bytes("u1"), bytes(Samples.INIT.replace("\"BR\"", "\"br\"")));

    assertEquals("unmapped-id", reason(unknown.readRecord()));
  }

  @Test
  void aLeadingZeroUserIdStaysADifferentUserFromTheNumber() {
    // 007 as text and 7 as a number are different users on purpose; 42 and "42" are the same.
    assertEquals("007", cleanField(Samples.INIT.replace("\"u1\"", "\"007\""), "user-id"));
    assertEquals("7", cleanField(Samples.INIT.replace("\"u1\"", "7"), "user-id"));
  }

  @Test
  void anIntegerUserIdBeyondTheRangeOfALongIsKeptExactly() {
    String huge = "123456789012345678901234567890";

    assertEquals(huge, cleanField(Samples.INIT.replace("\"u1\"", huge), "user-id"));
  }

  @Test
  void spacesAroundAPlatformAreKeptAndOnlyTheLettersAreUpperCased() {
    assertEquals(
        " ANDROID ", cleanField(Samples.INIT.replace("\"android\"", "\" android \""), "platform"));
  }

  @Test
  void upperCasingUsesFixedUnicodeRules() {
    assertEquals(
        "STRASSE", cleanField(Samples.INIT.replace("\"android\"", "\"straße\""), "platform"));
  }

  @Test
  void anEventTypeInUpperCaseIsNotAValidEvent() {
    raw.pipeInput(bytes("k"), bytes(Samples.INIT.replace("\"init\"", "\"INIT\"")));

    assertEquals("schema-invalid", reason(unknown.readRecord()));
  }

  @Test
  void aNullValueWhereTextIsRequiredIsSchemaInvalid() {
    raw.pipeInput(bytes("k"), bytes(Samples.INIT.replace("\"android\"", "null")));

    assertEquals("schema-invalid", reason(unknown.readRecord()));
  }

  /** Whatever the bytes are, an event ends on exactly one topic and nothing throws. */
  @Test
  void randomBytesAndMutatedEventsAreAlwaysRoutedToExactlyOneTopic() {
    java.util.Random random = new java.util.Random(20260101);
    int inputs = 3_000;
    for (int i = 0; i < inputs; i++) {
      byte[] payload;
      if (i % 3 == 0) {
        payload = new byte[random.nextInt(200)];
        random.nextBytes(payload);
      } else {
        byte[] valid = bytes(i % 3 == 1 ? Samples.INIT : Samples.MATCH);
        payload = valid.clone();
        for (int m = 0, n = 1 + random.nextInt(4); m < n; m++) {
          payload[random.nextInt(payload.length)] = (byte) random.nextInt(256);
        }
      }
      raw.pipeInput(bytes("k" + i), payload);
    }

    assertEquals(inputs, clean.getQueueSize() + unknown.getQueueSize());
  }
}
