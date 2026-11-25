package com.miniclip.challenge.e2e;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;
import org.testcontainers.containers.ComposeContainer;

/**
 * The real {@code docker-compose.yml}, started with Testcontainers {@link ComposeContainer} in
 * local-compose mode (the Docker CLI of the host builds and runs the services).
 *
 * <p>Testcontainers starts and stops the stack. Everything else a scenario needs (kill a service,
 * run the batch job, copy the Parquet files, save the logs) is a plain {@code docker compose}
 * command against the same project name.
 */
final class Stack implements AutoCloseable {

  /**
   * Prefix of the compose project name. Testcontainers appends a random suffix to the identifier it
   * is given, so the real name is only known after the stack is up; see {@link #project()}.
   */
  private static final String PROJECT_PREFIX = "miniclip-e2e";

  private static final ObjectMapper JSON = new ObjectMapper();

  private final String name;
  private final Path root;
  private final Path composeFile;
  private final Map<String, String> env = new HashMap<>();
  private final ComposeContainer compose;
  private String project;

  /**
   * Prepares a stack; nothing runs until {@link #start()}.
   *
   * @param name used for the log file name
   * @param overrides environment variables for the compose file, on top of the small-scale defaults
   *     (3 partitions, 20 events/s, a 2-second streaming trigger)
   * @param services the services to start; the others stay down
   */
  Stack(String name, Map<String, String> overrides, String... services) {
    this.name = name;
    this.root = Path.of(System.getProperty("e2e.repo.root", "..")).toAbsolutePath().normalize();
    this.composeFile = root.resolve("docker-compose.yml");
    env.put("JAVA_VERSION", javaVersion());
    env.put("KAFKA_PARTITIONS", "3");
    env.put("KAFKA_EXTERNAL_PORT", "29092");
    env.put("GENERATOR_EVENTS_PER_SECOND", "20");
    env.put("STREAMING_TRIGGER_SECONDS", "2");
    // Light profile: the tests publish a few hundred events, so every service gets a small cap.
    // The laptop that runs this is easily overloaded; raise these only on a free machine.
    env.put("KAFKA_CPUS", "1");
    env.put("KAFKA_MEMORY", "768m");
    env.put("KAFKA_HEAP", "384m");
    env.put("GENERATOR_CPUS", "0.25");
    env.put("GENERATOR_MEMORY", "256m");
    env.put("GENERATOR_HEAP", "128m");
    env.put("NORMALIZER_CPUS", "0.5");
    env.put("NORMALIZER_MEMORY", "512m");
    env.put("NORMALIZER_HEAP", "320m");
    env.put("STREAMING_CPUS", "1");
    env.put("STREAMING_MEMORY", "1280m");
    env.put("SPARK_MASTER", "local[1]");
    env.put("SPARK_HEAP", "640m");
    env.put("STREAMING_SHUFFLE_PARTITIONS", "4");
    env.put("BATCH_CPUS", "1");
    env.put("BATCH_MEMORY", "1280m");
    env.putAll(overrides);
    this.compose =
        new ComposeContainer(PROJECT_PREFIX, new File(composeFile.toString()))
            .withLocalCompose(true)
            .withBuild(true)
            .withEnv(env)
            .withServices(services)
            .withRemoveVolumes(true)
            .withStartupTimeout(Duration.ofMinutes(10));
  }

  /** The Java major version from {@code .tool-versions}, unless {@code JAVA_VERSION} is set. */
  private String javaVersion() {
    String fromEnv = System.getenv("JAVA_VERSION");
    if (fromEnv != null && !fromEnv.isBlank()) {
      return fromEnv;
    }
    return run(root, Map.of(), List.of(root.resolve("scripts/java-version.sh").toString())).trim();
  }

  /** Starts the services and waits until the broker reports healthy. */
  void start() {
    compose.start();
    project = null;
    Wait.until("kafka to be healthy", Duration.ofMinutes(3), () -> health("kafka"));
  }

  /** Bootstrap servers for a client on the host (the EXTERNAL listener of the compose file). */
  String bootstrapServers() {
    return "localhost:" + env.get("KAFKA_EXTERNAL_PORT");
  }

  /**
   * The compose project name Testcontainers chose: the prefix plus a random suffix. It is read from
   * the label that Compose puts on every container, because a wrong name makes every {@code docker
   * compose ps} come back empty.
   */
  private String project() {
    if (project == null) {
      String labels =
          run(
              root,
              Map.of(),
              List.of(
                  "docker",
                  "ps",
                  "--filter",
                  "label=com.docker.compose.project",
                  "--format",
                  "{{.Label \"com.docker.compose.project\"}}"));
      project =
          labels
              .lines()
              .map(String::trim)
              .filter(name -> name.startsWith(PROJECT_PREFIX))
              .findFirst()
              .orElseThrow(
                  () ->
                      new IllegalStateException(
                          "no running compose project starts with " + PROJECT_PREFIX));
    }
    return project;
  }

  /** Runs {@code docker compose <args>} for this project and returns its output. */
  String compose(String... args) {
    List<String> command = new ArrayList<>(List.of("docker", "compose", "-p", project()));
    command.add("-f");
    command.add(composeFile.toString());
    command.addAll(List.of(args));
    return run(root, env, command);
  }

  /** True when the service is in the running state. */
  boolean isRunning(String service) {
    return compose("ps", "--status", "running", "--services").lines().anyMatch(service::equals);
  }

