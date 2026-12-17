package dev.quietkeys.input;

import java.util.Locale;

final class Capitalization {
  private static final long DOUBLE_TAP_MS = 380;
  boolean shifted, locked;
  private long lastShift;

  void reset(boolean auto) {
    shifted = auto;
    locked = false;
    lastShift = 0;
  }

  void tap(long now) {
    boolean doubleTap = lastShift != 0 && now - lastShift < DOUBLE_TAP_MS;
    locked = !locked && doubleTap;
    shifted = locked || !shifted;
    lastShift = doubleTap ? 0 : now;
  }

  void consume() {
    shifted = locked;
    lastShift = 0;
  }

  String letter(String key) {
    return shifted ? key.toUpperCase(Locale.US) : key;
  }

  String word(String word) {
    return casing(locked ? "AA" : shifted ? "A" : "", word);
  }

  static String casing(String pattern, String suggestion) {
    if (pattern.isEmpty() || suggestion.isEmpty()) return suggestion;
    if (pattern.length() > 1 && pattern.equals(pattern.toUpperCase(Locale.US)))
      return suggestion.toUpperCase(Locale.US);
    if (Character.isUpperCase(pattern.charAt(0)))
      return Character.toUpperCase(suggestion.charAt(0)) + suggestion.substring(1);
    return suggestion;
  }
}
