package com.miniclip.challenge.normalizer.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import org.junit.jupiter.api.Test;

class JsonPathsTest {

  private static ObjectNode object(String json) throws Exception {
    return (ObjectNode) new ObjectMapper().readTree(json);
  }

  @Test
  void getFollowsDottedPaths() throws Exception {
    ObjectNode root = object("{\"a\":{\"b\":{\"c\":1}},\"d\":2}");

    assertEquals(1, JsonPaths.get(root, "a.b.c").asInt());
    assertEquals(2, JsonPaths.get(root, "d").asInt());
  }

  @Test
  void getReturnsNullWhenAStepIsMissingOrNotAnObject() throws Exception {
    ObjectNode root = object("{\"a\":5}");

    assertNull(JsonPaths.get(root, "x"));
    assertNull(JsonPaths.get(root, "a.b"));
    assertNull(JsonPaths.get(root, "x.y"));
  }

  @Test
  void setCreatesMissingParents() throws Exception {
    ObjectNode root = object("{}");

    JsonPaths.set(root, "a.b", TextNode.valueOf("v"));

    assertEquals("v", root.at("/a/b").asText());
  }

  @Test
  void setReplacesANonObjectParent() throws Exception {
    ObjectNode root = object("{\"a\":5}");

    JsonPaths.set(root, "a.b", TextNode.valueOf("v"));

    assertEquals("v", root.at("/a/b").asText());
  }
}
