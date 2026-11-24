package com.miniclip.challenge.normalizer.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;

class MappingTest {

  private static Mapping csv(String text) {
    return Mapping.fromCsv(new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));
  }

  // UT-N-8: the shipped country mapping is complete and well formed
  @Test
  void shippedCountryMappingCoversEveryIsoCodeAndEveryNameIsUpperCase() {
    Mapping countries = Mapping.fromClasspath("mappings/countries.csv");
    Set<String> iso = new HashSet<>(Set.of(Locale.getISOCountries()));

    for (String code : countries.ids()) {
      assertTrue(code.matches("[A-Z]{2}"), "bad code " + code);
      String name = countries.lookup(code).orElseThrow();
      assertEquals(name.toUpperCase(Locale.ROOT), name, "name of " + code + " is not upper case");
      iso.remove(code);
    }
    assertEquals(Set.of(), iso, "ISO codes missing from the mapping");
    assertEquals(Optional.of("BRAZIL"), countries.lookup("BR"));
    assertEquals(Optional.empty(), countries.lookup("br"));
  }

  @Test
  void duplicateIdsAreRejected() {
    assertThrows(IllegalArgumentException.class, () -> csv("id,name\nBR,BRAZIL\nBR,BRASIL\n"));
  }

  @Test
  void malformedLinesAreRejected() {
    assertThrows(IllegalArgumentException.class, () -> csv("id,name\nBR\n"));
    assertThrows(IllegalArgumentException.class, () -> csv("id,name\n,NOBODY\n"));
    assertThrows(IllegalArgumentException.class, () -> csv("id,name\nBR, \n"));
  }

  @Test
  void blankLinesAreIgnoredAndTheHeaderIsSkipped() {
    Mapping mapping = csv("id,name\n\nAR,ARGENTINA\n\n");

    assertEquals(1, mapping.size());
    assertEquals(Optional.of("ARGENTINA"), mapping.lookup("AR"));
  }
}
