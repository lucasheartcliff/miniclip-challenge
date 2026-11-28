import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

/**
 * Generates the test report: every test method found in the sources, with its result from the Maven
 * XML reports (surefire and failsafe).
 *
 * <pre>
 * java scripts/TestReport.java &lt;output.html&gt; [&lt;reports-root&gt;[@&lt;commit&gt;] ...]
 * </pre>
 *
 * <p>Each reports root holds module directories with {@code target/surefire-reports} or {@code
 * target/failsafe-reports} (the repository after a local {@code mvn verify}, or the CI artifacts
 * downloaded with {@code gh run download}). The commit is the one the tests ran on; a result is
 * "stale" when the code it exercises changed between that commit and HEAD. Without a commit the
 * reports are taken as current (a local run on the working tree). With no root at all, the
 * repository itself is used. When several roots report the same test class, the last one wins.
 *
 * <p>Test names come from the sources ({@code @Test} and {@code @ParameterizedTest}), so the list
 * cannot drift from the code. Run it from the repository root. Needs only the project's Java.
 */
public class TestReport {

  /** Modules in report order, with a one-line description. */
  static final Map<String, String> APPS = new LinkedHashMap<>();

  /** Modules whose source changes make a module's results stale. */
  static final Map<String, List<String>> DEPENDS = new LinkedHashMap<>();

  static {
    APPS.put("common", "Event model, schema validation, JSON, clean-event contract, shared helpers");
    APPS.put("generator", "Simulates the game server and publishes events to Kafka");
    APPS.put("normalizer", "Kafka Streams data quality: clean and unknown topics");
    APPS.put("batch-aggregator", "Spark batch: daily distinct users by country and platform");
    APPS.put("streaming-aggregator", "Spark Structured Streaming: per-minute datasets and country state");
    APPS.put("e2e", "End-to-end suite on the real docker-compose.yml");
    for (String app : APPS.keySet()) {
      DEPENDS.put(app, app.equals("common") ? List.of("common") : List.of(app, "common"));
    }
    DEPENDS.put("e2e", new ArrayList<>(APPS.keySet()));
  }

  /**
   * XML parser that never resolves a DOCTYPE or an external entity: the reports can come from
   * downloaded CI artifacts, and Maven reports never need either.
   */
  static final DocumentBuilderFactory PARSER = hardenedParser();

  static DocumentBuilderFactory hardenedParser() {
    try {
      DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
      factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
      factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
      factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
      factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
      factory.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
      factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_DTD, "");
      factory.setAttribute(XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
      factory.setXIncludeAware(false);
      factory.setExpandEntityReferences(false);
      return factory;
    } catch (Exception e) {
      throw new IllegalStateException("Cannot configure a safe XML parser", e);
    }
  }

  static final Pattern TEST_METHOD =
      Pattern.compile(
          "@(?:Test|ParameterizedTest)[^\\n]*(?:\\n\\s*@[^\\n]+)*\\n\\s*(?:public\\s+)?(?:static\\s+)?void\\s+(\\w+)\\s*\\(");

  /** Result of one test class from one report. */
  record ClassResult(String root, String commit, Map<String, List<String>> statuses) {}

  /** A reports root and the commit its tests ran on (null when unknown, i.e. current). */
  record Root(Path path, String commit) {}

