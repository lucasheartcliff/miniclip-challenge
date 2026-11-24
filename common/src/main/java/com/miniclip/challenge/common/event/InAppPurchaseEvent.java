package com.miniclip.challenge.common.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/**
 * Sent when a player does a purchase.
 *
 * @param time event time in epoch milliseconds
 * @param purchaseValue the amount paid; a decimal so revenue never goes through floating point
 * @param userId the user, as a string (the schema also accepts an integer)
 * @param productId the purchased product
 */
public record InAppPurchaseEvent(
    @JsonProperty("time") long time,
    @JsonProperty("purchase_value") BigDecimal purchaseValue,
    @JsonProperty("user-id") String userId,
    @JsonProperty("product-id") String productId)
    implements GameEvent {

  @Override
  @JsonIgnore
  public EventType type() {
    return EventType.IN_APP_PURCHASE;
  }
}
