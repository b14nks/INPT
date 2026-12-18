package dev.quietkeys.input;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

// All indexes are derived from the bundled dictionary. No history or user identifiers.
final class Autocorrect {
  private static final int TWO_EDIT_LIMIT = 40000;
  private static final int MIN_TWO_EDIT_LENGTH = 7;
  private static final double DOUBLE_TAP_COST = .09;
  private static final double SHORT_LEAD = .30, LONG_LEAD = .25;
  private final Map<String, Integer> ranks;
  Map<String, String> personal = java.util.Collections.emptyMap();
  private final Map<String, String> common = new HashMap<>();
  private final List<List<String>> groups = new ArrayList<>();

  Autocorrect(Map<String, Integer> ranks) {
    this.ranks = ranks;
    for (int i = 0; i < 4 * Engine.BUCKETS; i++) groups.add(new ArrayList<>());
    common.put("i", "I");
    for (String entry :
        ("teh:the tge:the tje:the adn:and thw:the hte:the helo:hello wprld:world yuo:you taht:that"
             + " theif:thief wierd:weird recieve:receive thier:their tomorow:tomorrow"
             + " becuase:because alot:a_lot im:I'm ive:I've didnt:didn't dont:don't cant:can't"
             + " wont:won't youre:you're wasnt:wasn't shouldnt:shouldn't wouldnt:wouldn't"
             + " couldnt:couldn't doesnt:doesn't couldntve:couldn't've shouldve:should've"
             + " couldve:could've wouldve:would've isnt:isn't arent:aren't werent:weren't"
             + " havent:haven't hasnt:hasn't hadnt:hadn't theyre:they're theyve:they've"
             + " theyll:they'll thats:that's whats:what's theres:there's youve:you've youll:you'll"
             + " youd:you'd weve:we've theyd:they'd wheres:where's wouldntve:wouldn't've"
             + " shouldntve:shouldn't've mustnt:mustn't mustve:must've ofcourse:of_course"
             + " aswell:as_well eachother:each_other thankyou:thank_you autocorect:autocorrect"
             + " autocorret:autocorrect imnot:I'm_not dontknow:don't_know alotof:a_lot_of"
             + " atleast:at_least infact:in_fact assoon:as_soon rightnow:right_now illbe:I'll_be"
             + " imgoing:I'm_going")
            .split(" ")) {
      int colon = entry.indexOf(':');
      common.put(entry.substring(0, colon), entry.substring(colon + 1).replace('_', ' '));
    }
  }

  // Two edits can damage the beginning or end. Limit the search to words
  // sharing both ends, the leading pair, or the final pair, or the second and penultimate letters.
  private static int bucket(String s, int group) {
    int i = group == 3 ? 1 : group == 2 ? s.length() - 2 : 0;
    int j = group == 3 ? s.length() - 2 : group == 1 ? 1 : s.length() - 1;
    return group * Engine.BUCKETS + (s.charAt(i) - 'a') * Engine.LETTERS + s.charAt(j) - 'a';
  }

