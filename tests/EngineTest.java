package dev.quietkeys.input;

import java.io.FileInputStream;
import java.util.List;
import java.util.Random;

public class EngineTest {
  static void check(boolean ok, String message) {
    if (!ok) throw new AssertionError(message);
  }

  public static void main(String[] args) throws Exception {
    Capitalization caps = new Capitalization();
    caps.reset(false);
    caps.tap(1000);
    check(caps.letter("a").equals("A"), "Shift");
    caps.consume();
    check(caps.letter("a").equals("a"), "One shot");
    caps.tap(1800);
    caps.tap(2000);
    caps.consume();
    check(caps.word("home").equals("HOME"), "Caps lock");
    caps.tap(2500);
    check(!caps.locked && !caps.shifted, "Unlock");
    caps.reset(true);
    caps.tap(3100);
    caps.tap(3250);
    check(caps.locked, "Double tap while auto-capitalized");
    try {
      new Engine(new java.io.ByteArrayInputStream(new byte[0]));
      throw new AssertionError("Empty dictionary accepted");
    } catch (java.io.IOException expected) {
    }
    Engine engine = new Engine(new FileInputStream("assets/english.txt"));
    System.out.println(engine.ranks.size() + " English entries");
    check(engine.ranks.size() > 60000, "Missing dictionary");
    for (String pair :
        "teh:the adn:and helo:hello yuo:you peopel:people messgae:message keyboard:keyboard quiet:quiet"
            .split(" ")) {
      String[] p = pair.split(":");
      String found = engine.correct(p[0]);
      check(found.equals(p[1]), pair + " got " + found);
    }
    check(engine.choices("teh").get(1).equals("the"), "Correction placement");
    check(engine.choices("keybo").contains("keyboard"), "Completion");
    check(engine.swipe(new float[] {0, 0}).isEmpty(), "Incomplete gesture");
    check(engine.swipe(Engine.path("to")).contains("too"), "Repeated-letter alternative");
    float[] p = Engine.path("to");
    float[] loop = {p[0], p[1], p[2], p[3], p[2] + .33f, p[3] + .1f, p[2], p[3]};
    check(engine.swipe(loop).get(0).equals("too"), "Loop indicates doubled vowel");
    Random random = new Random(23);
    for (String word :
        "home hello world keyboard swipe park coffee morning tomorrow thanks there time friend today meeting"
            .split(" ")) {
      float[] path = Engine.path(word);
      for (int i = 0; i < path.length; i++) path[i] += .28f * (random.nextFloat() - .5f);
      List<String> hits = engine.swipe(path);
      System.out.println(word + " -> " + hits);
      check(!hits.isEmpty() && hits.get(0).equals(word), word);
    }
  }
}
