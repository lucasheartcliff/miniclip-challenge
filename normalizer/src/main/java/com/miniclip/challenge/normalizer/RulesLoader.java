package com.miniclip.challenge.normalizer;

import com.miniclip.challenge.normalizer.rules.Mapping;
import com.miniclip.challenge.normalizer.rules.Normalizer;
import com.miniclip.challenge.normalizer.rules.TransformationRegistry;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Loads the data-quality rules and mappings, from the image or from files mounted at deploy time
 * (ADR 0026). Every problem is found here, before the service starts: a missing file, an invalid
 * rule or a mapping the rules name but nobody provides.
 */
final class RulesLoader {

  /** Mappings shipped in the image, by name. */
  static final Map<String, String> SHIPPED_MAPPINGS = Map.of("countries", "mappings/countries.csv");

  private RulesLoader() {}

  /**
   * Loads the rules.
   *
   * @param rulesFile a rules JSON file, or null for the rules shipped in the image
   * @param mappingsDir a directory of {@code <name>.csv} files that add or replace mappings, or
   *     null for the shipped mappings only
   * @return the normalizer
   * @throws IllegalStateException when the file or the directory cannot be used
   * @throws IllegalArgumentException when a rule or a mapping is invalid
   */
  static Normalizer load(Path rulesFile, Path mappingsDir) {
    TransformationRegistry registry = TransformationRegistry.standard(mappings(mappingsDir));
    if (rulesFile == null) {
      return Normalizer.standard(registry);
    }
    if (!Files.isRegularFile(rulesFile) || !Files.isReadable(rulesFile)) {
      throw new IllegalStateException("NORMALIZER_RULES_FILE is not a readable file: " + rulesFile);
    }
    try (InputStream in = Files.newInputStream(rulesFile)) {
      return Normalizer.fromJson(in, registry);
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read " + rulesFile, e);
    }
  }

  /**
   * The shipped mappings, then every {@code <name>.csv} of the directory, which replaces a shipped
   * mapping of the same name.
   */
  static Map<String, Mapping> mappings(Path mappingsDir) {
    Map<String, Mapping> mappings = new HashMap<>();
    SHIPPED_MAPPINGS.forEach(
        (name, resource) -> mappings.put(name, Mapping.fromClasspath(resource)));
    if (mappingsDir == null) {
      return Map.copyOf(mappings);
    }
    if (!Files.isDirectory(mappingsDir)) {
      throw new IllegalStateException("NORMALIZER_MAPPINGS_DIR is not a directory: " + mappingsDir);
    }
    try (DirectoryStream<Path> files = Files.newDirectoryStream(mappingsDir, "*.csv")) {
      for (Path file : files) {
        String name = file.getFileName().toString().replaceFirst("\\.csv$", "");
        try (InputStream in = Files.newInputStream(file)) {
          mappings.put(name, Mapping.fromCsv(in));
        } catch (IllegalArgumentException e) {
          throw new IllegalArgumentException("Invalid mapping " + file + ": " + e.getMessage(), e);
        }
      }
    } catch (IOException e) {
      throw new UncheckedIOException("Cannot read " + mappingsDir, e);
    }
    return Map.copyOf(mappings);
  }
}