  void index(String word, int rank) {
    if (rank <= TWO_EDIT_LIMIT && word.length() >= MIN_TWO_EDIT_LENGTH - 2)
      for (int group = 0; group < 4; group++) groups.get(bucket(word, group)).add(word);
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
      if (safe
          && second - first >= (automatic.length() >= MIN_TWO_EDIT_LENGTH ? LONG_LEAD : SHORT_LEAD))
        automatic = options[0];
    }
  }

  Result evaluate(String w) {
    Result result = new Result(w);
    int n = w.length();
    if (n < 1 || n > Engine.MAX_WORD || !Engine.letters(w)) return result;
    if (personal.containsKey(w)) {
      result.automatic = personal.get(w);
      result.options[0] = result.automatic;
      return result;
    }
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
          offer(
              result,
              left + right.substring(1),
              duplicate ? DOUBLE_TAP_COST : .88,
              duplicate || n >= 5);
      }
      for (char c = 'a'; c <= 'z'; c++) {
        if (i > 0 && c == w.charAt(i - 1)) continue;
        boolean doubled = i < n && c == w.charAt(i);
        offer(result, left + c + right, doubled ? .28 : .42, true);
      }
      if (i == n) break;
      int key = w.charAt(i) - 'a';
      for (char c = 'a'; c <= 'z'; c++) {
        if (c == w.charAt(i)) continue;
        float d = Engine.dist(Engine.X[key], Engine.Y[key], c - 'a');
        boolean close = d <= 2.26;
        if (!close && (n < 6 || i == 0 || i == n - 1)) continue;
        offer(
            result,
            left + c + right.substring(1),
            d <= 1.3 ? .50 : close ? .96 : 1.48,
            close || n >= 7);
      }
    }
    if (n >= MIN_TWO_EDIT_LENGTH && result.options[0] == null) {
      int[] costs = new int[3 * (Engine.MAX_WORD + 1)];
      for (int group = 0; group < 4; group++)
        for (String candidate : groups.get(bucket(w, group))) {
          if (Math.abs(n - candidate.length()) > 2) continue;
          if (seenEarlier(w, candidate, group)) continue;
          int cost = distance(w, candidate, costs);
          if (cost <= 20) {
            // Leave expensive two-edit matches in the suggestion bar.
            boolean safe = cost <= 18 && candidate.length() >= 8 && candidate.length() >= n;
            offer(result, candidate, .10 * cost + (group == 0 ? 0 : .08), safe);
          }
        }
    }
    result.decide();
    return result;
  }

  // Flatten differences among common words, then gradually penalize very rare ones.
  private static double frequencyCost(int rank) {
    double relative = rank / 42000.0;
    return .145 * Math.log(rank + 400) + .24 * Math.log1p(relative * relative);
  }

  private void offer(Result r, String word, double penalty, boolean safe) {
    Integer rank = ranks.get(word);
    if (rank == null || personal.containsKey(word)) {
      String name = personal.get(word);
      if (name != null) r.offer(name, penalty + frequencyCost(120), safe && word.length() >= 4);
      return;
    }
    double score = penalty + frequencyCost(rank);
    int limit = word.length() <= 4 ? 5000 : word.length() <= 6 ? 16000 : 40000;
    // A swap or accidental repeat is strong evidence even for less common words.
    // Penalize those candidates slightly so they still need an unambiguous lead.
    if (word.length() >= 5 && penalty <= DOUBLE_TAP_COST && rank > limit) {
      limit = 40000;
      score += .15;
    }
    r.offer(word, score, safe && rank <= limit);
  }

  private static boolean seenEarlier(String w, String candidate, int group) {
    for (int g = 0; g < group; g++) if (bucket(w, g) == bucket(candidate, g)) return true;
    return false;
  }

  // A swap costs 7, a missing key 8, an extra key 9 and a substitution 10.
  // Even the three cheapest edits cost more than 20, keeping the two-edit bound.
  // Reuse three rows per query.
  private static int distance(String a, String b, int[] costs) {
    int stride = Engine.MAX_WORD + 1;
    for (int j = 0; j <= b.length(); j++) costs[j] = 8 * j;
    for (int i = 1; i <= a.length(); i++) {
      int row = i % 3 * stride, prev = (i + 2) % 3 * stride, prev2 = (i + 1) % 3 * stride;
      costs[row] = 9 * i;
      int minimum = costs[row];
      // Two edits cannot shift a prefix by more than two characters. Fence
      // the reused rows so values from a previous candidate cannot leak in.
      int first = Math.max(1, i - 2), last = Math.min(b.length(), i + 2);
      if (first > 1) costs[row + first - 1] = 21;
      if (last < b.length()) costs[row + last + 1] = 21;
      for (int j = first; j <= last; j++) {
        int best = Math.min(costs[prev + j] + 9, costs[row + j - 1] + 8);
        best = Math.min(best, costs[prev + j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 10));
        if (i > 1
            && j > 1
            && a.charAt(i - 1) == b.charAt(j - 2)
            && a.charAt(i - 2) == b.charAt(j - 1)) best = Math.min(best, costs[prev2 + j - 2] + 7);
        costs[row + j] = best;
        minimum = Math.min(minimum, best);
      }
      if (minimum > 20) return 21;
    }
    return costs[a.length() % 3 * stride + b.length()];
  }
}
