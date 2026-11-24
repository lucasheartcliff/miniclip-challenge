package com.miniclip.challenge.generator;

import com.miniclip.challenge.common.event.GameEvent;
import com.miniclip.challenge.common.event.InAppPurchaseEvent;
import com.miniclip.challenge.common.event.InitEvent;
import com.miniclip.challenge.common.event.MatchEvent;
import com.miniclip.challenge.common.event.PostMatchInfo;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Random;
import java.util.random.RandomGenerator;

/**
 * Simulates the 8ballpool game server. It knows nothing about Kafka: each call to {@link #next()}
 * returns one event and how long to wait before sending it.
 *
 * <p>Rules (challenge statement):
 *
 * <ul>
 *   <li>The first event of every user is an {@code init}, and {@code init} is never delayed, so it
 *       is always sent before any other event of that user.
 *   <li>Purchases and matches only involve users that already sent {@code init}.
 *   <li>A match involves two different users and is created once, as a finished match.
 * </ul>
 *
 * <p>Not thread-safe. The event time comes from the injected {@link Clock}, and the sequence is
 * fully determined by the seed and the clock.
 */
public final class GameSimulator {

  private enum Kind {
    INIT,
    PURCHASE,
    MATCH
  }

  private final GeneratorConfig config;
  private final Clock clock;
  private final RandomGenerator random;
  private final LatePolicy latePolicy;
  private final UserPool pool = new UserPool();
  private long nextUserNumber = 1;

  /**
   * Creates a simulator.
   *
   * @param config the simulation settings
   * @param clock source of the event time
   */
  public GameSimulator(GeneratorConfig config, Clock clock) {
    this.config = config;
    this.clock = clock;
    this.random = new Random(config.seed());
    this.latePolicy = new LatePolicy(config.late(), random);
  }

  /**
   * Produces the next event.
   *
   * @return the event and its delivery delay
   */
  public ScheduledEvent next() {
    return switch (pickKind()) {
      case INIT -> new ScheduledEvent(init(), Duration.ZERO);
      case PURCHASE -> new ScheduledEvent(purchase(), latePolicy.nextDelay());
      case MATCH -> new ScheduledEvent(match(), latePolicy.nextDelay());
    };
  }

  private Kind pickKind() {
    double roll = random.nextDouble();
    Kind kind;
    if (roll < config.initShare()) {
      kind = Kind.INIT;
    } else if (roll < config.initShare() + config.purchaseShare()) {
      kind = Kind.PURCHASE;
    } else {
      kind = Kind.MATCH;
    }
    // Nobody can buy or play until enough users exist.
    if (kind == Kind.PURCHASE && pool.size() < 1) {
      return Kind.INIT;
    }
    if (kind == Kind.MATCH && pool.size() < 2) {
      return Kind.INIT;
    }
    return kind;
  }

  private GameEvent init() {
    boolean reinit =
        pool.size() >= config.maxUsers()
            || (pool.size() > 0 && random.nextDouble() < config.reinitShare());
    Player player = reinit ? pool.random(random) : newPlayer();
    if (!reinit) {
      pool.add(player);
    }
    return new InitEvent(clock.millis(), player.id(), player.country(), player.platform());
  }

  private Player newPlayer() {
    String id = "user-" + nextUserNumber++;
    return new Player(
        id, pick(config.countries()), pick(config.platforms()), pick(Catalog.DEVICES));
  }

  private GameEvent purchase() {
    Player buyer = pool.random(random);
    Catalog.Product product = pick(Catalog.PRODUCTS);
    return new InAppPurchaseEvent(clock.millis(), product.price(), buyer.id(), product.id());
  }

  private GameEvent match() {
    Player a = pool.random(random);
    Player b = pool.randomOtherThan(a, random);
    PostMatchInfo infoB =
        random.nextDouble() < config.missingSecondPlayerInfoShare() ? null : postMatchInfo(b);
    return new MatchEvent(
        clock.millis(),
        a.id(),
        b.id(),
        postMatchInfo(a),
        infoB,
        random.nextBoolean() ? a.id() : b.id(),
        1 + random.nextInt(5),
        30 + random.nextInt(1771));
  }

  private PostMatchInfo postMatchInfo(Player player) {
    return new PostMatchInfo(
        random.nextInt(100_000), 1 + random.nextInt(100), player.device(), player.platform());
  }

  private <T> T pick(List<T> options) {
    return options.get(random.nextInt(options.size()));
  }
}
