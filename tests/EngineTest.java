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
    check(Phrases.predict("See you ").get(0).equals("soon"), "Two-word prediction");
    check(Phrases.predict("on my ").get(0).equals("way"), "On my way");
    check(Phrases.predict("How are ").get(0).equals("you"), "How are you");
    check(Phrases.predict("I love ").get(0).equals("you"), "I love you");
    check(Phrases.predict("someone@you ").get(0).equals("I"), "Ignore identifiers");
    Engine engine = new Engine(new FileInputStream("assets/english.txt"));
    Random contextNoise = new Random(4);
    int recovered = 0;
    for (int i = 0; i < 24; i++) {
      float[] trace = InputBenchmark.trace("way", i % 4, contextNoise);
      List<String> plain = engine.swipe(trace);
      List<String> contextual = engine.swipe(trace, trace.length, Phrases.predict("on my "));
      boolean hit = !contextual.isEmpty() && contextual.get(0).equals("way");
      if (!plain.isEmpty() && plain.get(0).equals("way")) check(hit, "Context lost correct match");
      else if (hit) recovered++;
    }
    check(recovered > 0, "Context should help on my way");
    System.out.println(engine.ranks.size() + " English entries");
    check(engine.ranks.size() > 60000, "Missing dictionary");
    for (String pair :
        "teh:the adn:and helo:hello yuo:you peopel:people messgae:message keyboard:keyboard quiet:quiet"
            .split(" ")) {
      String[] p = pair.split(":");
      String found = engine.correct(p[0]);
      check(found.equals(p[1]), pair + " got " + found);
    }
    for (String pair :
        "theif:thief atleast:at_least imnot:I'm_not rightnow:right_now teh:the thsi:this taht:that yuo:you adn:and hte:the helo:hello helol:hello helllo:hello wrold:world wrld:world wokring:working writting:writing goverment:government peopel:people freind:friend seperately:separately definately:definitely becuase:because becasue:because beacuse:because becouse:because tomorow:tomorrow tommorow:tomorrow tommorrow:tomorrow tomorroe:tomorrow recieve:receive beleive:believe embarass:embarrass adress:address thier:their wierd:weird mesage:message messgae:message messsage:message amazign:amazing almsot:almost keybaord:keyboard keybord:keyboard kebyoard:keyboard autocorect:autocorrect succesful:successful restaraunt:restaurant alot:a_lot doesnt:doesn't shouldnt:shouldn't wouldnt:wouldn't couldnt:couldn't ive:I've youre:you're havent:haven't wasnt:wasn't theyre:they're theyve:they've thats:that's didnt:didn't couldntve:couldn't've"
            .split(" ")) {
      String[] parts = pair.split(":");
      check(engine.correct(parts[0]).equals(parts[1].replace('_', ' ')), pair);
    }
    for (String keep :
        "ben alex jane john taylor avery inpt krnl odmt graphene pixel github codex openai kotlin adb api imho idk btw lol brb omg lmao tbh smh thx pls plz rn gonna wanna yeah nah nope yup okay ok cantaloupe form from were well shell ill its lets hell duck ducking food good today home their there typing quiet keys"
            .split(" ")) {
      check(engine.correct(keep).equals(keep), "Changed intentional spelling: " + keep);
    }
    check(
        engine.choices("keyboars").contains("keyboard")
            && engine.correct("keyboars").equals("keyboars"),
        "Offer ambiguous guesses without committing");
    check(engine.choices("theyre").get(1).equals("they're"), "Contraction suggestion");
    check(engine.choices("teh").get(1).equals("the"), "Correction placement");
    check(engine.choices("keybo").contains("keyboard"), "Completion");
    check(engine.correct("i").equals("I"), "Pronoun");
    check(engine.correct("eachother").equals("each other"), "Joined words");
    check(engine.correct("tomorrwo").equals("tomorrow"), "Final swap");
    check(engine.correct("eybaord").equals("keyboard"), "Missing first key and swap");
    check(engine.swipe(new float[] {0, 0}).isEmpty(), "Incomplete gesture");
    check(engine.swipe(Engine.path("to")).contains("too"), "Repeated-letter alternative");
    float[] p = Engine.path("to");
    float[] loop = {p[0], p[1], p[2], p[3], p[2] + .33f, p[3] + .1f, p[2], p[3]};
    check(engine.swipe(loop).get(0).equals("too"), "Loop indicates doubled vowel");
    check(engine.correct("zevora").equals("zevora"), "Name baseline");
    engine.usePersonalWords(java.util.Collections.singletonMap("zevora", "Zevora"));
    check(engine.choices("zev").contains("Zevora"), "Personal completion");
    check(engine.correct("zevora").equals("Zevora"), "Remember capital");
    check(engine.correct("zeovra").equals("Zevora"), "Personal transposition");
    check(engine.correct("zebra").equals("zebra"), "Keep known word");
    check(engine.swipe(Engine.path("zevora")).get(0).equals("zevora"), "Personal swipe");
    engine.usePersonalWords(java.util.Collections.emptyMap());
    check(!engine.swipe(Engine.path("zevora")).contains("zevora"), "Remove swipe");
    check(!engine.choices("zev").contains("Zevora"), "Remove completion");
    check(engine.correct("oused").equals("oused"), "Avoid forcing used over housed");
    check(engine.correct("angeels").equals("angeels"), "Ambiguous angels or angeles");
    // A rounded swipe with a small E-R-E reversal near the end.
    float[] there = {
      4.56f, 0.12f, 4.82f, 0.24f, 5.07f, 0.37f, 5.32f, 0.51f, 5.56f, 0.67f, 5.79f, 0.84f, 5.62f,
      0.93f, 5.33f, 0.91f, 5.05f, 0.87f, 4.76f, 0.82f, 4.48f, 0.75f, 4.21f, 0.69f, 3.93f, 0.62f,
      3.65f, 0.53f, 3.38f, 0.44f, 3.12f, 0.33f, 2.88f, 0.18f, 3.04f, 0.04f, 3.32f, -0.04f, 3.44f,
      0.0f, 3.17f, 0.12f, 2.9f, 0.21f, 2.62f, 0.25f, 2.33f, 0.24f
    };
    check(engine.swipe(there).get(0).equals("there"), "Distinguish there from thee");
    check(engine.correct("briads").equals("braids"), "Less common transposition");
    check(engine.correct("bruuise").equals("bruise"), "Less common doubled key");
    check(
        engine.swipe(InputBenchmark.trace("morning", 3, new Random(10))).get(0).equals("morning"),
        "Rounded morning vs mourning");
    check(
        engine.swipe(InputBenchmark.trace("today", 3, new Random(2))).get(0).equals("today"),
        "Rounded today vs toasty");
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
