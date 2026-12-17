package dev.quietkeys.input;

import java.io.FileInputStream;
import java.util.Random;

public class CorrectionBenchmark {
  public static void main(String[] args) throws Exception {
    Engine e = new Engine(new FileInputStream("assets/english.txt"));
    Random r = new Random(231);
    for (int op = 0; op < 4; op++) {
      int n = 0, ok = 0, bad = 0, suggest = 0;

      for (String w : new java.util.TreeSet<>(e.ranks.keySet())) {
        if (w.length() < 5 || w.length() > 13 || e.ranks.get(w) > 5000) continue;
        int i = r.nextInt(w.length() - 1);
        String a = w.substring(0, i), b = w.substring(i + 1);
        char c = w.charAt(i);
        String t =
            op == 0
                ? a + b.charAt(0) + c + b.substring(1)
                : op == 1 ? a + b : op == 2 ? a + c + c + b : a + near(c, r) + b;
        if (e.ranks.containsKey(t)) continue;
        n++;
        String found = e.correct(t);
        if (found.equals(w)) ok++;
        else if (!found.equals(t)) bad++;
        if (e.choices(t).contains(w)) suggest++;
      }
      System.out.println(
          new String[] {"swap", "missing", "double", "neighbor"}[op]
              + ": "
              + n
              + " correct "
              + ok
              + " wrong "
              + bad
              + " suggested "
              + suggest);
    }
  }

  static char near(char c, Random r) {
    StringBuilder b = new StringBuilder();
    for (int j = 0; j < 26; j++)
      if (j != c - 97 && Engine.dist(Engine.X[c - 97], Engine.Y[c - 97], j) <= 1.3)
        b.append((char) (97 + j));
    return b.charAt(r.nextInt(b.length()));
  }
}
