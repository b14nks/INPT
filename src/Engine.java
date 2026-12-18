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

  static final int SAMPLES = 36,
      MAX_WORD = 22,
      MAX_PREFIX = 5,
      MAX_CHOICES = 3,
      MIN_DICTIONARY = 60000;
  private static final int SHORTLIST = 36;
  private static final float FREQUENCY_WEIGHT = .0075f,
      ENDPOINT_WEIGHT = .16f,
      MAX_ENDPOINT_DISTANCE_SQ = 2.30f,
      MAX_SCORE = 4;
  static final int LETTERS = 26, BUCKETS = LETTERS * LETTERS;
  final Map<String, Integer> ranks = new HashMap<>();
  final List<List<Entry>> buckets = new ArrayList<>();
  final Map<String, List<String>> prefixes = new HashMap<>();
  private final Autocorrect autocorrect = new Autocorrect(ranks);

  private Map<String, String> personal = Collections.emptyMap();
  private final Map<String, Entry> learnedEntries = new HashMap<>();
  // Cache only dictionary templates, never gestures or personal words.
  private final Map<String, float[]> curves =
      new java.util.LinkedHashMap<String, float[]>(128, .75f, true) {
        protected boolean removeEldestEntry(Map.Entry<String, float[]> e) {
          return size() > 256;
        }
      };

  private List<Entry> bucketFor(String w) {
    return buckets.get(LETTERS * (w.charAt(0) - 'a') + w.charAt(w.length() - 1) - 'a');
  }

  void usePersonalWords(Map<String, String> words) {
    if (personal == words) return;
    learnedEntries
        .values()
        .removeIf(
            entry -> {
              if (words.containsKey(entry.word)) return false;
              bucketFor(entry.word).remove(entry);
              return true;
            });
    personal = words;
    autocorrect.personal = words;
    for (String w : words.keySet()) {
      if (ranks.containsKey(w) || learnedEntries.containsKey(w)) continue;
      Entry entry = new Entry(w, 120);
      learnedEntries.put(w, entry);
      bucketFor(w).add(entry);
    }
  }

  String display(String word) {
    return personal.getOrDefault(word, word);
  }

  static class Entry {
    final String word;
    final float[] shape;
    final float cost;
    final boolean repeated;
    final float pathLength;

    Entry(String w, int rank) {
      word = w;
      boolean duplicate = false;
      for (int i = 1; i < w.length(); i++) if (w.charAt(i) == w.charAt(i - 1)) duplicate = true;
      repeated = duplicate;
      float[] targets = path(w);
      pathLength = length(targets, targets.length);
      shape = sample(targets);
      cost = (float) Math.log(120 + rank) * FREQUENCY_WEIGHT;
    }
  }

  Engine(InputStream input) throws IOException {
    for (int i = 0; i < BUCKETS; i++) buckets.add(new ArrayList<>());
    try (BufferedReader in = new BufferedReader(new InputStreamReader(input, "UTF-8"))) {
      String line;
      while ((line = in.readLine()) != null) {
        int split = line.indexOf(' ');
        if (split < 1 || split > MAX_WORD) continue;
        String w = line.substring(0, split);
        if (!letters(w) || ranks.containsKey(w)) continue;
        int rank = ranks.size() + 1;
        ranks.put(w, rank);
        autocorrect.index(w, rank);
        if (w.length() < 2) continue;
        for (int i = 1; i <= Math.min(MAX_PREFIX, w.length() - 1); i++) {
          List<String> group = prefixes.computeIfAbsent(w.substring(0, i), k -> new ArrayList<>());
          if (group.size() < 12) group.add(w);
        }
        bucketFor(w).add(new Entry(w, rank));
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
    return swipe(points, length, Collections.emptyList());
  }

  List<String> swipe(float[] points, int length, List<String> expected) {
    if (length < 4 || length > points.length || length % 2 != 0) return Collections.emptyList();
    float[] trace = sample(points, length);
    try {
      return rank(trace, hasLoop(points, length), length(points, length), expected);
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

  private static float length(float[] p, int size) {
    float total = 0;
    for (int i = 2; i < size; i += 2)
      total += Math.sqrt(sq(p[i] - p[i - 2]) + sq(p[i + 1] - p[i - 1]));
    return total;
  }

  // A finger often cuts across a corner before it reaches the key center.
  // Simulate entering and leaving each turn, skipping repeated letters.
  private static float[] rounded(String word) {
    float[] path = new float[word.length() * 6];
    int size = 0;
    for (int i = 0; i < word.length(); i++) {
      int prev = word.charAt(Math.max(0, i - 1)) - 'a', key = word.charAt(i) - 'a';
      while (i + 1 < word.length() && word.charAt(i + 1) == word.charAt(i)) i++;
      int next = word.charAt(Math.min(word.length() - 1, i + 1)) - 'a';
      for (int step = -1; step <= 1; step++) {
        float back = step == -1 ? .24f : step == 0 ? .055f : 0,
            forward = step == 1 ? .24f : step == 0 ? .055f : 0;
        path[size++] = X[key] + back * (X[prev] - X[key]) + forward * (X[next] - X[key]);
        path[size++] = Y[key] + back * (Y[prev] - Y[key]) + forward * (Y[next] - Y[key]);
      }
    }
    return sample(path, size);
  }

  // Align nearby samples even when a finger rounds a corner or takes a shortcut.
  // The narrow band keeps unrelated turns from matching and bounds work per candidate.
  private static float aligned(float[] trace, float[] model, float[] costs) {
    final int width = SAMPLES + 1;
    Arrays.fill(costs, Float.POSITIVE_INFINITY);
    costs[0] = 0;
    for (int i = 1; i <= SAMPLES; i++) {
      int row = (i % 2) * width, prev = width - row;
      int first = Math.max(1, i - 4), last = Math.min(SAMPLES, i + 4);
      costs[row + first - 1] = Float.POSITIVE_INFINITY;
      for (int j = first; j <= last; j++) {
        float d = sq(trace[2 * i - 2] - model[2 * j - 2]) + sq(trace[2 * i - 1] - model[2 * j - 1]);
        // Compare local travel vectors across each aligned point. Normalize by their
        // energy so a long straight segment doesn't drown out a small turn.
        if (i > 1 && j > 1 && i < SAMPLES && j < SAMPLES) {
          float x = trace[2 * i] - trace[2 * i - 4], y = trace[2 * i + 1] - trace[2 * i - 3];
          float u = model[2 * j] - model[2 * j - 4], v = model[2 * j + 1] - model[2 * j - 3];
          d += .32f * (sq(x - u) + sq(y - v)) / (.065f + x * x + y * y + u * u + v * v);
        }
        float diagonal = costs[prev + j - 1];
        float shift = Math.min(costs[prev + j], costs[row + j - 1]) + .026f;
        costs[row + j] = d + Math.min(diagonal, shift);
      }
      if (last < SAMPLES) costs[row + last + 1] = Float.POSITIVE_INFINITY;
    }
    return costs[(SAMPLES % 2) * width + SAMPLES] / SAMPLES;
  }

  private List<String> rank(float[] trace, boolean loop, float travel, List<String> expected) {
    Entry[] shortlist = new Entry[SHORTLIST];
    float[] rough = new float[SHORTLIST];
    Arrays.fill(rough, MAX_SCORE);
    int last = trace.length - 2;
    for (int i = 0; i < BUCKETS; i++) {
      float start = dist(trace[0], trace[1], i / LETTERS);
      float end = dist(trace[last], trace[last + 1], i % LETTERS);
      if (start > MAX_ENDPOINT_DISTANCE_SQ || end > MAX_ENDPOINT_DISTANCE_SQ) continue;
      float penalty = ENDPOINT_WEIGHT * (start + end);
      for (Entry e : buckets.get(i)) {
        float score = e.cost + penalty;
        float cutoff = rough[SHORTLIST - 1];
        for (int j = 0; j < trace.length && score < cutoff; j += 2)
          score += (sq(trace[j] - e.shape[j]) + sq(trace[j + 1] - e.shape[j + 1])) / SAMPLES;
        if (score >= cutoff) continue;
        int slot = SHORTLIST - 1;
        while (slot > 0 && score < rough[slot - 1]) {
          rough[slot] = rough[slot - 1];
          shortlist[slot] = shortlist[slot - 1];
          slot--;
        }
        rough[slot] = score;
        shortlist[slot] = e;
      }
    }
    float[] best = {MAX_SCORE, MAX_SCORE, MAX_SCORE};
    String[] result = new String[MAX_CHOICES];
    float[] costs = new float[2 * (SAMPLES + 1)];
    for (Entry e : shortlist) {
      if (e == null) break;
      float endpoints =
          dist(trace[0], trace[1], e.word.charAt(0) - 'a')
              + dist(trace[last], trace[last + 1], e.word.charAt(e.word.length() - 1) - 'a');
      float lengthError = (e.pathLength - travel) / Math.max(4, travel);
      float fit = aligned(trace, e.shape, costs);
      if (lengthError > .04f && e.word.length() > 2)
        fit =
            Math.min(
                fit,
                aligned(
                        trace,
                        learnedEntries.containsKey(e.word)
                            ? rounded(e.word)
                            : curves.computeIfAbsent(e.word, Engine::rounded),
                        costs)
                    + .012f);
      // Keep short distinguishing turns on precise traces. Cap this term so
      // a single missed corner won't dominate a rounded gesture.
      float peak = 0;
      for (int j = 0; j < trace.length; j += 2) {
        peak = Math.max(peak, sq(trace[j] - e.shape[j]) + sq(trace[j + 1] - e.shape[j + 1]));
      }
      // Incidental reversals on long paths are weaker evidence for doubled letters.
      float loopPenalty = loop && !e.repeated ? (travel < 6 ? .065f : .020f) : 0;
      float score =
          .10f * Math.min(.18f, peak)
              + e.cost
              + loopPenalty
              + .032f * endpoints
              + (lengthError < 0 ? .65f : .18f) * sq(lengthError)
              + fit
              - Phrases.bonus(expected, e.word);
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
    Arrays.fill(costs, 0f);
    List<String> hits = new ArrayList<>();
    for (String w : result) if (w != null) hits.add(w);
    return hits;
  }

  Autocorrect.Result correction(String w) {
    return autocorrect.evaluate(w);
  }

  String correct(String w) {
    return autocorrect.evaluate(w).automatic;
  }

  List<String> choices(String w) {
    List<String> out = new ArrayList<>();
    if (w.isEmpty()) return Arrays.asList("I", "the", "and");
    out.add(w);
    for (String candidate : autocorrect.evaluate(w).options) {
      if (candidate != null && !candidate.equals(w)) out.add(candidate);
    }
    if (w.length() >= 2) {
      for (Map.Entry<String, String> entry : personal.entrySet()) {
        if (!entry.getKey().startsWith(w)
            || entry.getKey().equals(w)
            || out.contains(entry.getValue())) continue;
        out.add(1, entry.getValue());
        if (out.size() > MAX_CHOICES) out.remove(MAX_CHOICES);
        break;
      }
    }
    List<String> group = prefixes.get(w.substring(0, Math.min(MAX_PREFIX, w.length())));
    if (group != null)
      for (String choice : group) {
        if (out.size() == MAX_CHOICES) break;
        if (choice.startsWith(w) && !out.contains(display(choice))) out.add(display(choice));
      }
    return out;
  }
}
