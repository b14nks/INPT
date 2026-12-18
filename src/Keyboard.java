package dev.quietkeys.input;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.SharedPreferences;
import android.inputmethodservice.InputMethodService;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputConnection;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class Keyboard extends InputMethodService {
  Board board;
  Engine engine;
  SharedPreferences prefs;
  final Capitalization caps = new Capitalization();
  boolean assist, symbols, extra, oversized;
  private boolean privateEditor = true;

  private boolean wordsEnabled() {
    return assist
        && !privateEditor
        && engine != null
        && prefs.getBoolean(PersonalWords.ENABLED, false);
  }

  private void syncWords() {
    if (engine != null)
      engine.usePersonalWords(wordsEnabled() ? PersonalWords.words() : Collections.emptyMap());
  }

  private void remember(String word) {
    if (wordsEnabled() && !engine.ranks.containsKey(word.toLowerCase(Locale.US)))
      PersonalWords.record(this, word);
  }

  private boolean learning() {
    return assist
        && !privateEditor
        && engine != null
        && prefs.getBoolean(CorrectionMemory.ENABLED, false);
  }

  private boolean learnable(String word) {
    return learning()
        && prefs.getBoolean("correct", true)
        && word.length() >= 2
        && word.substring(1).equals(word.substring(1).toLowerCase(Locale.US));
  }

  private boolean destroyed;
  private static final int VIBRATION_MS = 12;
  String typed = "", original = "", replacement = "", swiped = "";
  List<String> alternatives;
  private List<String> swipeCandidates;
  private String swipeId;
  private boolean pendingDelete;
  private boolean autoSpace;
  private long spaceTime;

  boolean adaptive() {
    return assist && !privateEditor && prefs.getBoolean("adaptive", false);
  }

  void moveCursor(int delta) {
    clear();
    for (int i = 0; i < Math.abs(delta); i++)
      sendDownUpKeyEvents(delta < 0 ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT);
    pendingDelete = assist;
    board.clearSuggestions();
  }

  void deleteWord() {
    InputConnection ic = getCurrentInputConnection();
    if (ic == null || !assist) return;
    CharSequence selected = ic.getSelectedText(0);
    if (selected != null && selected.length() > 0) {
      ic.commitText("", 1);
    } else {
      CharSequence left = ic.getTextBeforeCursor(128, 0);
      if (left == null) return;
      String suffix = Editor.lastWord(left.toString());
      if (suffix.isEmpty() || !Editor.replace(ic, suffix, "")) return;
    }
    clear();
    updateDeleteCaps(ic);
    refresh();
  }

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
    if (clipboard != null) {
      clipboard.removePrimaryClipChangedListener(clipChanged);
      clipboard = null;
    }
    clear();
    assist = false;
    privateEditor = true;
    syncWords();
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
    if (clipboard == null) {
      clipboard = getSystemService(ClipboardManager.class);
      if (clipboard != null) clipboard.addPrimaryClipChangedListener(clipChanged);
    }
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
    privateEditor = (e.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0;
    if (assist && !privateEditor && prefs.getBoolean(CorrectionMemory.ENABLED, false))
      CorrectionMemory.prepare(this);
    if (assist && !privateEditor && prefs.getBoolean(PersonalWords.ENABLED, false))
      PersonalWords.prepare(this);
    syncWords();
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

  // The first layout after changing navigation mode can still use the previous bar height.
  @Override
  public void onWindowShown() {
    super.onWindowShown();
    if (android.os.Build.VERSION.SDK_INT >= 35 && board != null) {
      Board visibleBoard = board;
      visibleBoard.postDelayed(
          () -> {
            if (!visibleBoard.isShown()) return;
            visibleBoard.requestLayout();
          },
          350);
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
    autoSpace = false;
    spaceTime = 0;
    oversized = false;
    typed = original = replacement = swiped = "";
    alternatives = null;
    swipeCandidates = null;
    swipeId = null;
    pendingDelete = false;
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

  private List<String> predictions(InputConnection ic) {
    return Phrases.predict(assist && ic != null ? ic.getTextBeforeCursor(48, 0) : null);
  }

  void refresh() {
    syncWords();
    if (board == null || board.settings) return;
    List<String> out = new ArrayList<>();
    if (assist && !symbols && !oversized && engine != null) {
      if (alternatives != null) out.addAll(alternatives);
      else if (typed.isEmpty()) {
        List<String> next = predictions(getCurrentInputConnection());
        if (!original.isEmpty()) out.add("↶ " + original);
        for (String suggestion : next) if (out.size() < 3) out.add(suggestion);
      } else
        for (String choice : engine.choices(typed.toLowerCase(Locale.US)))
          out.add(Capitalization.casing(typed, choice));
    }
    board.suggest(out);
  }

  private ClipboardManager clipboard;
  private final ClipboardManager.OnPrimaryClipChangedListener clipChanged =
      () -> {
        if (board != null) board.updatePaste();
      };

  // hasPrimaryClip also accepts images and empty clips. Query only text availability.
  @SuppressWarnings("deprecation")
  boolean hasClipboardText() {
    try {
      return clipboard != null && clipboard.hasText();
    } catch (SecurityException denied) {
      return false;
    }
  }

  void clearClipboard() {
    if (!hasClipboardText()) {
      board.updatePaste();
      return;
    }
    try {
      if (android.os.Build.VERSION.SDK_INT >= 28) clipboard.clearPrimaryClip();
      else clipboard.setPrimaryClip(ClipData.newPlainText("", ""));
      Toast.makeText(this, R.string.clip_cleared, Toast.LENGTH_SHORT).show();
    } catch (SecurityException denied) {
      Toast.makeText(this, R.string.clear_clip_failed, Toast.LENGTH_SHORT).show();
    }
    board.updatePaste();
  }

  // Read only on an explicit tap. Never resolve content URIs or route pasted text through key().
  void paste() {
    InputConnection ic = getCurrentInputConnection();
    if (ic == null) return;
    ClipData clip;
    try {
      clip = clipboard == null ? null : clipboard.getPrimaryClip();
    } catch (SecurityException denied) {
      Toast.makeText(this, R.string.paste_failed, Toast.LENGTH_SHORT).show();
      return;
    }
    CharSequence text =
        clip == null || clip.getItemCount() == 0 ? null : clip.getItemAt(0).getText();
    if (text == null || text.length() == 0) {
      Toast.makeText(this, R.string.no_clip_text, Toast.LENGTH_SHORT).show();
      return;
    }
    if (!ic.commitText(text.toString(), 1)) {
      Toast.makeText(this, R.string.paste_failed, Toast.LENGTH_SHORT).show();
      return;
    }
    clear();
    if (!caps.locked) {
      EditorInfo info = getCurrentInputEditorInfo();
      caps.reset(assist && info != null && ic.getCursorCapsMode(info.inputType) != 0);
      board.labels();
    }
    refresh();
  }

  void choose(int index, String word) {
    InputConnection ic = getCurrentInputConnection();
    if (!assist || ic == null || word.isEmpty()) return;
    if (index == 0 && !original.isEmpty()) {
      key("Delete");
      return;
    }
    boolean inserted;
    if (!swiped.isEmpty()) {
      inserted = Editor.replace(ic, swiped, word + " ");
      if (inserted && swipeId != null && learning() && !word.equals(alternatives.get(0))) {
        CorrectionMemory.vote(this, swipeId, swipeCandidates.indexOf(word.toLowerCase(Locale.US)));
      }
    } else if (!typed.isEmpty()) {
      boolean eligible = (learnable(typed) || wordsEnabled()) && standalone(ic, typed);
      inserted = Editor.replace(ic, typed, word + " ");
      if (inserted && eligible) {
        if (learnable(typed)) CorrectionMemory.record(this, engine, typed, word);
        if (word.equals(typed)) remember(typed);
      }
    } else inserted = ic.commitText(caps.word(word) + " ", 1);
    clear();
    autoSpace = inserted;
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
    syncWords();
    List<String> hits = engine.swipe(points, count, predictions(ic));
    if (hits.isEmpty()) return;
    finishPronoun(ic);
    clear();
    alternatives = new ArrayList<>();
    for (String hit : hits) alternatives.add(caps.word(engine.display(hit)));
    if (learning() && hits.size() > 1) {
      swipeCandidates = new ArrayList<>(hits);
      Collections.sort(swipeCandidates.subList(1, hits.size()));
      swipeId = CorrectionMemory.swipeId(this, swipeCandidates);
      int preferred = CorrectionMemory.preferredSwipe(this, swipeId, hits.size());
      if (preferred > 0)
        Collections.swap(alternatives, 0, hits.indexOf(swipeCandidates.get(preferred)));
    }
    swiped = alternatives.get(0) + " ";
    CharSequence prev = ic.getTextBeforeCursor(1, 0);
    boolean space = prev != null && prev.length() > 0 && Character.isLetterOrDigit(prev.charAt(0));
    if (!ic.commitText((space ? " " : "") + swiped, 1)) clear();
    else autoSpace = true;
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

  private void finishPronoun(InputConnection ic) {
    if (assist && typed.equals("i") && prefs.getBoolean("correct", true) && standalone(ic, typed)) {
      Editor.replace(ic, "i", "I");
    }
  }

  private void updateDeleteCaps(InputConnection ic) {
    if (caps.locked) return;
    // A plain text editor may omit the sentence flag. Ask explicitly after deleting.
    EditorInfo info = getCurrentInputEditorInfo();
    int modes = InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | (info == null ? 0 : info.inputType);
    caps.reset(ic.getCursorCapsMode(modes) != 0);
    board.labels();
  }

  void key(String key) {
    InputConnection ic = getCurrentInputConnection();
    if (ic == null) return;
    syncWords();
    pendingDelete = false;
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
        if (Editor.replace(ic, replacement, original)) {
          if (learnable(original)) CorrectionMemory.record(this, engine, original, original);
          if (replacement.endsWith(" ")) remember(original);
        }
      } else sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
      clear();
      typed = prefix;
      if (assist && !caps.locked) {
        pendingDelete = true;
        updateDeleteCaps(ic);
      }
      refresh();
      return;
    }
    if (key.equals("Enter")) {
      finishPronoun(ic);
      if (!sendDefaultEditorAction(true)) sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
      clear();
      refresh();
      return;
    }
    String text = key.equals("Space") ? " " : key;
    if ("';\")]}…".contains(text)) finishPronoun(ic);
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
      String old = typed;
      boolean generated = autoSpace;
      long previous = spaceTime;
      clear();
      boolean done = false;
      if (assist
          && !old.isEmpty()
          && engine != null
          && prefs.getBoolean("correct", true)
          && " .,!?:".contains(text)
          && old.substring(1).equals(old.substring(1).toLowerCase(Locale.US))) {
        String input = old.toLowerCase(Locale.US);
        Autocorrect.Result result = engine.correction(input);
        boolean eligible = result.options[0] != null && standalone(ic, old);
        String corrected =
            eligible && learnable(old)
                ? CorrectionMemory.apply(this, input, result)
                : result.automatic;
        String target = Capitalization.casing(old, corrected);
        if (eligible && !target.equals(old) && Editor.replace(ic, old, target + text)) {
          original = old;
          replacement = target + text;
          if (text.equals(" ")) spaceTime = android.os.SystemClock.uptimeMillis();
          done = true;
        }
      }
      if (assist && !done && (generated || previous != 0)) {
        if (".,!?;:')]}".contains(text)) done = Editor.replace(ic, " ", text);
        else if (text.equals(" ") && Editor.matches(ic, " ")) {
          if (previous != 0
              && prefs.getBoolean("period", false)
              && android.os.SystemClock.uptimeMillis() - previous <= 420) {
            CharSequence left = ic.getTextBeforeCursor(2, 0);
            if (left != null && left.length() == 2 && Character.isLetterOrDigit(left.charAt(0)))
              done = Editor.replace(ic, " ", ". ");
          }
          if (!done) {
            autoSpace = generated;
            spaceTime = previous;
            done = true;
          }
        }
      }
      if (!done) {
        boolean keep =
            wordsEnabled()
                && old.length() >= 3
                && " ,!?".contains(text)
                && !engine.ranks.containsKey(old.toLowerCase(Locale.US))
                && standalone(ic, old)
                && Editor.matches(ic, old);
        if (ic.commitText(text, 1)) {
          if (keep) remember(old);
          if (assist && text.equals(" ") && !old.isEmpty())
            spaceTime = android.os.SystemClock.uptimeMillis();
        }
      }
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
    if ((autoSpace || spaceTime != 0) && (start != end || (a == b && a > start))) {
      autoSpace = false;
      spaceTime = 0;
    }
    if (pendingDelete && start == end) {
      pendingDelete = false;
      InputConnection current = getCurrentInputConnection();
      if (current != null) updateDeleteCaps(current);
    }
    String check = !typed.isEmpty() ? typed : !replacement.isEmpty() ? replacement : swiped;
    InputConnection ic = getCurrentInputConnection();
    if (!check.isEmpty() && (start != end || ic == null || !Editor.matches(ic, check))) {
      clear();
      refresh();
    }
  }
}
