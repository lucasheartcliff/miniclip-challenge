package com.miniclip.challenge.normalizer.rules;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Transformations by name. Adding a transformation is one class plus one {@link #register} call; a
 * rule that names an unknown transformation fails when the rules are loaded, not at run time.
 */
public final class TransformationRegistry {

  private final Map<String, Function<RuleSpec, Transformation>> factories = new HashMap<>();

  /**
   * Registers a transformation.
   *
   * @param name the name rules use
   * @param factory builds the transformation from the rule that uses it
   * @return this registry
   * @throws IllegalArgumentException when the name is already registered
   */
  public TransformationRegistry register(String name, Function<RuleSpec, Transformation> factory) {
    if (factories.putIfAbsent(name, factory) != null) {
      throw new IllegalArgumentException("Transformation already registered: " + name);
    }
    return this;
  }

  /**
   * The standard registry: {@code uppercase}, {@code map-id} and {@code to-text}.
   *
   * @param mappings the mappings {@code map-id} rules can refer to, by name
   * @return the registry
   */
  public static TransformationRegistry standard(Map<String, Mapping> mappings) {
    return new TransformationRegistry()
        .register("uppercase", spec -> Transformations.uppercase())
        .register("to-text", spec -> Transformations.toText())
        .register(
            "map-id",
            spec -> {
              Mapping mapping = mappings.get(spec.mapping());
              if (mapping == null) {
                throw new IllegalArgumentException(
                    "Rule for '" + spec.field() + "' uses an unknown mapping: " + spec.mapping());
              }
              return Transformations.mapId(mapping);
            });
  }

  /**
   * Builds the transformation a rule asks for.
   *
   * @param spec the rule
   * @return the transformation
   * @throws IllegalArgumentException when the name is not registered
   */
  public Transformation create(RuleSpec spec) {
    Function<RuleSpec, Transformation> factory = factories.get(spec.transformation());
    if (factory == null) {
      throw new IllegalArgumentException(
          "Rule for '"
              + spec.field()
              + "' uses an unknown transformation: "
              + spec.transformation());
    }
    return factory.apply(spec);
  }
}
