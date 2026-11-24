package com.miniclip.challenge.common.event;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * State of one player right after a match.
 *
 * @param coinBalanceAfterMatch coins the player has after the match
 * @param levelAfterMatch level of the player after the match
 * @param device the player's device
 * @param platform the player's platform
 */
public record PostMatchInfo(
    @JsonProperty("coin-balance-after-match") long coinBalanceAfterMatch,
    @JsonProperty("level-after-match") long levelAfterMatch,
    @JsonProperty("device") String device,
    @JsonProperty("platform") String platform) {}
