import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Checks the documentation and exits with status 1 when something is wrong. Run it from the
 * repository root: {@code java scripts/CheckDocs.java}. CI runs it in the lint stage.
 *
 * <ul>
 *   <li>Every relative link in a Markdown file points to a file or directory that exists.
 *   <li>Every requirement and decision id ({@code REQ-*}, {@code FR-*}, {@code NFR-*}, {@code D-*})
 *       has exactly one row in {@code docs/traceability.md}, and every row says what verifies it.
 *   <li>Every id the matrix cites (requirements, tests, ADRs) is defined where it belongs.
 *   <li>Every requirement id and ADR number cited in any Markdown file is defined.
 *   <li>Every English document has a Portuguese ({@code .pt-BR.md}) and a Spanish ({@code .es.md})
 *       translation next to it, and every translation has its English original (ADR 0028).
 * </ul>
 *
 * Needs only the project's Java.
 */
public class CheckDocs {

  static final Pattern LINK = Pattern.compile("\\]\\(([^)\\s]+)\\)");
  static final Pattern REQUIREMENT = Pattern.compile("\\b(REQ-[A-Z]+-[A-Z]?\\d+|N?FR-\\d+)\\b");
  static final Pattern TEST = Pattern.compile("\\b((?:UT|IT)-[A-Z]-\\d+|CT-\\d+|E2E-\\d+|NF-\\d+)\\b");
  static final Pattern ADR = Pattern.compile("\\bADR (\\d{4})\\b");
  static final Pattern ROW_ID = Pattern.compile("^\\| ([A-Z0-9-]+) \\|");

  static final List<String> problems = new ArrayList<>();

  public static void main(String[] args) throws IOException {
    List<Path> markdown = markdownFiles();
    checkLinks(markdown);
    checkTranslations(markdown);

    Set<String> requirements = rowIds(Path.of("Requirements.md"), "REQ-[A-Z]+-[A-Z]?\\d+|D-\\d+");
    requirements.addAll(rowIds(Path.of("docs/PRD.md"), "N?FR-\\d+"));
    Set<String> tests = rowIds(Path.of("docs/test-plan.md"), "(?:UT|IT)-[A-Z]-\\d+|CT-\\d+|E2E-\\d+|NF-\\d+");
    Set<String> adrs = new TreeSet<>();
    try (Stream<Path> files = Files.list(Path.of("docs/adr"))) {
      files.map(f -> f.getFileName().toString()).filter(n -> n.matches("\\d{4}-.*\\.md"))
          .forEach(n -> adrs.add(n.substring(0, 4)));
    }

    checkMatrix(requirements, tests, adrs);
    checkCitations(markdown, requirements, adrs);

    if (problems.isEmpty()) {
      System.out.printf("docs ok: %d Markdown files, %d requirements and decisions, %d tests, %d ADRs%n",
          markdown.size(), requirements.size(), tests.size(), adrs.size());
      return;
    }
    problems.forEach(p -> System.err.println("docs: " + p));
    System.err.printf("%d problem(s)%n", problems.size());
    System.exit(1);
  }

  static List<Path> markdownFiles() throws IOException {
    try (Stream<Path> files = Files.walk(Path.of("."))) {
      return files
          .filter(f -> f.toString().endsWith(".md"))
          .filter(f -> !f.toString().matches(".*/(node_modules|target|\\.git)/.*"))
          .sorted()
          .toList();
    }
  }

  static void checkLinks(List<Path> markdown) throws IOException {
    for (Path file : markdown) {
      Matcher link = LINK.matcher(Files.readString(file));
      while (link.find()) {
        String target = link.group(1);
        if (target.matches("^[a-z]+:.*") || target.startsWith("#")) continue;
        String path = URLDecoder.decode(target.split("#", 2)[0], StandardCharsets.UTF_8);
        if (!Files.exists(file.getParent().resolve(path).normalize())) {
          problems.add(file + ": broken link " + target);
        }
      }
    }
  }

