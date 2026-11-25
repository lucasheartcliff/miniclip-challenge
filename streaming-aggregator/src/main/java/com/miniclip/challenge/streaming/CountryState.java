package com.miniclip.challenge.streaming;

import java.io.Serializable;

/**
 * What is remembered about a user: the country of the last {@code init} and when it expires.
 *
 * <p>A Java bean because Spark builds its encoder from the getters and setters.
 */
public class CountryState implements Serializable {

  private String countryName;
  private long expiresAtMillis;

  /** Creates an empty bean, as Spark requires. */
  public CountryState() {}

  /** The countryName. */
  public String getCountryName() {
    return countryName;
  }

  /** Sets the countryName. */
  public void setCountryName(String countryName) {
    this.countryName = countryName;
  }

  /** The expiresAtMillis. */
  public long getExpiresAtMillis() {
    return expiresAtMillis;
  }

  /** Sets the expiresAtMillis. */
  public void setExpiresAtMillis(long expiresAtMillis) {
    this.expiresAtMillis = expiresAtMillis;
  }
}
