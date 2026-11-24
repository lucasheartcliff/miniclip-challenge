package com.miniclip.challenge.normalizer.rules;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/** A lookup table from an id to a name, loaded from a two-column CSV ({@code id,name}). */
public final class Mapping {

  private final Map<String, String> names;

  private Mapping(Map<String, String> names) {
    this.names = names;
  }

  /**
   * Reads a mapping from CSV. The first line is a header.
   *
   * @param in the CSV, UTF-8
   * @return the mapping
   * @throws IllegalArgumentException when a line is malformed or an id is repeated
   */
  public static Mapping fromCsv(InputStream in) {
    Map<String, String> names = new HashMap<>();
    try (BufferedReader reader =
        new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
      String line = reader.readLine();
      int number = 1;
      while ((line = reader.readLine()) != null) {
        number++;
        if (line.isBlank()) {
          continue;
        }
        String[] parts = line.split(",", 2);
        if (parts.length != 2 || parts[0].isBlank() || parts[1].isBlank()) {
          throw new IllegalArgumentException("Malformed mapping line " + number + ": " + line);
        }
        if (names.put(parts[0], parts[1]) != null) {
          throw new IllegalArgumentException("Duplicate id in mapping: " + parts[0]);
        }
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return new Mapping(names);
  }

  /**
   * Loads a mapping packaged in the classpath.
   *
   * @param resource path of the CSV, for example {@code mappings/countries.csv}
   * @return the mapping
   */
  public static Mapping fromClasspath(String resource) {
    try (InputStream in = Mapping.class.getClassLoader().getResourceAsStream(resource)) {
      if (in == null) {
        throw new IllegalStateException("Mapping not found on the classpath: " + resource);
      }
      return fromCsv(in);
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** The name for an id, or empty when the id is unknown. */
  public Optional<String> lookup(String id) {
    return Optional.ofNullable(names.get(id));
  }

  /** Number of ids in the mapping. */
  public int size() {
    return names.size();
  }

  /** All the ids. */
  public Iterable<String> ids() {
    return names.keySet();
  }
}