  static final List<String> TRANSLATIONS = List.of("pt-BR", "es");
  static final Pattern TRANSLATION = Pattern.compile("(.*)\\.(pt-BR|es)\\.md");

  /** Documents that are instructions for agents and tools, kept in English only (ADR 0028). */
  static boolean untranslated(Path file) {
    String path = file.normalize().toString().replace('\\', '/');
    return path.equals("AGENTS.md") || path.equals("CLAUDE.md") || path.startsWith(".github/");
  }

  /**
   * Checks that each English document has both translations and that each translation has its
   * English original.
   *
   * @param markdown every Markdown file of the repository
   */
  static void checkTranslations(List<Path> markdown) {
    for (Path file : markdown) {
      if (untranslated(file)) continue;
      String name = file.getFileName().toString();
      Matcher translation = TRANSLATION.matcher(name);
      if (translation.matches()) {
        if (!Files.exists(file.resolveSibling(translation.group(1) + ".md"))) {
          problems.add(file + ": translation without an English original");
        }
        continue;
      }
      String base = name.substring(0, name.length() - ".md".length());
      for (String language : TRANSLATIONS) {
        if (!Files.exists(file.resolveSibling(base + "." + language + ".md"))) {
          problems.add(file + ": no " + language + " translation");
        }
      }
    }
  }

  /** Ids in the first column of the tables of a document. */
  static Set<String> rowIds(Path file, String idPattern) throws IOException {
    Set<String> ids = new LinkedHashSet<>();
    Pattern row = Pattern.compile("^\\| (" + idPattern + ") \\|");
    for (String line : Files.readAllLines(file)) {
      Matcher m = row.matcher(line);
      if (m.find() && !ids.add(m.group(1))) problems.add(file + ": " + m.group(1) + " is defined twice");
    }
    if (ids.isEmpty()) problems.add(file + ": no ids found");
    return ids;
  }

  static void checkMatrix(Set<String> requirements, Set<String> tests, Set<String> adrs) throws IOException {
    Path matrix = Path.of("docs/traceability.md");
    Set<String> rows = new TreeSet<>();
    for (String line : Files.readAllLines(matrix)) {
      Matcher id = ROW_ID.matcher(line);
      if (!id.find() || id.group(1).equals("Id")) continue;
      String rowId = id.group(1);
      if (!requirements.contains(rowId)) {
        problems.add(matrix + ": row " + rowId + " is not a defined requirement or decision");
        continue;
      }
      if (!rows.add(rowId)) problems.add(matrix + ": " + rowId + " has two rows");
      String[] cells = line.split("\\|");
      if (cells.length < 6) {
        problems.add(matrix + ": " + rowId + " does not have five columns");
        continue;
      }
      String verifiedBy = cells[4].trim();
      if (verifiedBy.isEmpty() || verifiedBy.equals("—")) problems.add(matrix + ": " + rowId + " says nothing about what verifies it");
      cited(line, TEST, tests, matrix + ": " + rowId + " cites test ", 1);
      cited(line, ADR, adrs, matrix + ": " + rowId + " cites missing ADR ", 1);
      cited(line.substring(id.end()), REQUIREMENT, requirements, matrix + ": " + rowId + " cites ", 1);
    }
    for (String requirement : requirements) {
      if (!rows.contains(requirement)) problems.add(matrix + ": no row for " + requirement);
    }
  }

  static void checkCitations(List<Path> markdown, Set<String> requirements, Set<String> adrs) throws IOException {
    for (Path file : markdown) {
      String text = Files.readString(file);
      cited(text, REQUIREMENT, requirements, file + ": cites undefined ", 1);
      cited(text, ADR, adrs, file + ": cites missing ADR ", 1);
    }
  }

  static void cited(String text, Pattern pattern, Set<String> defined, String message, int group) {
    Matcher m = pattern.matcher(text);
    Set<String> reported = new TreeSet<>();
    while (m.find()) {
      String id = m.group(group);
      if (!defined.contains(id) && reported.add(id)) problems.add(message + id);
    }
  }
}
