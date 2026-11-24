package com.miniclip.challenge.common.event;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Sent once, at the end of a match between two players.
 *
 * @param time event time in epoch milliseconds
 * @param userA first player
 * @param userB second player
 * @param userAPostMatchInfo state of the first player after the match
 * @param userBPostMatchInfo state of the second player after the match; absent in some events
 * @param winner the winning user
 * @param gameTier tier of the game, from 1 to 5
 * @param duration duration of the match
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MatchEvent(
    @JsonProperty("time") long time,
    @JsonProperty("user-a") String userA,
    @JsonProperty("user-b") String userB,
    @JsonProperty("user-a-postmatch-info") PostMatchInfo userAPostMatchInfo,
    @JsonProperty("user-b-postmatch-info") PostMatchInfo userBPostMatchInfo,
    @JsonProperty("winner") String winner,
    @JsonProperty("game-tier") int gameTier,
    @JsonProperty("duration") long duration)
    implements GameEvent {

  @Override
  @JsonIgnore
  public EventType type() {
    return EventType.MATCH;
  }
}
