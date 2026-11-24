package com.miniclip.challenge.e2e;

import com.miniclip.challenge.e2e.Kafka.Out;
import java.time.Instant;

/** Builds raw events as the generator would send them (lower-case platform, ISO country code). */
final class Events {

  private Events() {}

  static Out init(Instant time, String user, String country, String platform) {
    return new Out(
        user,
        "{\"event-type\":\"init\",\"time\":%d,\"user-id\":\"%s\",\"country\":\"%s\",\"platform\":\"%s\"}"
            .formatted(time.toEpochMilli(), user, country, platform));
  }

  static Out purchase(Instant time, String user, String value) {
    return new Out(
        user,
        ("{\"event-type\":\"in-app-purchase\",\"time\":%d,\"user-id\":\"%s\","
                + "\"purchase_value\":%s,\"product-id\":\"p1\"}")
            .formatted(time.toEpochMilli(), user, value));
  }

  /** A match; the key is {@code user-a}, like the generator's. */
  static Out match(Instant time, String userA, String userB) {
    String info =
        "{\"coin-balance-after-match\":10,\"level-after-match\":2,\"device\":\"d\",\"platform\":\"android\"}";
    return new Out(
        userA,
        ("{\"event-type\":\"match\",\"time\":%d,\"user-a\":\"%s\",\"user-b\":\"%s\","
                + "\"user-a-postmatch-info\":%s,\"user-b-postmatch-info\":%s,"
                + "\"winner\":\"%s\",\"game-tier\":3,\"duration\":60}")
            .formatted(time.toEpochMilli(), userA, userB, info, info, userA));
  }
}
