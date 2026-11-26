package com.miniclip.challenge.normalizer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniclip.challenge.common.event.CleanEventContract;
import com.miniclip.challenge.normalizer.rules.NormalizationResult;
import com.miniclip.challenge.normalizer.rules.Normalizer;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Checks, before the normalizer starts, that its rules still produce what the Spark jobs read. It
 * cleans one valid raw event of each type ({@code contract-samples.json}) and compares the result
 * with {@link CleanEventContract}. A rules file that renames or drops a field the jobs need stops
 * the service at startup instead of giving nulls downstream.
 */
final class ContractSelfTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final String SAMPLES = "contract-samples.json";

  private ContractSelfTest() {}

  /**
   * Checks a normalizer against the contract.
   *
   * @param normalizer the rules to check
   * @return the same normalizer, so a caller can check and use it in one expression
   * @throws IllegalStateException listing every problem when the contract is broken
   */
  static Normalizer verified(Normalizer normalizer) {
    List<String> problems = new ArrayList<>();
    for (JsonNode sample : samples()) {
      String type = sample.path(CleanEventContract.EVENT_TYPE).asText();
      switch (normalizer.normalize(sample)) {
        case NormalizationResult.Clean clean ->
            problems.addAll(CleanEventContract.violations(clean.event()));
        case NormalizationResult.Unknown unknown ->
            problems.add(type + ": the rules reject the sample event (" + unknown.reason() + ")");
      }
    }
    if (!problems.isEmpty()) {
      throw new IllegalStateException(
          "The rules break the clean-event contract the Spark jobs rely on: "
              + String.join("; ", problems));
    }
    return normalizer;
  }

  /** The sample raw events, one per event type. */
  static List<JsonNode> samples() {
    try (InputStream in = ContractSelfTest.class.getClassLoader().getResourceAsStream(SAMPLES)) {
      if (in == null) {
        throw new IllegalStateException(SAMPLES + " not found on the classpath");
      }
      List<JsonNode> samples = new ArrayList<>();
      MAPPER.readTree(in).forEach(samples::add);
      return List.copyOf(samples);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }
}
