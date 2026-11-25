package com.miniclip.challenge.streaming;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * A purchase or a match player with the country of the user, or no country when it is not known.
 *
 * <p>A Java bean because Spark builds its encoder from the getters and setters.
 */
public class EnrichedEvent implements Serializable {

  private java.sql.Timestamp eventTime;
  private String kind;
  private String countryName;
  private BigDecimal amount;
  private String matchKey;

  /** Creates an empty bean, as Spark requires. */
  public EnrichedEvent() {}

  /** The eventTime. */
  public java.sql.Timestamp getEventTime() {
    return eventTime;
  }

  /** Sets the eventTime. */
  public void setEventTime(java.sql.Timestamp eventTime) {
    this.eventTime = eventTime;
  }

  /** The kind. */
  public String getKind() {
    return kind;
  }

  /** Sets the kind. */
  public void setKind(String kind) {
    this.kind = kind;
  }

  /** The countryName. */
  public String getCountryName() {
    return countryName;
  }

  /** Sets the countryName. */
  public void setCountryName(String countryName) {
    this.countryName = countryName;
  }

  /** The amount. */
  public BigDecimal getAmount() {
    return amount;
  }

  /** Sets the amount. */
  public void setAmount(BigDecimal amount) {
    this.amount = amount;
  }

  /** The matchKey. */
  public String getMatchKey() {
    return matchKey;
  }

  /** Sets the matchKey. */
  public void setMatchKey(String matchKey) {
    this.matchKey = matchKey;
  }
}