  public static void main(String[] args) throws Exception {
    if (args.length < 1) {
      System.err.println("usage: java scripts/TestReport.java <output.html> [<reports-root>[@<commit>] ...]");
      System.exit(2);
    }
    Path out = Path.of(args[0]);
    List<Root> roots = new ArrayList<>();
    for (int i = 1; i < args.length; i++) {
      String[] parts = args[i].split("@", 2);
      roots.add(new Root(Path.of(parts[0]), parts.length > 1 ? git("rev-parse", parts[1]) : null));
    }
    if (roots.isEmpty()) {
      roots.add(new Root(Path.of("."), null));
    }

    Map<String, ClassResult> results = new LinkedHashMap<>();
    for (Root root : roots) {
      for (String app : APPS.keySet()) {
        for (String kind : List.of("surefire-reports", "failsafe-reports")) {
          Path dir = root.path().resolve(app).resolve("target").resolve(kind);
          if (!Files.isDirectory(dir)) continue;
          try (Stream<Path> files = Files.list(dir)) {
            for (Path xml : files.filter(f -> f.getFileName().toString().matches("TEST-.*\\.xml")).toList()) {
              readReport(xml, app, root, results);
            }
          }
        }
      }
    }

    Map<String, Boolean> staleByCommit = new TreeMap<>();
    StringBuilder body = new StringBuilder();
    Map<String, int[]> totals = new LinkedHashMap<>();
    int[] total = new int[4];
    StringBuilder summary = new StringBuilder();
    for (Map.Entry<String, String> app : APPS.entrySet()) {
      Map<String, Map<String, List<String>>> categories = testsOf(app.getKey());
      int count = categories.values().stream().flatMap(c -> c.values().stream()).mapToInt(List::size).sum();
      if (count == 0) continue;
      body.append("<details class=\"app\" open><summary><span class=\"app-name\">").append(esc(app.getKey()))
          .append("</span><span class=\"badge\">").append(count).append(" tests</span></summary><p class=\"blurb\">")
          .append(esc(app.getValue())).append("</p>");
      for (Map.Entry<String, Map<String, List<String>>> category : categories.entrySet()) {
        if (category.getValue().isEmpty()) continue;
        int[] counts = new int[4];
        int inCategory = category.getValue().values().stream().mapToInt(List::size).sum();
        body.append("<section class=\"cat\"><h3>").append(esc(label(category.getKey())))
            .append(" <span class=\"badge\">").append(inCategory).append("</span></h3>");
        for (Map.Entry<String, List<String>> testClass : category.getValue().entrySet()) {
          body.append("<div class=\"group\"><h4>").append(esc(testClass.getKey()))
              .append(" <span class=\"badge\">").append(testClass.getValue().size()).append("</span></h4><ul>");
          ClassResult result = results.get(app.getKey() + "/" + testClass.getKey());
          for (String method : testClass.getValue()) {
            String[] verdict = verdict(app.getKey(), result, method, staleByCommit);
            counts[index(verdict[0])]++;
            String search = (app.getKey() + " " + testClass.getKey() + " " + method + " " + readable(method) + " " + verdict[1]).toLowerCase();
            body.append("<li class=\"t\" data-s=\"").append(esc(search)).append("\"><span class=\"r\">")
                .append(esc(readable(method))).append("</span><span class=\"chip chip-").append(verdict[0])
                .append("\" title=\"").append(esc(verdict[2])).append("\">").append(esc(verdict[1]))
                .append("</span><code>").append(esc(method)).append("</code></li>");
          }
          body.append("</ul></div>");
        }
        body.append("</section>");
        totals.put(app.getKey() + "|" + category.getKey(), counts);
        for (int i = 0; i < 4; i++) total[i] += counts[i];
        summary.append("<tr><td>").append(esc(app.getKey())).append("</td><td>").append(esc(category.getKey()))
            .append("</td><td>").append(inCategory).append("</td>").append(cell("pass", counts[0]))
            .append(cell("stale", counts[1])).append(cell("fail", counts[2])).append(cell("none", counts[3])).append("</tr>");
      }
      body.append("</details>");
    }

    StringBuilder sources = new StringBuilder();
    for (Root root : roots) {
      sources.append("<li><code>").append(esc(root.path().toString())).append("</code>")
          .append(root.commit() == null ? " (taken as current)" : " (tests ran on <code>" + esc(root.commit().substring(0, 7)) + "</code>)")
          .append("</li>");
    }
    int methods = total[0] + total[1] + total[2] + total[3];
    String page = TEMPLATE
        .replace("{{methods}}", String.valueOf(methods))
        .replace("{{date}}", LocalDate.now().toString())
        .replace("{{commit}}", esc(git("rev-parse", "--short", "HEAD")))
        .replace("{{sources}}", sources)
        .replace("{{pass}}", String.valueOf(total[0]))
        .replace("{{stale}}", String.valueOf(total[1]))
        .replace("{{fail}}", String.valueOf(total[2]))
        .replace("{{none}}", String.valueOf(total[3]))
        .replace("{{summary}}", summary)
        .replace("{{body}}", body);
    Files.writeString(out, page);
    System.out.printf("wrote %s: %d tests | passed %d, stale %d, failed %d, no result %d%n",
        out, methods, total[0], total[1], total[2], total[3]);
  }

