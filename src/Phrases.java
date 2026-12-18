package dev.quietkeys.input;

import java.util.*;

// Ordered continuations for one or two preceding words. No editor text is retained.
final class Phrases {
  private static final Map<String, List<String>> next = new HashMap<>();
  private static final List<String> defaults = Arrays.asList("I", "the", "and");

  static {
    String[] entries = {
      "see you:soon later tomorrow",
      "on my:way own phone",
      "how are:you things we",
      "i love:you this it",
      "i am:going not so",
      "i will:be get call",
      "i can:do see help",
      "i have:to a been",
      "i need:to a help",
      "i want:to a you",
      "i think:that you so",
      "i hope:you we it",
      "i feel:like so better",
      "i just:got saw wanted",
      "i was:going thinking just",
      "i would:like love be",
      "i know:you that what",
      "i don't:know think want",
      "let me:know see check",
      "let us:know go see",
      "do you:want have know",
      "are you:going sure free",
      "can you:please send help",
      "will you:be able come",
      "would you:like mind be",
      "did you:get see know",
      "thank you:for so very",
      "thanks for:the your helping",
      "for your:help time support",
      "talk to:you me them",
      "want to:go see be",
      "going to:the be get",
      "have to:go be get",
      "need to:get go be",
      "to the:store office park",
      "at the:moment end store",
      "in the:morning afternoon evening",
      "on the:way phone road",
      "of the:day year week",
      "for the:first next rest",
      "by the:way time end",
      "a great:day time weekend",
      "have a:good great nice",
      "a good:day time idea",
      "as soon:as possible after",
      "as you:can know wish",
      "get back:to home soon",
      "get to:the work know",
      "what time:are is do",
      "what do:you we they",
      "what are:you the we",
      "how do:you we they",
      "where are:you we they",
      "looking forward:to",
      "please let:me us",
      "be there:soon in at",
      "see if:you we it",
      "i'm on:my the it",
      "i'll be:there back home",
      "i'm going:to home out",
      "call you:back later tomorrow",
      "see:you me the",
      "you:are can have",
      "are:you we the",
      "on:the my a",
      "the:park way time",
      "i:am have will",
      "a:little good few",
      "my:phone friend first",
      "in:the a my",
      "to:the be get",
      "is:the a it",
      "it:is was will",
      "was:a the just",
      "we:can are have",
      "and:the I you",
      "how:are much do",
      "what:is are do",
      "where:is are do",
      "when:you are will",
      "thanks:for so again",
      "thank:you goodness them",
      "please:let send call",
      "good:morning night luck",
      "happy:birthday holidays anniversary",
      "this:is morning weekend",
      "can:you I we",
      "let:me us go",
      "at:the home work",
      "for:the you a",
      "with:you the me",
      "call:me you back",
      "love:you it this",
      "have:a to been",
      "will:be you have",
      "going:to home out",
      "just:got a wanted",
      "your:phone name help",
      "that:is was the",
      "about:the it you",
      "be:there able back",
      "sounds:good great like",
      "no:problem worries thanks",
      "don't:know want forget",
      "i'm:going sorry not",
      "i'll:be call see"
    };
    for (String entry : entries) {
      String[] parts = entry.split(":");
      next.put(parts[0], Arrays.asList(parts[1].split(" ")));
    }
  }

  static List<String> predict(CharSequence before) {
    if (before == null || before.length() == 0) return defaults;
    String s = before.toString().toLowerCase(Locale.US);
    int end = s.length();
    while (end > 0 && s.charAt(end - 1) == ' ') end--;
    if (end == 0 || end == s.length()) return defaults;
    int a = end;
    while (a > 0 && letter(s.charAt(a - 1))) a--;
    if (a == end || a > 0 && !Character.isWhitespace(s.charAt(a - 1))) return defaults;
    String last = s.substring(a, end);
    int b = a;
    while (b > 0 && s.charAt(b - 1) == ' ') b--;
    int start = b;
    while (start > 0 && letter(s.charAt(start - 1))) start--;
    List<String> pair =
        start < b && (start == 0 || Character.isWhitespace(s.charAt(start - 1)))
            ? next.get(s.substring(start, b) + " " + last)
            : null;
    List<String> single = next.get(last);
    if (pair == null) return single == null ? defaults : single;
    if (pair.size() == 3) return pair;
    List<String> out = new ArrayList<>(pair);
    for (String word : single == null ? defaults : single)
      if (out.size() < 3 && !out.contains(word)) out.add(word);
    return out;
  }

  static boolean letter(char c) {
    return c >= 'a' && c <= 'z' || c == '\'';
  }

  static float bonus(List<String> words, String candidate) {
    if (words == defaults) return 0;
    int index = words.indexOf(candidate);
    return index < 0 ? 0 : .024f - .005f * index;
  }
}
