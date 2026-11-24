package com.miniclip.challenge.streaming;

import java.io.Serializable;
import java.math.BigDecimal;

/**
 * An event seen from one user: an {@code init} (carries the country), a purchase (carries the
 * amount) or one player of a match (carries the match key).
 *
 * <p>A Java bean because Spark builds its encoder from the getters and setters.
 */
public class UserEvent implements Serializable {

  private String userId;
  private String eventType;
  private long time;
  private String countryName;
  private BigDecimal amount;
  private String matchKey;

  /** Creates an empty bean, as Spark requires. */
  public UserEvent() {}

  /** The userId. */
  public String getUserId() {
    return userId;
  }

  /** Sets the userId. */
  public void setUserId(String userId) {
    this.userId = userId;
  }

  /** The eventType. */
  public String getEventType() {
    return eventType;
  }

  /** Sets the eventType. */
  public void setEventType(String eventType) {
    this.eventType = eventType;
  }

  /** The time. */
  public long getTime() {
    return time;
  }

  /** Sets the time. */
  public void setTime(long time) {
    this.time = time;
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