  static void readReport(Path xml, String app, Root root, Map<String, ClassResult> results) throws Exception {
    Element suite = PARSER.newDocumentBuilder().parse(xml.toFile()).getDocumentElement();
    String name = suite.getAttribute("name");
    String testClass = name.substring(name.lastIndexOf('.') + 1);
    Map<String, List<String>> statuses = new LinkedHashMap<>();
    NodeList cases = suite.getElementsByTagName("testcase");
    for (int i = 0; i < cases.getLength(); i++) {
      Element testCase = (Element) cases.item(i);
      String method = testCase.getAttribute("name").split("[(\\[]")[0];
      String status = has(testCase, "failure") ? "fail" : has(testCase, "error") ? "error" : has(testCase, "skipped") ? "skip" : "pass";
      statuses.computeIfAbsent(method, k -> new ArrayList<>()).add(status);
    }
    results.put(app + "/" + testClass, new ClassResult(root.path().toString(), root.commit(), statuses));
  }

  static boolean has(Element element, String child) {
    return element.getElementsByTagName(child).getLength() > 0;
  }

  /** Test methods of a module, by category (unit, integration, e2e) and class. */
  static Map<String, Map<String, List<String>>> testsOf(String app) throws IOException {
    Map<String, Map<String, List<String>>> categories = new LinkedHashMap<>();
    for (String category : List.of("unit", "integration", "e2e")) categories.put(category, new TreeMap<>());
    Path base = Path.of(app, "src", "test", "java");
    if (!Files.isDirectory(base)) return categories;
    try (Stream<Path> files = Files.walk(base)) {
      for (Path file : files.filter(f -> f.toString().endsWith(".java")).sorted().toList()) {
        String testClass = file.getFileName().toString().replace(".java", "");
        String category = testClass.endsWith("IT") ? "integration" : testClass.endsWith("E2E") ? "e2e" : testClass.endsWith("Test") ? "unit" : null;
        if (category == null) continue;
        List<String> methods = new ArrayList<>();
        Matcher matcher = TEST_METHOD.matcher(Files.readString(file));
        while (matcher.find()) methods.add(matcher.group(1));
        if (!methods.isEmpty()) categories.get(category).put(testClass, methods);
      }
    }
    return categories;
  }

  /** Returns {css, label, tooltip} for one test method. */
  static String[] verdict(String app, ClassResult result, String method, Map<String, Boolean> staleCache) {
    if (result == null || !result.statuses().containsKey(method)) {
      return new String[] {"none", "no result", "No report with this test was found."};
    }
    List<String> statuses = result.statuses().get(method);
    String where = result.root() + (result.commit() == null ? "" : " at " + result.commit().substring(0, 7));
    if (statuses.contains("fail") || statuses.contains("error")) {
      return new String[] {"fail", statuses.contains("fail") ? "failed" : "error", "Report: " + where};
    }
    if (statuses.stream().allMatch("skip"::equals)) {
      return new String[] {"none", "skipped", "Report: " + where};
    }
    String runs = statuses.size() > 1 ? " (" + statuses.size() + " runs)" : "";
    if (result.commit() != null
        && staleCache.computeIfAbsent(result.commit() + "|" + app, k -> changedSince(result.commit(), app))) {
      return new String[] {"stale", "passed, stale" + runs, "Passed at " + where + "; the code it exercises changed since."};
    }
    return new String[] {"pass", "passed" + runs, "Report: " + where};
  }

  static boolean changedSince(String commit, String app) {
    List<String> command = new ArrayList<>(List.of("git", "diff", "--quiet", commit, "HEAD", "--"));
    for (String module : DEPENDS.get(app)) command.add(module + "/src");
    try {
      return new ProcessBuilder(command).inheritIO().start().waitFor() != 0;
    } catch (IOException | InterruptedException e) {
      throw new IllegalStateException("git diff failed", e);
    }
  }

