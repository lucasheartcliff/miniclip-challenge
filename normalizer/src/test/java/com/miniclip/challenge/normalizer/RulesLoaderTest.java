package com.miniclip.challenge.normalizer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.miniclip.challenge.normalizer.rules.NormalizationResult;
import com.miniclip.challenge.normalizer.rules.Normalizer;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RulesLoaderTest {

  private static final ObjectMapper MAPPER = new ObjectMapper();
  private static final String INIT =
      "{\"event-type\":\"init\",\"time\":1,\"user-id\":\"u1\",\"country\":\"BR\",\"platform\":\"android\"}";

  @TempDir Path dir;

  private static JsonNode clean(Normalizer normalizer, String event) throws Exception {
    return assertInstanceOf(
            NormalizationResult.Clean.class, normalizer.normalize(MAPPER.readTree(event)))
        .event();
  }

  private Path write(String name, String content) throws Exception {
    Path file = dir.resolve(name);
    Files.createDirectories(file.getParent());
    return Files.writeString(file, content);
  }

  @Test
  void withoutFilesItUsesTheShippedRulesAndMappings() throws Exception {
    JsonNode result = clean(RulesLoader.load(null, null), INIT);

    assertEquals("ANDROID", result.get("platform").asText());
    assertEquals("BRAZIL", result.get("country_name").asText());
  }

  @Test
  void aRulesFileReplacesTheShippedRules() throws Exception {
    Path rules =
        write(
            "rules.json",
            "{\"rules\":[{\"field\":\"platform\",\"transformation\":\"uppercase\",\"new-field\":true,\"target\":\"platform_upper\"}]}");

    JsonNode result = clean(RulesLoader.load(rules, null), INIT);

    assertEquals("android", result.get("platform").asText());
    assertEquals("ANDROID", result.get("platform_upper").asText());
    assertEquals(true, result.path("country_name").isMissingNode());
  }

  @Test
  void aMappingFileReplacesTheShippedMappingOfTheSameName() throws Exception {
    write("mappings/countries.csv", "code,name\nBR,BRASIL\n");

    JsonNode result = clean(RulesLoader.load(null, dir.resolve("mappings")), INIT);

    assertEquals("BRASIL", result.get("country_name").asText());
  }

  @Test
  void aMappingFileWithANewNameAddsAMappingAndKeepsTheShippedOnes() throws Exception {
    write("mappings/products.csv", "code,name\ncue-1,GOLD CUE\n");
    write("mappings/notes.txt", "ignored, not a csv");
    Path rules =
        write(
            "rules.json",
            "{\"rules\":["
                + "{\"field\":\"country\",\"transformation\":\"map-id\",\"mapping\":\"countries\",\"new-field\":true,\"target\":\"country_name\"},"
                + "{\"field\":\"product-id\",\"transformation\":\"map-id\",\"mapping\":\"products\",\"new-field\":true,\"target\":\"product_name\"}]}");

    Normalizer normalizer = RulesLoader.load(rules, dir.resolve("mappings"));

    assertEquals("BRAZIL", clean(normalizer, INIT).get("country_name").asText());
    assertEquals(
        "GOLD CUE",
        clean(normalizer, "{\"event-type\":\"in-app-purchase\",\"product-id\":\"cue-1\"}")
            .get("product_name")
            .asText());
    assertEquals(
        java.util.Set.of("countries", "products"),
        RulesLoader.mappings(dir.resolve("mappings")).keySet());
  }

  @Test
  void aMissingRulesFileStopsTheService() {
    String message =
        assertThrows(
                IllegalStateException.class, () -> RulesLoader.load(dir.resolve("nope.json"), null))
            .getMessage();

    assertTrue(message.startsWith("NORMALIZER_RULES_FILE is not a readable file"), message);
  }

  @Test
  void aRulesFileThatIsADirectoryStopsTheService() {
    assertThrows(IllegalStateException.class, () -> RulesLoader.load(dir, null));
  }

  @Test
  void aMissingMappingsDirectoryStopsTheService() throws Exception {
    Path file = write("file.csv", "code,name\n");

    assertThrows(IllegalStateException.class, () -> RulesLoader.load(null, dir.resolve("nope")));
    assertThrows(IllegalStateException.class, () -> RulesLoader.load(null, file));
  }

  @Test
  void anInvalidMappingFileNamesTheFile() throws Exception {
    write("mappings/countries.csv", "code,name\nBR,BRAZIL\nBR,BRASIL\n");

    String message =
        assertThrows(
                IllegalArgumentException.class,
                () -> RulesLoader.load(null, dir.resolve("mappings")))
            .getMessage();

    assertTrue(message.contains("countries.csv"), message);
  }

  @Test
  void anInvalidRuleInTheFileStopsTheService() throws Exception {
    Path rules =
        write(
            "rules.json",
            "{\"rules\":[{\"field\":\"platform\",\"transformation\":\"uppercase\"}]}");

    assertThrows(IllegalArgumentException.class, () -> RulesLoader.load(rules, null));
  }

  @Test
  void aRuleNamingAMappingNobodyProvidesStopsTheService() throws Exception {
    Path rules =
        write(
            "rules.json",
            "{\"rules\":[{\"field\":\"product-id\",\"transformation\":\"map-id\",\"mapping\":\"products\",\"new-field\":true,\"target\":\"p\"}]}");

    assertThrows(IllegalArgumentException.class, () -> RulesLoader.load(rules, null));
  }
}