  /** Number of times Docker restarted the service's container (a crash loop shows here). */
  int restartCount(String service) {
    String id = compose("ps", "-q", service).trim();
    return Integer.parseInt(
        run(root, Map.of(), List.of("docker", "inspect", "-f", "{{.RestartCount}}", id)).trim());
  }

  /** Kills the services with SIGKILL, like a crash. */
  void kill(String... services) {
    compose(prepend("kill", services));
  }

  /** Starts services that were stopped or killed. */
  void startAgain(String... services) {
    compose(prepend("start", services));
  }

  /** Stops a service gracefully. */
  void stop(String service) {
    compose("stop", service);
  }

  /** Starts a service of the compose file that was not part of the initial set. */
  void up(String service) {
    compose("up", "-d", "--build", service);
  }

  /**
   * Runs the batch job for one UTC day and waits for it to finish.
   *
   * @param day {@code yyyy-MM-dd}
   */
  void runBatch(String day) {
    compose("--profile", "batch", "build", "batch-aggregator");
    compose("--profile", "batch", "run", "--rm", "-e", "BATCH_DAY=" + day, "batch-aggregator");
  }

  /**
   * Copies the Parquet output out of the volume (through the streaming-aggregator container, which
   * mounts it) into a new folder.
   *
   * @return the folder that contains {@code minute_global}, {@code minute_by_country} and {@code
   *     daily}, as far as they exist yet
   */
  Path copyOutput() {
    try {
      Path target = Files.createTempDirectory("e2e-output");
      compose("cp", "streaming-aggregator:/data/output", target.toString());
      try (Stream<Path> found = Files.walk(target, 3)) {
        return found
            .filter(Files::isDirectory)
            .filter(p -> p.getFileName().toString().equals("output"))
            .findFirst()
            .orElse(target);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** The health of a service from {@code docker compose ps}, present only when it is healthy. */
  private Optional<String> health(String service) {
    String output = compose("ps", "--format", "json", service).trim();
    if (output.isEmpty()) {
      return Optional.empty();
    }
    try {
      for (String line : output.split("\n")) {
        JsonNode node = JSON.readTree(line);
        for (JsonNode item : node.isArray() ? node : List.of(node)) {
          if ("healthy".equals(item.path("Health").asText())) {
            return Optional.of("healthy");
          }
        }
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
    return Optional.empty();
  }

  /**
   * Rows that a streaming query has read so far, summed from the {@code progress} lines the job
   * logs at the end of every micro-batch that read something. Because the line is written when the
   * batch is complete, the watermark of that batch has already been updated when this count grows:
   * it is the signal that "the batch with these events is done", which a fixed pause only guesses.
   *
   * @param query {@code minute_global} or {@code minute_by_country}
   */
  long streamingInputRows(String query) {
    long rows = 0;
    for (String line : compose("logs", "--no-color", "streaming-aggregator").split("\n")) {
      int start = line.indexOf('{');
      if (start < 0 || !line.contains("\"progress\"")) {
        continue;
      }
      try {
        JsonNode json = JSON.readTree(line.substring(start));
        if ("progress".equals(json.path("message").asText())
            && query.equals(json.path("name").asText())) {
          rows += json.path("inputRows").asLong();
        }
      } catch (IOException e) {
        // a line that is not JSON (Spark prints its own log lines too) is not a progress line
      }
    }
    return rows;
  }

  /** Saves the logs of every service to {@code target/e2e-logs/<name>.log}. */
  void saveLogs() {
    try {
      Path dir = Path.of(System.getProperty("e2e.logs.dir", "target/e2e-logs"));
      Files.createDirectories(dir);
      Files.writeString(dir.resolve(name + ".log"), compose("logs", "--no-color", "--timestamps"));
    } catch (IOException | RuntimeException e) {
      System.err.println("Could not save the logs of " + name + ": " + e.getMessage());
    }
  }

  /** Saves the logs, then stops the stack and removes its volumes. */
  @Override
  public void close() {
    saveLogs();
    compose.stop();
  }

  private static String[] prepend(String first, String[] rest) {
    String[] all = new String[rest.length + 1];
    all[0] = first;
    System.arraycopy(rest, 0, all, 1, rest.length);
    return all;
  }

  private static String run(Path workingDir, Map<String, String> env, List<String> command) {
    try {
      // The output goes to a file so that waitFor can enforce the timeout: reading the stream
      // first would block until the process ends, and a hung command would never time out.
      Path outputFile = Files.createTempFile("e2e-command", ".log");
      try {
        ProcessBuilder builder = new ProcessBuilder(command).directory(workingDir.toFile());
        builder.environment().putAll(env);
        builder.redirectErrorStream(true);
        builder.redirectOutput(outputFile.toFile());
        Process process = builder.start();
        if (!process.waitFor(15, TimeUnit.MINUTES)) {
          process.destroyForcibly();
          throw new IllegalStateException("Timed out: " + String.join(" ", command));
        }
        String output = Files.readString(outputFile, StandardCharsets.UTF_8);
        if (process.exitValue() != 0) {
          throw new IllegalStateException(
              "Command failed ("
                  + process.exitValue()
                  + "): "
                  + String.join(" ", command)
                  + "\n"
                  + output);
        }
        return output;
      } finally {
        Files.deleteIfExists(outputFile);
      }
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException("Interrupted", e);
    }
  }
}
