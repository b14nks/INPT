package dev.quietkeys.input;

import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Random;

// Deterministic simulated input, independent of the recognizer's matching code.
public final class InputBenchmark {
  static float[] trace(String w, int variant, Random r) {
    float[] anchors = Engine.path(w.replaceAll("(.)\\1+", "$1"));
    int n = anchors.length / 2;
    float[] line = new float[32 * n];
    int count = 0;
    for (int i = 0; i < anchors.length; i++) {
      double noise =
          variant == 0 ? .08 : variant == 2 && (i < 2 || i >= anchors.length - 2) ? .42 : .21;
      anchors[i] += noise * Math.max(-2, Math.min(2, r.nextGaussian()));
    }
    for (int i = 0; i < n - 1; i++) {
      int steps = 3 + r.nextInt(12);
      double bend = (r.nextDouble() - .5) * (variant == 3 ? .8 : .19);
      for (int step = 0; step < steps; step++) {
        double t = (double) step / steps;
        for (int a = 0; a < 2; a++) {
          int k = i * 2 + a;
          line[count++] =
              (float)
                  (anchors[k] * (1 - t)
                      + anchors[k + 2] * t
                      + (a == 1 ? bend * Math.sin(Math.PI * t) : 0)
                      + .026 * r.nextGaussian());
        }
      }
    }
    line[count++] = anchors[anchors.length - 2];
    line[count++] = anchors[anchors.length - 1];
    if (variant == 1 || variant == 3) {
      for (int pass = 0; pass < (variant == 1 ? 2 : 4); pass++) {
        float[] prev = line.clone();
        for (int j = 2; j < count - 2; j++)
          line[j] = (prev[j - 2] + 2 * prev[j] + prev[j + 2]) * .25f;
      }
    }
    return Arrays.copyOf(line, count);
  }

  static String typo(String w, int op, Random r) {
    int i = r.nextInt(w.length() - (op == 0 ? 1 : 0));
    char c = w.charAt(i);
    String a = w.substring(0, i), b = w.substring(i + 1);
    if (op == 0) return a + b.charAt(0) + c + b.substring(1);
    if (op == 1) return a + b;
    if (op == 2) return a + c + c + b;
    int j;
    do {
      j = r.nextInt(26);
    } while (j == c - 'a' || Engine.dist(Engine.X[c - 'a'], Engine.Y[c - 'a'], j) > 1.3);
    char other = (char) ('a' + j);
    if (op == 3) return a + other + b;
    if (op == 4) return a + other + c + b;
    return typo(typo(w, 0, r), 1, r);
  }

  public static void main(String[] args) throws Exception {
    Engine e = new Engine(new FileInputStream("assets/english.txt"));
    List<String> words = new ArrayList<>();
    for (String w : e.ranks.keySet())
      if (e.ranks.get(w) <= 14000 && w.length() >= 3 && w.length() <= 12) words.add(w);
    Collections.sort(words);
    Collections.shuffle(words, new Random(30721));
    boolean hold = args.length > 0 && args[0].equals("holdout");
    boolean corrections = args.length > 1 && args[1].equals("corrections");
    boolean fresh = corrections && args.length > 2 && args[2].equals("fresh");
    int offset = (fresh ? 8000 : corrections ? 4000 : 0) + (hold ? 2000 : 0);
    // Reserve the last common words and a separate slice of less frequent words.
    boolean mixed = hold && args.length > 1 && args[1].equals("mixed");
    boolean extended = args.length > 1 && args[1].equals("extended");
    if (mixed || extended) {
      List<String> rare = new ArrayList<>();
      for (String w : e.ranks.keySet()) {
        int rank = e.ranks.get(w);
        if (rank > 14000 && rank <= 40000 && w.length() >= 3 && w.length() <= 12) rare.add(w);
      }
      Collections.sort(rare);
      Collections.shuffle(rare, new Random(30721));
      if (extended) {
        // Balance common and less frequent words, with disjoint tuning and evaluation sets.
        int start = hold ? 9000 : 7000;
        words = new ArrayList<>(words.subList(start, start + 1000));
        words.addAll(rare.subList(start, start + 1000));
      } else {
        words = new ArrayList<>(words.subList(12000, words.size()));
        words.addAll(rare.subList(4000, 4000 + 2500 - words.size()));
      }
    } else words = words.subList(offset, offset + 2000);
    Random r =
        new Random(
            extended
                ? (hold ? 18732 : 4261)
                : mixed
                    ? 8794
                    : fresh
                        ? (hold ? 618 : 704)
                        : corrections ? (hold ? 321 : 512) : (hold ? 972 : 371));
    for (int op = 0; !corrections && op < 4; op++) {
      int first = 0, top = 0, miss = 0;
      long time = 0;
      for (String word : words) {
        float[] p = trace(word, op, r);
        long start = System.nanoTime();
        List<String> hits = e.swipe(p);
        time += System.nanoTime() - start;
        if (hits.contains(word)) top++;
        if (!hits.isEmpty() && hits.get(0).equals(word)) first++;
        else if (!hold && miss++ < 4) System.out.print(word + "=" + hits + " ");
      }
      System.out.printf(
          "swipe %d: %d/%d top3 %d mean %.2f ms%n",
          op, first, words.size(), top, time / 1e6 / words.size());
    }
    for (int op = 0; op < 6; op++) {
      int ok = 0, bad = 0, total = 0, shown = 0;
      for (String word : words) {
        if (word.length() < 5 || op == 5 && word.length() < 8) continue;
        String t = typo(word, op, r);
        if (e.ranks.containsKey(t)) continue;
        total++;
        String out = e.correct(t);
        if (out.equals(word)) ok++;
        else if (!out.equals(t)) {
          bad++;
          if (!hold && bad < 4) System.out.print(t + "->" + out + "(" + word + ") ");
        }
        if (e.choices(t).contains(word)) shown++;
      }
      System.out.printf("typo %d: %d/%d wrong %d suggested %d%n", op, ok, total, bad, shown);
    }
  }
}