  static String git(String... args) {
    List<String> command = new ArrayList<>(List.of("git"));
    command.addAll(List.of(args));
    try {
      Process process = new ProcessBuilder(command).start();
      String output = new String(process.getInputStream().readAllBytes()).trim();
      if (process.waitFor() != 0) throw new IllegalArgumentException("git " + String.join(" ", args) + " failed");
      return output;
    } catch (IOException | InterruptedException e) {
      throw new IllegalStateException(e);
    }
  }

  /** {@code e2e8_aLargerWatermark} becomes {@code E2E-8  A larger watermark}. */
  static String readable(String name) {
    String prefix = "";
    Matcher id = Pattern.compile("(e2e|nf)(\\d+)_(.*)").matcher(name);
    if (id.matches()) {
      prefix = id.group(1).toUpperCase() + "-" + id.group(2) + "  ";
      name = id.group(3);
    }
    String words = name.replaceAll("(?<=[a-z0-9])(?=[A-Z])", " ").toLowerCase();
    return prefix + (words.isEmpty() ? name : Character.toUpperCase(words.charAt(0)) + words.substring(1));
  }

  static String label(String category) {
    return switch (category) {
      case "unit" -> "Unit tests";
      case "integration" -> "Integration tests (real Kafka)";
      default -> "End-to-end tests (Docker Compose)";
    };
  }

  static int index(String css) {
    return switch (css) {
      case "pass" -> 0;
      case "stale" -> 1;
      case "fail" -> 2;
      default -> 3;
    };
  }

  static String cell(String css, int value) {
    return "<td class=\"chip-" + css + "\">" + (value == 0 ? "—" : value) + "</td>";
  }

  static String esc(CharSequence text) {
    return text.toString().replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
  }

