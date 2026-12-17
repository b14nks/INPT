package dev.quietkeys.input;

import android.content.SharedPreferences;
import android.inputmethodservice.InputMethodService;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class Keyboard extends InputMethodService {
  Board board;
  Engine engine;
  SharedPreferences prefs;
  final Capitalization caps = new Capitalization();
  boolean assist, symbols, extra, oversized;
  private boolean destroyed;
  private static final int VIBRATION_MS = 12;
  String typed = "", original = "", replacement = "", swiped = "";
  List<String> alternatives;

  public void onCreate() {
    super.onCreate();
    prefs = Setup.prefs(this);
    android.os.Handler main = new android.os.Handler(getMainLooper());
    new Thread(
            () -> {
              try {
                Engine ready = new Engine(getAssets().open("english.txt"));
                main.post(
                    () -> {
                      if (!destroyed) {
                        engine = ready;
                        if (board != null && isInputViewShown()) refresh();
                      }
                    });
              } catch (java.io.IOException | IllegalArgumentException failure) {
                main.post(
                    () -> {
                      if (!destroyed)
                        android.widget.Toast.makeText(
                                this, R.string.dictionary_error, android.widget.Toast.LENGTH_LONG)
                            .show();
                    });
              }
            },
            "INPT dictionary")
        .start();
  }

  @Override
  public void onDestroy() {
    destroyed = true;
    endSession();
    board = null;
    engine = null;
    super.onDestroy();
  }

  private void endSession() {
    clear();
    assist = false;
    caps.reset(false);
    if (board != null) {
      board.stop();
      board.clearSuggestions();
    }
  }

  public View onCreateInputView() {
    board = new Board(this);
    return board;
  }

  public boolean onEvaluateFullscreenMode() {
    return false;
  }

  public void onStartInputView(EditorInfo e, boolean restarting) {
    super.onStartInputView(e, restarting);
    int type = e.inputType,
        kind = type & InputType.TYPE_MASK_CLASS,
        variation = type & InputType.TYPE_MASK_VARIATION;
    boolean numbers =
        kind == InputType.TYPE_CLASS_NUMBER
            || kind == InputType.TYPE_CLASS_PHONE
            || kind == InputType.TYPE_CLASS_DATETIME;
    assist =
        kind == InputType.TYPE_CLASS_TEXT
            && (type & InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0
            && (variation == 0
                || variation == InputType.TYPE_TEXT_VARIATION_SHORT_MESSAGE
                || variation == InputType.TYPE_TEXT_VARIATION_LONG_MESSAGE
                || variation == InputType.TYPE_TEXT_VARIATION_EMAIL_SUBJECT
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_EDIT_TEXT);
    clear();
    extra = false;
    symbols = numbers;
    InputConnection ic = getCurrentInputConnection();
    caps.reset(assist && ic != null && ic.getCursorCapsMode(type) != 0);
    if (board != null) {
      board.settings = false;
      board.build();
      refresh();
    }
  }

  public void onFinishInputView(boolean finishing) {
    endSession();
    super.onFinishInputView(finishing);
  }

  public void onFinishInput() {
    endSession();
    super.onFinishInput();
  }

  void clear() {
    oversized = false;
    typed = original = replacement = swiped = "";
    alternatives = null;
  }

  boolean swipeEnabled() {
    return assist && !symbols && engine != null && prefs.getBoolean("swipe", true);
  }

  void buzz() {
    if (prefs.getBoolean("buzz", false)) {
      Vibrator v = getSystemService(Vibrator.class);
      if (v != null && v.hasVibrator())
        v.vibrate(VibrationEffect.createOneShot(VIBRATION_MS, VibrationEffect.DEFAULT_AMPLITUDE));
    }
  }

  void refresh() {
    if (board == null || board.settings) return;
    List<String> out = new ArrayList<>();
    if (assist && !symbols && !oversized && engine != null) {
      if (alternatives != null) out.addAll(alternatives);
      else if (!original.isEmpty()) out.addAll(Arrays.asList("↶ " + original, "the", "and"));
      else if (typed.isEmpty()) {
        InputConnection ic = getCurrentInputConnection();
        CharSequence prev = ic == null ? null : ic.getTextBeforeCursor(4, 0);
        String s = prev == null ? "" : prev.toString().toLowerCase(Locale.US);
        if (s.endsWith("the ")) out.addAll(Arrays.asList("park", "way", "time"));
        else if (s.endsWith("see ")) out.addAll(Arrays.asList("me", "you", "it"));
        else if (s.endsWith("you ")) out.addAll(Arrays.asList("are", "at", "can"));
        else if (s.endsWith("on ")) out.addAll(Arrays.asList("my", "the", "it"));
        else out.addAll(Arrays.asList("I", "the", "and"));
      } else
        for (String choice : engine.choices(typed.toLowerCase(Locale.US)))
          out.add(Capitalization.casing(typed, choice));
    }
    board.suggest(out);
  }

  void choose(int index, String word) {
    InputConnection ic = getCurrentInputConnection();
    if (!assist || ic == null || word.isEmpty()) return;
    if (index == 0 && !original.isEmpty()) {
      key("Delete");
      return;
    }
    if (!swiped.isEmpty()) Editor.replace(ic, swiped, word + " ");
    else if (!typed.isEmpty()) Editor.replace(ic, typed, word + " ");
    else ic.commitText(caps.word(word) + " ", 1);
    clear();
    lower();
    refresh();
  }

  void lower() {
    caps.consume();
    board.labels();
  }

  void swipe(float[] points, int count) {
    if (!swipeEnabled()) return;
    InputConnection ic = getCurrentInputConnection();
    if (ic == null) return;
    List<String> hits = engine.swipe(points, count);
    if (hits.isEmpty()) return;
    clear();
    alternatives = new ArrayList<>();
    for (String hit : hits) alternatives.add(caps.word(hit));
    swiped = alternatives.get(0) + " ";
    CharSequence prev = ic.getTextBeforeCursor(1, 0);
    boolean space = prev != null && prev.length() > 0 && Character.isLetterOrDigit(prev.charAt(0));
    ic.commitText((space ? " " : "") + swiped, 1);
    lower();
    refresh();
  }

  // Avoid treating the end of an identifier, URL, or partly edited word as a standalone word.
  private boolean standalone(InputConnection ic, String word) {
    CharSequence before = ic.getTextBeforeCursor(word.length() + 1, 0);
    if (before == null || before.length() < word.length()) return false;
    if (before.length() > word.length()) {
      char previous = before.charAt(before.length() - word.length() - 1);
      if (!Character.isWhitespace(previous) && "([{“‘\"".indexOf(previous) < 0) return false;
    }
    CharSequence after = ic.getTextAfterCursor(1, 0);
    if (after == null) return false;
    return after.length() == 0
        || Character.isWhitespace(after.charAt(0))
        || ",!?;:)]}”".indexOf(after.charAt(0)) >= 0;
  }

  void key(String key) {
    InputConnection ic = getCurrentInputConnection();
    if (ic == null) return;
    if (key.equals("Shift")) {
      caps.tap(android.os.SystemClock.uptimeMillis());
      board.labels();
      return;
    }
    if (key.equals("?123") || key.equals("ABC") || key.equals("More")) {
      if (key.equals("More")) extra = !extra;
      else {
        symbols = !symbols;
        extra = false;
      }
      board.build();
      refresh();
      return;
    }
    if (key.equals("Delete")) {
      String prefix = "";
      if (assist && !typed.isEmpty() && Editor.matches(ic, typed)) {
        prefix = typed.substring(0, typed.length() - 1);
        ic.deleteSurroundingText(1, 0);
      } else if (assist && !original.isEmpty()) {
        Editor.replace(ic, replacement, original);
      } else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
      clear();
      typed = prefix;
      refresh();
      return;
    }
    if (key.equals("Enter")) {
      if (!sendDefaultEditorAction(true)) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
      clear();
      refresh();
      return;
    }
    String text = key.equals("Space") ? " " : key;
    if (text.length() == 1 && Character.isLetter(text.charAt(0))) {
      text = caps.letter(text);
      if (!assist) {
        ic.commitText(text, 1);
        lower();
        return;
      }
      boolean skip = oversized;
      String prefix = Editor.matches(ic, typed) ? typed : "";
      clear();
      if (ic.commitText(text, 1)) {
        oversized = skip || prefix.length() >= Engine.MAX_WORD;
        if (!oversized) typed = prefix + text;
      }
      lower();
    } else {
      String old = typed, previousSwipe = swiped;
      clear();
      boolean done = false;
      if (assist
          && !old.isEmpty()
          && engine != null
          && prefs.getBoolean("correct", true)
          && " .,!?:".contains(text)
          && old.substring(1).equals(old.substring(1).toLowerCase(Locale.US))) {
        String target = Capitalization.casing(old, engine.correct(old.toLowerCase(Locale.US)));
        if (!target.equals(old) && standalone(ic, old) && Editor.replace(ic, old, target + text)) {
          original = old;
          replacement = target + text;
          done = true;
        }
      }
      if (!done && !previousSwipe.isEmpty() && ".,!?".contains(text))
        done = Editor.replace(ic, previousSwipe, previousSwipe.trim() + text);
      if (!done) ic.commitText(text, 1);
      if (assist && text.equals(" ") && !caps.locked && getCurrentInputEditorInfo() != null) {
        caps.reset(ic.getCursorCapsMode(getCurrentInputEditorInfo().inputType) != 0);
        board.labels();
      }
    }
    refresh();
  }

  public void onUpdateSelection(int a, int b, int start, int end, int cs, int ce) {
    super.onUpdateSelection(a, b, start, end, cs, ce);
    if (!assist || board == null) return;
    String check = !typed.isEmpty() ? typed : !replacement.isEmpty() ? replacement : swiped;
    InputConnection ic = getCurrentInputConnection();
    if (!check.isEmpty() && (start != end || ic == null || !Editor.matches(ic, check))) {
      clear();
      refresh();
    }
  }
}
