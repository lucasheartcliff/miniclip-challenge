package com.miniclip.challenge.common;

import com.fasterxml.jackson.databind.JsonNode;
import com.miniclip.challenge.common.json.EventJson;
import java.nio.charset.StandardCharsets;

/** Valid sample payloads shared by the tests. */
public final class Samples {

  public static final String INIT =
      """
      {"event-type":"init","time":1700000000000,"user-id":"u1","country":"BR","platform":"android"}""";

  public static final String PURCHASE =
      """
      {"event-type":"in-app-purchase","time":1700000000000,"purchase_value":9.99,\
      "user-id":"u1","product-id":"coins-100"}""";

  public static final String MATCH =
      """
      {"event-type":"match","time":1700000000000,"user-a":"u1","user-b":"u2",\
      "user-a-postmatch-info":{"coin-balance-after-match":10,"level-after-match":2,\
      "device":"pixel","platform":"android"},\
      "user-b-postmatch-info":{"coin-balance-after-match":5,"level-after-match":1,\
      "device":"iphone","platform":"ios"},\
      "winner":"u1","game-tier":3,"duration":120}""";

  private Samples() {}

  /** Parses a sample into a tree. */
  public static JsonNode tree(String json) {
    return EventJson.readTree(json.getBytes(StandardCharsets.UTF_8));
  }
}
