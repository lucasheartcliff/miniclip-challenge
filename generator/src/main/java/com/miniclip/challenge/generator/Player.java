package com.miniclip.challenge.generator;

/**
 * A simulated user who already sent {@code init}.
 *
 * @param id the user id
 * @param country ISO 3166-1 alpha-2 country code
 * @param platform the platform of the user's device
 * @param device the user's device model
 */
record Player(String id, String country, String platform, String device) {}
