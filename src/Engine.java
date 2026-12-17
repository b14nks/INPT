package dev.quietkeys.input;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class Engine {
  static final String[] ROWS = {"qwertyuiop", "asdfghjkl", "zxcvbnm"};
  static final float[] X = new float[26], Y = new float[26];

  static {
    for (int i = 0; i < 3; i++)
      for (int j = 0; j < ROWS[i].length(); j++) {
        int k = ROWS[i].charAt(j) - 'a';
        X[k] = j + new float[] {.5f, 1, 2}[i];
        Y[k] = i;
      }
  }

  static final int SAMPLES = 24,
      MAX_WORD = 22,
      MAX_PREFIX = 5,
      MAX_CHOICES = 3,
      MIN_DICTIONARY = 60000;
  static final float FREQUENCY_WEIGHT = .014f,
      ENDPOINT_WEIGHT = .48f,
      TURN_WEIGHT = .25f,
      MAX_ENDPOINT_DISTANCE_SQ = 1.65f,
      MAX_SCORE = 4;
  static final int LETTERS = 26, BUCKETS = LETTERS * LETTERS;
  final Map<String, Integer> ranks = new HashMap<>();
  final List<List<Entry>> buckets = new ArrayList<>();
  final Map<String, List<String>> prefixes = new HashMap<>();
  final Map<String, String> common = new HashMap<>();

  static class Entry {
    final String word;
    final float[] shape;
    final float cost;
    final boolean repeated;

    Entry(String w, int rank) {
      word = w;
      boolean duplicate = false;
      for (int i = 1; i < w.length(); i++) if (w.charAt(i) == w.charAt(i - 1)) duplicate = true;
      repeated = duplicate;
      shape = sample(path(w));
      cost = (float) Math.log(1 + rank) * FREQUENCY_WEIGHT;
    }
  }

  Engine(InputStream input) throws IOException {
    for (int i = 0; i < BUCKETS; i++) buckets.add(new ArrayList<>());
    for (String pair :
        "teh:the adn:and thw:the hte:the helo:hello wprld:world yuo:you taht:that wierd:weird dont:don't didnt:didn't cant:can't im:I'm isnt:isn't wont:won't youre:you're recieve:receive thier:their tomorow:tomorrow becuase:because"
            .split(" ")) {
      String[] p = pair.split(":");
      common.put(p[0], p[1]);
    }
    try (BufferedReader in = new BufferedReader(new InputStreamReader(input, "UTF-8"))) {
      String line;
      while ((line = in.readLine()) != null) {
        int split = line.indexOf(' ');
        if (split < 1 || split > MAX_WORD) continue;
        String w = line.substring(0, split);
        if (!letters(w) || ranks.containsKey(w)) continue;
        int rank = ranks.size() + 1;
        ranks.put(w, rank);
        if (w.length() < 2) continue;
        for (int i = 1; i <= Math.min(MAX_PREFIX, w.length() - 1); i++) {
          List<String> group = prefixes.computeIfAbsent(w.substring(0, i), k -> new ArrayList<>());
          if (group.size() < 12) group.add(w);
        }
        buckets
            .get(26 * (w.charAt(0) - 'a') + w.charAt(w.length() - 1) - 'a')
            .add(new Entry(w, rank));
      }
    }
    if (ranks.size() < MIN_DICTIONARY) throw new IOException("Incomplete dictionary");
  }

  static boolean letters(String s) {
    for (int i = 0; i < s.length(); i++) if (s.charAt(i) < 'a' || s.charAt(i) > 'z') return false;
    return true;
  }

  static float[] path(String w) {
    float[] p = new float[w.length() * 2];
    for (int i = 0; i < w.length(); i++) {
      int k = w.charAt(i) - 'a';
      p[2 * i] = X[k];
      p[2 * i + 1] = Y[k];
    }
    return p;
  }

  // Compare gestures at equal distances along the path, independent of finger speed.
  static float[] sample(float[] path) {
    return sample(path, path.length);
  }

  static float[] sample(float[] path, int length) {
    int count = length / 2;
    float[] distance = new float[count], out = new float[2 * SAMPLES];
    for (int i = 1; i < count; i++)
      distance[i] =
          distance[i - 1]
              + (float)
                  Math.hypot(path[2 * i] - path[2 * i - 2], path[2 * i + 1] - path[2 * i - 1]);
    int j = 1;
    for (int i = 0; i < SAMPLES; i++) {
      float target = distance[count - 1] * i / (SAMPLES - 1);
      while (j < count - 1 && distance[j] < target) j++;
      float ratio = (target - distance[j - 1]) / Math.max(.00001f, distance[j] - distance[j - 1]);
      for (int axis = 0; axis < 2; axis++) {
        int a = 2 * j + axis;
        out[2 * i + axis] = path[a - 2] + ratio * (path[a] - path[a - 2]);
      }
    }
    Arrays.fill(distance, 0f);
    return out;
  }

  static float sq(float x) {
    return x * x;
  }

  static float dist(float x, float y, int k) {
    return sq(x - X[k]) + sq(y - Y[k]);
  }

  List<String> swipe(float[] points) {
    return swipe(points, points.length);
  }

  List<String> swipe(float[] points, int length) {
    if (length < 4 || length > points.length || length % 2 != 0) return Collections.emptyList();
    float[] trace = sample(points, length);
    try {
      return rank(trace, hasLoop(points, length));
    } finally {
      Arrays.fill(trace, 0f);
    }
  }

  // A short excursion and return inside one key is a hint for a doubled letter.
  static boolean hasLoop(float[] p, int length) {
    for (int i = 0; i + 5 < length; i += 2) {
      boolean moved = false;
      for (int j = i + 2; j < Math.min(length, i + 48); j += 2) {
        float d = sq(p[i] - p[j]) + sq(p[i + 1] - p[j + 1]);
        if (d > .42f) break;
        if (d > .08f) moved = true;
        if (moved && d < .018f) return true;
      }
    }
    return false;
  }

  private List<String> rank(float[] trace, boolean loop) {
    float[] best = {MAX_SCORE, MAX_SCORE, MAX_SCORE};
    String[] result = new String[MAX_CHOICES];
    for (int i = 0; i < BUCKETS; i++) {
      float start = dist(trace[0], trace[1], i / 26),
          end = dist(trace[2 * SAMPLES - 2], trace[2 * SAMPLES - 1], i % 26);
      if (start > MAX_ENDPOINT_DISTANCE_SQ || end > MAX_ENDPOINT_DISTANCE_SQ) continue;
      for (Entry e : buckets.get(i)) {
        float score = e.cost + (loop && !e.repeated ? .09f : 0) + ENDPOINT_WEIGHT * (start + end);
        // Preserve short turns that distinguish similar paths.
        float peak = 0;
        for (int j = 0; j < trace.length && score < best[MAX_CHOICES - 1]; j += 2) {
          float d = sq(trace[j] - e.shape[j]) + sq(trace[j + 1] - e.shape[j + 1]);
          peak = Math.max(peak, d);
          score += d / SAMPLES;
        }
        score += TURN_WEIGHT * peak;
        for (int j = 0; j < MAX_CHOICES; j++)
          if (score < best[j]) {
            for (int k = MAX_CHOICES - 1; k > j; k--) {
              best[k] = best[k - 1];
              result[k] = result[k - 1];
            }
            best[j] = score;
            result[j] = e.word;
            break;
          }
      }
    }
    ArrayList<String> hits = new ArrayList<>();
    for (String w : result) if (w != null) hits.add(w);
    return hits;
  }

  String correct(String w) {
    if (common.containsKey(w)) return common.get(w);
    if (w.length() < 4 || w.length() > 18 || !letters(w) || ranks.containsKey(w)) return w;
    // Only change unknown words with a single likely typing error.
    String best = w;
    double limit = 9.8;
    for (int i = 0; i <= w.length(); i++) {
      String left = w.substring(0, i), right = w.substring(i);
      for (int j = -2; j < 52; j++) {
        String candidate;
        double penalty = 0;
        if (j == -2) {
          if (right.length() < 2) continue;
          candidate = left + right.charAt(1) + right.charAt(0) + right.substring(2);
        } else if (j == -1) {
          if (right.isEmpty()) continue;
          candidate = left + right.substring(1);
          penalty = 1.4;
        } else if (j < 26) {
          candidate = left + (char) ('a' + j) + right;
          penalty = 1.2;
        } else {
          if (right.isEmpty() || dist(X[j - 26], Y[j - 26], right.charAt(0) - 'a') > 2.26) continue;
          candidate = left + (char) ('a' + j - LETTERS) + right.substring(1);
          penalty = 1;
        }
        Integer rank = ranks.get(candidate);
        if (rank != null && Math.log(rank) + penalty < limit) {
          limit = Math.log(rank) + penalty;
          best = candidate;
        }
      }
    }
    return best;
  }

  List<String> choices(String w) {
    List<String> out = new ArrayList<>();
    if (w.isEmpty()) return Arrays.asList("I", "the", "and");
    out.add(w);
    String correction = correct(w);
    if (!correction.equals(w)) out.add(correction);
    List<String> group = prefixes.get(w.substring(0, Math.min(MAX_PREFIX, w.length())));
    if (group != null)
      for (String choice : group) {
        if (out.size() == MAX_CHOICES) break;
        if (choice.startsWith(w) && !out.contains(choice)) out.add(choice);
      }
    return out;
  }
}
