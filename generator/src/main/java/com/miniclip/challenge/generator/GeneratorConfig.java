package com.miniclip.challenge.generator;

import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Settings of the event simulation.
 *
 * @param seed seed of the random generator; the same seed gives the same sequence of events
 * @param initShare share of events that are {@code init}, from 0 to 1
 * @param purchaseShare share of events that are purchases; the rest are matches
 * @param reinitShare share of {@code init} events sent by a user that already opened the app
 * @param missingSecondPlayerInfoShare share of matches without the second player's post-match info
 * @param maxUsers size of the user pool; once reached, {@code init} events only come from known
 *     users
 * @param countries ISO 3166-1 alpha-2 country codes users are drawn from
 * @param platforms platforms users are drawn from
 * @param late late-event simulation
 */
public record GeneratorConfig(
    long seed,
    double initShare,
    double purchaseShare,
    double reinitShare,
    double missingSecondPlayerInfoShare,
    int maxUsers,
    List<String> countries,
    List<String> platforms,
    LateEventConfig late) {

  private static final Set<String> ISO_COUNTRIES = Set.of(Locale.getISOCountries());

  /** Validates the settings and keeps the lists immutable. */
  public GeneratorConfig {
    requireShare(initShare, "initShare");
    requireShare(purchaseShare, "purchaseShare");
    requireShare(reinitShare, "reinitShare");
    requireShare(missingSecondPlayerInfoShare, "missingSecondPlayerInfoShare");
    if (initShare + purchaseShare > 1) {
      throw new IllegalArgumentException("initShare + purchaseShare must not exceed 1");
    }
    if (maxUsers < 2) {
      throw new IllegalArgumentException("maxUsers must be at least 2, was " + maxUsers);
    }
    if (countries.isEmpty() || platforms.isEmpty()) {
      throw new IllegalArgumentException("countries and platforms must not be empty");
    }
    for (String country : countries) {
      if (!ISO_COUNTRIES.contains(country)) {
        throw new IllegalArgumentException("Not an ISO 3166-1 alpha-2 country code: " + country);
      }
    }
    countries = List.copyOf(countries);
    platforms = List.copyOf(platforms);
  }

  /** 10 % init, 15 % purchases, 75 % matches, up to 100,000 users in 20 countries. */
  public static GeneratorConfig defaults() {
    return new GeneratorConfig(
        42L,
        0.10,
        0.15,
        0.20,
        0.10,
        100_000,
        List.of(
            "BR", "US", "IN", "ID", "MX", "GB", "DE", "FR", "ES", "IT", "TR", "RU", "PH", "VN",
            "EG", "SA", "AR", "CO", "PL", "CA"),
        List.of("android", "ios"),
        LateEventConfig.defaults());
  }

  /** Same settings with another seed. */
  public GeneratorConfig withSeed(long newSeed) {
    return new GeneratorConfig(
        newSeed,
        initShare,
        purchaseShare,
        reinitShare,
        missingSecondPlayerInfoShare,
        maxUsers,
        countries,
        platforms,
        late);
  }

  /** Same settings with another pool size. */
  public GeneratorConfig withMaxUsers(int newMaxUsers) {
    return new GeneratorConfig(
        seed,
        initShare,
        purchaseShare,
        reinitShare,
        missingSecondPlayerInfoShare,
        newMaxUsers,
        countries,
        platforms,
        late);
  }

  /** Same settings with another late-event simulation. */
  public GeneratorConfig withLate(LateEventConfig newLate) {
    return new GeneratorConfig(
        seed,
        initShare,
        purchaseShare,
        reinitShare,
        missingSecondPlayerInfoShare,
        maxUsers,
        countries,
        platforms,
        newLate);
  }

  private static void requireShare(double share, String name) {
    if (Double.isNaN(share) || share < 0 || share > 1) {
      throw new IllegalArgumentException(name + " must be between 0 and 1, was " + share);
    }
  }
}
