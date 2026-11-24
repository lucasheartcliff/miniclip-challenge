package com.miniclip.challenge.common.schema;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.fasterxml.jackson.databind.JsonNode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class SchemaParserTest {

  private static JsonNode parse(String json) throws IOException {
    return SchemaParser.parse(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
  }

  @Test
  void parsesObjectsArraysAndScalars() throws IOException {
    JsonNode node = parse("{\"a\":[1,\"x\",true,null],\"b\":{\"c\":2.5}}");

    assertEquals(4, node.get("a").size());
    assertEquals("x", node.get("a").get(1).asText());
    assertEquals(2.5, node.get("b").get("c").asDouble());
  }

  /** UT-C-3: the duplicated minimum of game-tier is read as minimum 1 and maximum 5. */
  @Test
  void secondLargerMinimumBecomesMaximum() throws IOException {
    JsonNode node = parse("{\"minimum\":1,\"minimum\":5}");

    assertEquals(1, node.get("minimum").asInt());
    assertEquals(5, node.get("maximum").asInt());
  }

  @Test
  void otherDuplicatedKeysAreRejected() {
    assertThrows(IllegalArgumentException.class, () -> parse("{\"type\":\"a\",\"type\":\"b\"}"));
  }

  @Test
  void duplicatedMinimumIsRejectedWhenMaximumAlreadyExists() {
    assertThrows(
        IllegalArgumentException.class, () -> parse("{\"maximum\":9,\"minimum\":1,\"minimum\":5}"));
  }

  @Test
  void duplicatedMinimumIsRejectedWhenSecondIsNotLarger() {
    assertThrows(IllegalArgumentException.class, () -> parse("{\"minimum\":5,\"minimum\":1}"));
    assertThrows(IllegalArgumentException.class, () -> parse("{\"minimum\":1,\"minimum\":\"x\"}"));
  }
}
