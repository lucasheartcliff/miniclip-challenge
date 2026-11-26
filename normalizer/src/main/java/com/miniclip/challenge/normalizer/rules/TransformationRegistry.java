package com.miniclip.challenge.normalizer.rules;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * Transformations by name. Adding a transformation is one class plus one {@link #register} call; a
 * rule that names an unknown transformation fails when the rules are loaded, not at run time.
 */
public final class TransformationRegistry {

  private final Map<String, Function<RuleSpec, Transformation>> factories = new HashMap<>();
  private final Set<String> eventLevel = new HashSet<>();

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
   * Registers a transformation that reads the whole event. Rules use it with {@code "input":
   * "event"}. Field and event-level transformations share one set of names.
   *
   * @param name the name rules use
   * @param factory builds the transformation from the rule that uses it
   * @return this registry
   * @throws IllegalArgumentException when the name is already registered
   */
  public TransformationRegistry registerEventLevel(
      String name, Function<RuleSpec, EventTransformation> factory) {
    register(name, spec -> factory.apply(spec)::apply);
    eventLevel.add(name);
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
   * @throws IllegalArgumentException when the name is not registered, or the rule's input does not
   *     match the transformation (one field or the whole event)
   */
  public Transformation create(RuleSpec spec) {
    Function<RuleSpec, Transformation> factory = factories.get(spec.transformation());
    if (factory == null) {
      throw new IllegalArgumentException(
          "Rule for '"
              + spec.label()
              + "' uses an unknown transformation: "
              + spec.transformation());
    }
    boolean readsEvent = eventLevel.contains(spec.transformation());
    if (readsEvent != spec.readsWholeEvent()) {
      throw new IllegalArgumentException(
          "Rule for '"
              + spec.label()
              + "' uses "
              + spec.transformation()
              + (readsEvent
                  ? ", which reads the whole event, so the rule needs \"input\": \"event\""
                  : ", which reads one field, so the rule cannot have \"input\": \"event\""));
    }
    return factory.apply(spec);
  }
}
