package com.miniclip.challenge.generator;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/** The users that already sent {@code init}. Only these may appear in other events. */
final class UserPool {

  private final List<Player> players = new ArrayList<>();

  void add(Player player) {
    players.add(player);
  }

  int size() {
    return players.size();
  }

  Player random(RandomGenerator random) {
    return players.get(random.nextInt(players.size()));
  }

  /** Picks a player different from {@code other}. The pool must hold at least two players. */
  Player randomOtherThan(Player other, RandomGenerator random) {
    Player candidate;
    do {
      candidate = random(random);
    } while (candidate.id().equals(other.id()));
    return candidate;
  }
}
