package dev.quietkeys.input;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// All indexes are derived from the bundled dictionary. No history or user identifiers.
final class Autocorrect {
  private static final int TWO_EDIT_LIMIT = 20000;
  private static final int MIN_TWO_EDIT_LENGTH = 7;
  private static final double MIN_LEAD = .30;
  private final Map<String, Integer> ranks;
  private final Map<String, String> common = new HashMap<>();
  private final List<List<String>> sameEnds = new ArrayList<>();

  Autocorrect(Map<String, Integer> ranks) {
    this.ranks = ranks;
    for (int i = 0; i < Engine.BUCKETS; i++) sameEnds.add(new ArrayList<>());
    for (String entry :
        ("teh:the adn:and thw:the hte:the helo:hello wprld:world yuo:you taht:that wierd:weird"
             + " recieve:receive thier:their tomorow:tomorrow becuase:because alot:a_lot im:I'm"
             + " ive:I've didnt:didn't dont:don't cant:can't wont:won't youre:you're wasnt:wasn't"
             + " shouldnt:shouldn't wouldnt:wouldn't couldnt:couldn't doesnt:doesn't"
             + " couldntve:couldn't've shouldve:should've couldve:could've wouldve:would've"
             + " isnt:isn't arent:aren't werent:weren't havent:haven't hasnt:hasn't hadnt:hadn't"
             + " theyre:they're theyve:they've theyll:they'll thats:that's whats:what's"
             + " theres:there's youve:you've youll:you'll youd:you'd weve:we've theyd:they'd"
             + " wheres:where's wouldntve:wouldn't've shouldntve:shouldn't've mustnt:mustn't"
             + " mustve:must've autocorect:autocorrect autocorret:autocorrect")
            .split(" ")) {
      int colon = entry.indexOf(':');
      common.put(entry.substring(0, colon), entry.substring(colon + 1).replace('_', ' '));
    }
  }

  private static int bucket(String s) {
    return (s.charAt(0) - 'a') * Engine.LETTERS + s.charAt(s.length() - 1) - 'a';
  }

  void index(String word, int rank) {
    if (rank <= TWO_EDIT_LIMIT && word.length() >= MIN_TWO_EDIT_LENGTH - 2)
      sameEnds.get(bucket(word)).add(word);
  }

  static final class Result {
    final String[] options = new String[2];
    String automatic;
    private double first = Double.POSITIVE_INFINITY, second = Double.POSITIVE_INFINITY;
    private boolean safe;

    Result(String input) {
      automatic = input;
    }

    void offer(String word, double score, boolean confident) {
      if (word.equals(options[0])) {
        if (score < first) {
          first = score;
          safe = confident;
        }
        return;
      }
      if (score < first) {
        options[1] = options[0];
        second = first;
        options[0] = word;
        first = score;
        safe = confident;
      } else if (score < second) {
        options[1] = word;
        second = score;
      }
    }

    void decide() {
      if (safe && second - first >= MIN_LEAD) automatic = options[0];
    }
  }

  Result evaluate(String w) {
    Result result = new Result(w);
    int n = w.length();
    if (n < 2 || n > Engine.MAX_WORD || !Engine.letters(w)) return result;
    String fixed = common.get(w);
    if (fixed != null) {
      result.automatic = fixed;
      result.options[0] = fixed;
      return result;
    }
    if (n < 4 || ranks.containsKey(w) || w.equals("inpt") || w.equals("krnl") || w.equals("odmt"))
      return result;
    // One edit: prefer swaps, accidental doubles, and adjacent QWERTY keys.
    for (int i = 0; i <= n; i++) {
      String left = w.substring(0, i), right = w.substring(i);
      if (i + 1 < n && w.charAt(i) != w.charAt(i + 1))
        offer(result, left + w.charAt(i + 1) + w.charAt(i) + right.substring(2), 0, true);
      if (i < n) {
        boolean duplicate = i + 1 < n && w.charAt(i) == w.charAt(i + 1);
        if (i == 0 || w.charAt(i) != w.charAt(i - 1))
          offer(result, left + right.substring(1), duplicate ? .12 : .96, duplicate || n >= 5);
      }
      for (char c = 'a'; c <= 'z'; c++) {
        if (i > 0 && c == w.charAt(i - 1)) continue;
        boolean doubled = i < n && c == w.charAt(i);
        offer(result, left + c + right, doubled ? .25 : .45, true);
      }
      if (i == n) break;
      int key = w.charAt(i) - 'a';
      for (char c = 'a'; c <= 'z'; c++) {
        if (c == w.charAt(i)) continue;
        float d = Engine.dist(Engine.X[key], Engine.Y[key], c - 'a');
        boolean close = d <= 2.26;
        if (!close && (n < 6 || i == 0 || i == n - 1)) continue;
        offer(result, left + c + right.substring(1), close ? .42 + .15 * d : 1.48, close || n >= 7);
      }
    }
    // Bound cost on the IME thread. Two edits must preserve both endpoints.
    if (n >= MIN_TWO_EDIT_LENGTH && result.options[0] == null) {
      int[] costs = new int[3 * (Engine.MAX_WORD + 1)];
      for (String candidate : sameEnds.get(bucket(w))) {
        if (Math.abs(n - candidate.length()) > 2) continue;
        if (distance(w, candidate, costs) <= 2)
          offer(result, candidate, 2.15, n >= 8 && candidate.length() >= 8);
      }
    }
    result.decide();
    return result;
  }

  private void offer(Result r, String word, double penalty, boolean safe) {
    Integer rank = ranks.get(word);
    if (rank == null) return;
    // Compress the frequency prior so a very common but distant word cannot dominate.
    double score = penalty + .30 * Math.log(rank + 25);
    int limit = word.length() <= 4 ? 5000 : word.length() <= 6 ? 12000 : 40000;
    r.offer(word, score, safe && rank <= limit);
  }

  // Optimal string alignment distance with adjacent swaps. Reuse three rows per query.
  private static int distance(String a, String b, int[] costs) {
    int stride = Engine.MAX_WORD + 1;
    for (int j = 0; j <= b.length(); j++) costs[j] = j;
    for (int i = 1; i <= a.length(); i++) {
      int row = i % 3 * stride, prev = (i + 2) % 3 * stride, prev2 = (i + 1) % 3 * stride;
      costs[row] = i;
      int minimum = i;
      for (int j = 1; j <= b.length(); j++) {
        int best = Math.min(costs[prev + j] + 1, costs[row + j - 1] + 1);
        best = Math.min(best, costs[prev + j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
        if (i > 1
            && j > 1
            && a.charAt(i - 1) == b.charAt(j - 2)
            && a.charAt(i - 2) == b.charAt(j - 1)) best = Math.min(best, costs[prev2 + j - 2] + 1);
        costs[row + j] = best;
        minimum = Math.min(minimum, best);
      }
      if (minimum > 2) return 3;
    }
    return costs[a.length() % 3 * stride + b.length()];
  }
}
