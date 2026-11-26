package com.miniclip.challenge.normalizer.rules;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Applies the data-quality rules to an event. It knows nothing about Kafka and never changes its
 * input: a clean event is a new object, and a failure leaves the original for the caller to keep.
 *
 * <p>Rules run in the order of the rules file. A rule whose field is absent, or whose {@code
 * events} list does not name the event's type, is skipped (for example the second player's
 * post-match info is optional). A {@code new-field} rule never overwrites: when its target already
 * exists the event is unknown with reason {@value #TARGET_EXISTS}. The first rule that fails stops
 * the event.
 */
public final class Normalizer {

  /** Reason of an event that already has the field a {@code new-field} rule would write. */
  public static final String TARGET_EXISTS = "target-exists";

  private static final ObjectMapper MAPPER = new ObjectMapper();

  private final List<Rule> rules;

  private Normalizer(List<Rule> rules) {
    this.rules = rules;
  }

  /**
   * Builds a normalizer from a rules file.
   *
   * @param rulesJson JSON of the form {@code {"rules":[{field, transformation, new-field, target,
   *     mapping, events}]}}
   * @param registry the available transformations
   * @return the normalizer
   * @throws IllegalArgumentException when a rule is invalid (see {@link RuleValidator})
   */
  public static Normalizer fromJson(InputStream rulesJson, TransformationRegistry registry) {
    try {
      JsonNode root = MAPPER.readTree(rulesJson);
      List<Rule> rules = new ArrayList<>();
      for (JsonNode node : root.path("rules")) {
        rules.add(RuleValidator.toRule(MAPPER.treeToValue(node, RuleSpec.class), registry));
      }
      return new Normalizer(List.copyOf(rules));
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read the rules", e);
    }
  }

  /**
   * The rules shipped with the project ({@code quality-rules.json}) and the standard
   * transformations, with the country mapping from {@code mappings/countries.csv}.
   *
   * @return the normalizer
   */
  public static Normalizer standard() {
    return standard(
        TransformationRegistry.standard(
            Map.of("countries", Mapping.fromClasspath("mappings/countries.csv"))));
  }

  /**
   * The rules shipped with the project ({@code quality-rules.json}) with the given transformations.
   *
   * @param registry the available transformations and the mappings they use
   * @return the normalizer
   */
  public static Normalizer standard(TransformationRegistry registry) {
    try (InputStream in =
        Normalizer.class.getClassLoader().getResourceAsStream("quality-rules.json")) {
      if (in == null) {
        throw new IllegalStateException("quality-rules.json not found on the classpath");
      }
      return fromJson(in, registry);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /**
   * Applies the rules.
   *
   * @param event the event as a JSON object
   * @return a clean copy, or the reason the event cannot be cleaned
   */
  public NormalizationResult normalize(JsonNode event) {
    ObjectNode copy = event.deepCopy();
    for (Rule rule : rules) {
      JsonNode value = JsonPaths.get(copy, rule.sourcePath());
      if (value == null || !rule.appliesTo(copy)) {
        continue;
      }
      if (rule.newField() && JsonPaths.get(copy, rule.targetPath()) != null) {
        return new NormalizationResult.Unknown(TARGET_EXISTS);
      }
      switch (rule.transformation().apply(value)) {
        case TransformationResult.Success success ->
            JsonPaths.set(copy, rule.targetPath(), success.value());
        case TransformationResult.Failure failure -> {
          return new NormalizationResult.Unknown(failure.reason());
        }
      }
    }
    return new NormalizationResult.Clean(copy);
  }
}
