package com.neumarket.util;

import java.util.Locale;

/**
 * Builds the pattern for a case-insensitive search. Use it as {@code LOWER(column) LIKE :search ESCAPE '!'}:
 * lower-casing both sides is needed because text comparisons in the production database are case-sensitive.
 */
public final class LikePattern {

  private LikePattern() {
  }

  /** Matches text that contains the search term, or returns null if there is nothing to search for. */
  public static String containing(String search) {
    if (search == null || search.isBlank()) {
      return null;
    }
    // % and _ are wildcards in LIKE, so "100%" has to be escaped to mean itself
    String escaped = search.trim().toLowerCase(Locale.ROOT)
        .replace("!", "!!")
        .replace("%", "!%")
        .replace("_", "!_");
    return "%" + escaped + "%";
  }
}