  static final String TEMPLATE =
      """
      <!doctype html>
      <html lang="en">
      <head>
      <meta charset="utf-8">
      <meta name="viewport" content="width=device-width, initial-scale=1">
      <title>Test report</title>
      <style>
        :root { --bg:#fff; --panel:#f6f8fa; --line:#d0d7de; --text:#1f2328; --dim:#656d76; --accent:#0969da; --ok:#1a7f37; --warn:#9a6700; --bad:#cf222e; --code:#eaeef2; }
        @media (prefers-color-scheme: dark) { :root { --bg:#0d1117; --panel:#161b22; --line:#30363d; --text:#e6edf3; --dim:#8b949e; --accent:#58a6ff; --ok:#3fb950; --warn:#d29922; --bad:#f85149; --code:#21262d; } }
        * { box-sizing:border-box; }
        body { margin:0; background:var(--bg); color:var(--text); font:15px/1.5 system-ui,-apple-system,"Segoe UI",sans-serif; }
        main { max-width:1150px; margin:0 auto; padding:24px 16px 80px; }
        h1 { font-size:28px; margin:0 0 4px; }
        .meta { color:var(--dim); margin:0 0 14px; }
        table { border-collapse:collapse; width:100%; margin:8px 0; font-size:14px; background:var(--panel); border:1px solid var(--line); }
        th,td { text-align:left; padding:7px 12px; border-bottom:1px solid var(--line); vertical-align:top; } th { color:var(--dim); font-weight:600; }
        code { background:var(--code); padding:1px 6px; border-radius:4px; font-size:12.5px; word-break:break-word; }
        .big { display:flex; flex-wrap:wrap; gap:10px; margin:12px 0; }
        .stat { flex:1 1 150px; border:1px solid var(--line); background:var(--panel); border-radius:8px; padding:10px 14px; }
        .stat b { font-size:26px; display:block; } .stat span { color:var(--dim); font-size:13px; }
        .chip-pass { color:var(--ok); } .chip-stale { color:var(--warn); } .chip-fail { color:var(--bad); } .chip-none { color:var(--dim); }
        .chip { font-size:12px; font-weight:600; border:1px solid currentColor; border-radius:10px; padding:0 8px; white-space:nowrap; }
        .note { border-left:3px solid var(--warn); padding:6px 12px; background:var(--panel); margin:12px 0; }
        #q { width:100%; padding:10px 12px; font-size:15px; border:1px solid var(--line); border-radius:6px; background:var(--panel); color:var(--text); margin:6px 0 4px; }
        #hits { color:var(--dim); font-size:13px; min-height:20px; }
        details.app { border:1px solid var(--line); border-radius:8px; margin:14px 0; background:var(--panel); }
        details.app>summary { cursor:pointer; padding:12px 14px; display:flex; flex-wrap:wrap; gap:10px; align-items:baseline; list-style:none; }
        details.app>summary::-webkit-details-marker { display:none; } details.app>summary::before { content:"▸"; color:var(--dim); } details.app[open]>summary::before { content:"▾"; }
        .app-name { font-size:18px; font-weight:700; } .blurb { margin:0 14px 8px; color:var(--dim); }
        .badge { background:var(--accent); color:#fff; border-radius:10px; padding:0 8px; font-size:12px; font-weight:600; }
        section.cat { margin:0 14px 14px; } section.cat h3 { font-size:15px; margin:10px 0 8px; display:flex; gap:8px; align-items:center; }
        .group { background:var(--bg); border:1px solid var(--line); border-radius:6px; padding:8px 12px; margin:8px 0; }
        .group h4 { margin:0 0 4px; font-size:14px; display:flex; flex-wrap:wrap; gap:8px; align-items:center; font-family:ui-monospace,monospace; }
        ul { list-style:none; margin:0; padding:0; } li.t { display:flex; flex-wrap:wrap; align-items:center; gap:4px 12px; padding:5px 0; border-top:1px solid var(--line); }
        li.t:first-child { border-top:0; } .r { flex:1 1 40%; } li.t code { color:var(--dim); }
        li.hide,.group.hide,section.cat.hide { display:none; }
      </style>
      </head>
      <body>
      <main>
        <h1>Test report</h1>
        <p class="meta">{{methods}} test methods, with the result of each from the Maven reports. Generated {{date}} from the sources at commit <code>{{commit}}</code> by <code>scripts/TestReport.java</code>. Parameterized tests run more than once, so executions outnumber methods.</p>
        <div class="big">
          <div class="stat"><b class="chip-pass">{{pass}}</b><span>passed, current</span></div>
          <div class="stat"><b class="chip-stale">{{stale}}</b><span>passed, but the code changed since</span></div>
          <div class="stat"><b class="chip-fail">{{fail}}</b><span>failed or errored</span></div>
          <div class="stat"><b class="chip-none">{{none}}</b><span>no result</span></div>
        </div>
        <div class="note"><b>How to read it.</b> Each result comes from the newest report given for its test class. <b>Passed, stale</b> means the code that test exercises changed between the commit the tests ran on and the commit of this report. Reports used:<ul>{{sources}}</ul>How to regenerate: <code>docs/test-plan.md</code>, section "Test report".</div>
        <table>
          <thead><tr><th>App</th><th>Category</th><th>Methods</th><th>Passed</th><th>Stale</th><th>Failed</th><th>No result</th></tr></thead>
          <tbody>{{summary}}</tbody>
        </table>
        <input id="q" type="search" placeholder="Filter by app, class, test name or result (for example: failed, stale, watermark, kafka)" aria-label="Filter tests">
        <div id="hits"></div>
        {{body}}
      </main>
      <script>
        const q = document.getElementById('q'), hits = document.getElementById('hits');
        q.addEventListener('input', () => {
          const term = q.value.trim().toLowerCase(); let shown = 0;
          document.querySelectorAll('li.t').forEach(li => { const m = !term || li.dataset.s.includes(term); li.classList.toggle('hide', !m); if (m) shown++; });
          document.querySelectorAll('.group').forEach(g => g.classList.toggle('hide', !g.querySelector('li.t:not(.hide)')));
          document.querySelectorAll('section.cat').forEach(s => s.classList.toggle('hide', !s.querySelector('.group:not(.hide)')));
          document.querySelectorAll('details.app').forEach(d => { const any = d.querySelector('li.t:not(.hide)'); d.style.display = any ? '' : 'none'; if (term && any) d.open = true; });
          hits.textContent = term ? shown + ' test(s) match' : '';
        });
      </script>
      </body>
      </html>
      """;
}
