package com.miniclip.challenge.normalizer.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.DoubleNode;
import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.TextNode;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class TransformationsTest {

  private static final TransformationResult INVALID =
      new TransformationResult.Failure("invalid-value");

  @Test
  void uppercaseUsesAFixedLocale() {
    // A Turkish default locale would turn "i" into a dotted capital I.
    assertEquals(
        new TransformationResult.Success(TextNode.valueOf("IOS")),
        Transformations.uppercase().apply(TextNode.valueOf("ios")));
  }

  @Test
  void uppercaseRejectsNonText() {
    assertEquals(INVALID, Transformations.uppercase().apply(IntNode.valueOf(1)));
  }

  @Test
  void toTextAcceptsTextAndIntegersOnly() {
    assertEquals(
        new TransformationResult.Success(TextNode.valueOf("7")),
        Transformations.toText().apply(IntNode.valueOf(7)));
    assertEquals(INVALID, Transformations.toText().apply(BooleanNode.TRUE));
    assertEquals(INVALID, Transformations.toText().apply(DoubleNode.valueOf(1.5)));
  }

  @Test
  void mapIdRejectsNonText() {
    Mapping mapping =
        Mapping.fromCsv(
            new ByteArrayInputStream("id,name\nA,B\n".getBytes(StandardCharsets.UTF_8)));

    assertEquals(INVALID, Transformations.mapId(mapping).apply(IntNode.valueOf(1)));
  }
}
