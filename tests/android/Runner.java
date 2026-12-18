package local.inpt.checks;

import static android.text.InputType.TYPE_CLASS_NUMBER;
import static android.text.InputType.TYPE_CLASS_TEXT;
import static android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL;
import static android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS;
import static android.text.InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS;
import static android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD;
import static android.text.InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD;
import static android.text.InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD;

import android.accessibilityservice.AccessibilityServiceInfo;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

public class Runner extends Instrumentation {
  UiAutomation ui;

  public void onCreate(Bundle b) {
    super.onCreate(b);
    start();
  }

  AccessibilityNodeInfo find(String text) {
    for (AccessibilityWindowInfo w : ui.getWindows()) {
      if (w.getType() != AccessibilityWindowInfo.TYPE_INPUT_METHOD) continue;
      AccessibilityNodeInfo root = w.getRoot();
      if (root == null) continue;
      for (AccessibilityNodeInfo n : root.findAccessibilityNodeInfosByText(text)) {
        if (text.equals("" + n.getContentDescription())
            || text.equals("" + n.getText())
            || text.equals("Theme")
            || text.equals("Auto") && ("" + n.getText()).startsWith("Auto")) return n;
      }
    }
    return null;
  }

  void click(String text) {
    for (int attempt = 0; attempt < 16; attempt++) {
      AccessibilityNodeInfo n = find(text);
      if (n != null && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
        SystemClock.sleep(145);
        return;
      }
      SystemClock.sleep(120);
    }
    throw new RuntimeException("Missing " + text);
  }

  Fields fields;

  void reset(int type) {
    runOnMainSync(() -> fields.reset(type));
    SystemClock.sleep(550);
  }

  void expect(String name, String expected) {
    for (int i = 0; i < 12; i++) {
      boolean[] ok = {false};
      runOnMainSync(() -> ok[0] = expected.contentEquals(fields.field.getText()));
      if (ok[0]) {
        android.util.Log.i("InptChecks", name + " passed");
        return;
      }
      SystemClock.sleep(100);
    }
    throw new AssertionError(name);
  }

  void gesture(boolean cancel) {
    int[][] points = {{430, 1180}, {606, 1070}, {571, 1296}, {184, 1070}, {184, 1070}};
    sendPath(points, cancel);
  }

  void sendPath(int[][] points, boolean cancel) {
    long start = SystemClock.uptimeMillis();
    for (int i = 0; i < points.length; i++) {
      int action =
          i == 0
              ? MotionEvent.ACTION_DOWN
              : i == points.length - 1
                  ? (cancel ? MotionEvent.ACTION_CANCEL : MotionEvent.ACTION_UP)
                  : MotionEvent.ACTION_MOVE;
      MotionEvent e =
          MotionEvent.obtain(
              start, SystemClock.uptimeMillis(), action, points[i][0], points[i][1], 0);
      e.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
      ui.injectInputEvent(e, true);
      e.recycle();
      SystemClock.sleep(65);
    }
  }

  private void type(String word) {
    for (int i = 0; i < word.length(); i++) click(String.valueOf(word.charAt(i)));
  }

  private void swipeExpect(String name, String word) {
    reset(TYPE_CLASS_TEXT);
    gesture(false);
    expect(name, word + " ");
  }

  private void personalToggle() {
    click("Typing settings");
    click("Learn new words");
    click("Done");
  }

  private void copy(String text) {
    runOnMainSync(
        () ->
            fields
                .getSystemService(android.content.ClipboardManager.class)
                .setPrimaryClip(android.content.ClipData.newPlainText("INPT test", text)));
  }

  private void expectPaste(boolean visible) {
    for (int i = 0; i < 24; i++) {
      if ((find("Paste") != null) == visible) return;
      SystemClock.sleep(100);
    }
    throw new AssertionError("Expected Paste visibility " + visible);
  }

  private void holdPaste() {
    expectPaste(true);
    android.graphics.Rect bounds = new android.graphics.Rect();
    find("Paste").getBoundsInScreen(bounds);
    long start = SystemClock.uptimeMillis();
    for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
      MotionEvent event =
          MotionEvent.obtain(
              start, SystemClock.uptimeMillis(), action, bounds.centerX(), bounds.centerY(), 0);
      event.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);
      ui.injectInputEvent(event, true);
      event.recycle();
      if (action == MotionEvent.ACTION_DOWN)
        SystemClock.sleep(android.view.ViewConfiguration.getLongPressTimeout() + 300);
    }
  }

  private void testPaste() {
    reset(TYPE_CLASS_TEXT);
    type("teh");
    copy(" test");
    click("Paste");
    expect("Paste after typed prefix", "teh test");
    runOnMainSync(() -> fields.field.setSelection(4, 8));
    copy("fresh");
    click("Paste");
    expect("Paste replaces selection", "teh fresh");
    copy("");
    expectPaste(false);
    expect("Empty clip hides Paste", "teh fresh");
    copy("clear me");
    holdPaste();
    expectPaste(false);
    if (fields.getSystemService(android.content.ClipboardManager.class).hasPrimaryClip())
      throw new AssertionError("Clipboard still populated");
    expect("Long press clears without pasting", "teh fresh");
    reset(TYPE_CLASS_TEXT);
    expectPaste(false);
    copy("Zevora");
    for (int i = 0; i < 3; i++) {
      click("Paste");
      click("Space");
    }
    expect("Verbatim repeated paste", "Zevora Zevora Zevora ");
    reset(TYPE_CLASS_TEXT);
    type("zev");
    if (find("Zevora") != null) throw new AssertionError("Learned pasted text");
  }

  void testNewEditing() {
    reset(TYPE_CLASS_TEXT);
    type("see");
    click("Space");
    type("yuo");
    click("Space");
    expect("Context correction", "see you ");
    click("soon");
    expect("Next phrase", "see you soon ");
    click(".");
    expect("Punctuation", "see you soon.");
    reset(TYPE_CLASS_TEXT);
    type("abcd");
    sendPath(new int[][] {{370, 1390}, {341, 1390}, {311, 1390}}, false);
    click("x");
    expect("Cursor left", "abxcd");
    sendPath(new int[][] {{370, 1390}, {400, 1390}, {430, 1390}}, false);
    click("y");
    expect("Cursor right", "abxcdy");
    reset(TYPE_CLASS_TEXT);
    type("hi");
    click("Space");
    type("cat");
    int[][] path = {{660, 1280}, {614, 1280}, {548, 1280}};
    sendPath(path, true);
    expect("Cancel delete word", "hi cat");
    sendPath(path, false);
    expect("Delete one word", "hi ");
    reset(TYPE_CLASS_TEXT);
    type("hey");
    click("Space");
    click("Space");
    expect("Collapse extra space", "hey ");
    click("Typing settings");
    click("Double-space for period");
    click("Adaptive taps");
    click("Done");
    try {
      reset(TYPE_CLASS_TEXT);
      type("hey");
      click("Space");
      click("Space");
      expect("Period shortcut", "hey. ");
      reset(TYPE_CLASS_TEXT);
      for (int i = 0; i < 24; i++) sendPath(new int[][] {{374, 1160}, {374, 1160}}, false);
      reset(TYPE_CLASS_TEXT);
      sendPath(new int[][] {{398, 1160}, {398, 1160}}, false);
      expect("Adaptive taps", "g");
      reset(TYPE_CLASS_TEXT | TYPE_TEXT_VARIATION_PASSWORD);
      sendPath(new int[][] {{398, 1160}, {398, 1160}}, false);
      expect("Private taps", "h");
    } finally {
      reset(TYPE_CLASS_TEXT);
      click("Typing settings");
      click("Double-space for period");
      click("Adaptive taps");
      click("Done");
    }
    reset(TYPE_CLASS_TEXT);
    sendPath(new int[][] {{398, 1160}, {398, 1160}}, false);
    expect("Default taps", "h");
  }

  AccessibilityNodeInfo lookup(AccessibilityNodeInfo n, String name) {
    if (n == null) return null;
    if (name == null ? n.isEditable() : name.equalsIgnoreCase("" + n.getText())) return n;
    for (int i = 0; i < n.getChildCount(); i++) {
      AccessibilityNodeInfo result = lookup(n.getChild(i), name);
      if (result != null) return result;
    }
    return null;
  }

  AccessibilityNodeInfo appNode(String name) {
    for (int i = 0; i < 20; i++) {
      AccessibilityNodeInfo node = lookup(ui.getRootInActiveWindow(), name);
      if (node != null) return node;
      SystemClock.sleep(120);
    }
    throw new AssertionError("App node missing " + name);
  }

  void press(String name) {
    if (!appNode(name).performAction(AccessibilityNodeInfo.ACTION_CLICK))
      throw new AssertionError(name);
    SystemClock.sleep(500);
  }

  void enter(String word) {
    Bundle args = new Bundle();
    args.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, word);
    if (!appNode(null).performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args))
      throw new AssertionError("Entry failed");
    SystemClock.sleep(300);
  }

  void manager() {
    reset(TYPE_CLASS_TEXT);
    click("Typing settings");
    click("Personal dictionary");
    SystemClock.sleep(900);
  }

  void testManager() {
    manager();
    press("Add word");
    enter("Glypha");
    press("Save");
    appNode("Glypha");
    enter("xyzxyz");
    appNode("No matching words");
    enter("gly");
    press("Edit");
    enter("GLypha");
    press("Save");
    press("Done");
    SystemClock.sleep(700);
    reset(TYPE_CLASS_TEXT);
    type("glypha");
    click("Space");
    expect("Saved casing", "GLypha ");
    manager();
    enter("gly");
    press("Forget");
    press("Forget");
    appNode("No words saved yet");
    press("Done");
    SystemClock.sleep(700);
    reset(TYPE_CLASS_TEXT);
    type("glypha");
    click("Space");
    expect("Forgot spelling", "glypha ");
  }

  private void testWords() {
    reset(TYPE_CLASS_TEXT);
    click("Typing settings");
    if (find("Learn new words") == null || find("Learn new words").isChecked())
      throw new AssertionError("Use a fresh dictionary");
    click("Learn new words");
    click("Done");
    testManager();
    testPaste();
    runOnMainSync(
        () ->
            fields.field.setImeOptions(
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING));
    reset(TYPE_CLASS_TEXT);
    click("Shift");
    type("zevora");
    click("Space");
    expect("Private use does not count toward learning", "Zevora ");
    runOnMainSync(() -> fields.field.setImeOptions(0));
    for (int i = 0; i < 3; i++) {
      reset(TYPE_CLASS_TEXT);
      click("Shift");
      type("zev");
      if (find("Zevora") != null) throw new AssertionError("Learned too soon");
      type("ora");
      click("Space");
      expect("Keep name", "Zevora ");
    }
    reset(TYPE_CLASS_TEXT);
    type("zev");
    if (find("Zevora") == null) throw new AssertionError("Missing completion");
    click("Zevora");
    expect("Complete word", "Zevora ");
    reset(TYPE_CLASS_TEXT);
    type("zevora");
    click("Space");
    expect("Use learned capitalization", "Zevora ");
    reset(TYPE_CLASS_TEXT);
    type("zeovra");
    click("Space");
    expect("Personal typo", "Zevora ");
    reset(TYPE_CLASS_TEXT);
    sendPath(
        new int[][] {
          {147, 1280}, {184, 1055}, {357, 1280}, {603, 1055}, {252, 1055}, {78, 1167}, {78, 1167}
        },
        false);
    expect("Personal swipe", "Zevora ");
    runOnMainSync(
        () ->
            fields.field.setImeOptions(
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING));
    reset(TYPE_CLASS_TEXT);
    type("zev");
    if (find("Zevora") != null) throw new AssertionError("Private field exposed personal word");
    runOnMainSync(() -> fields.field.setImeOptions(0));
    personalToggle();
    reset(TYPE_CLASS_TEXT);
    type("zev");
    if (find("Zevora") != null) throw new AssertionError("Disabled word");
    personalToggle();
    reset(TYPE_CLASS_TEXT);
    type("zev");
    if (find("Zevora") == null) throw new AssertionError("Resume personal dictionary");
    click("Typing settings");
    click("Clear personal dictionary");
    click("Tap again to clear");
    click("Done");
    reset(TYPE_CLASS_TEXT);
    type("zev");
    if (find("Zevora") != null) throw new AssertionError("Clear personal dictionary");
    personalToggle();
  }

  private void testEditing() {
    reset(TYPE_CLASS_TEXT);
    type("so");
    click("Space");
    click("i");
    click("Space");
    expect("Pronoun on space", "so I ");
    click("Delete");
    expect("Undo pronoun", "so i");
    reset(TYPE_CLASS_TEXT);
    click("i");
    click(".");
    expect("Pronoun punctuation", "I.");
    reset(TYPE_CLASS_TEXT);
    click("i");
    gesture(false);
    expect("Pronoun before swipe", "I home ");
    reset(TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
    click("i");
    click("Enter");
    expect("Pronoun before newline", "I\n");
    reset(TYPE_CLASS_TEXT);
    click("x");
    click("Delete");
    type("hi");
    expect("Restore initial capital", "Hi");
    click(".");
    click("Space");
    type("ab");
    click("Delete");
    click("Delete");
    type("go");
    expect("Restore sentence capital", "Hi. Go");
    click("Delete");
    click("o");
    expect("No capital mid-word", "Hi. Go");
    click("Space");
    click("x");
    click("Delete");
    type("on");
    expect("No capital mid-sentence", "Hi. Go on");
    reset(TYPE_CLASS_TEXT);
    click("x");
    click("Delete");
    click("Shift");
    click("h");
    expect("Manual lowercase override", "h");
  }

  private void testLearning() {
    reset(TYPE_CLASS_TEXT);
    click("Typing settings");
    if (find("Learn corrections") == null || find("Learn corrections").isChecked())
      throw new AssertionError("Use a fresh emulator with learning off");
    click("Learn corrections");
    click("Done");
    SystemClock.sleep(900);
    reset(TYPE_CLASS_TEXT);
    copy("teh");
    click("Paste");
    click("Space");
    click("Paste");
    click("Space");
    expect("Paste bypasses correction learning", "teh teh ");
    swipeExpect("Baseline swipe", "home");
    String alternative = find("home").getParent().getChild(1).getText().toString();
    if (alternative.isEmpty() || alternative.equals("home"))
      throw new AssertionError("Missing swipe alternative");
    click(alternative);
    expect("First swipe choice", alternative + " ");
    swipeExpect("Single vote does not change swipe", "home");
    click(alternative);
    expect("Second swipe choice", alternative + " ");
    swipeExpect("Learned swipe", alternative);
    click("home");
    expect("Reverse swipe choice", "home ");
    swipeExpect("Previous winner restored", "home");
    click(alternative);
    swipeExpect("Retrain swipe", "home");
    click(alternative);
    swipeExpect("Confirmed swipe", alternative);
    for (int i = 0; i < 2; i++) {
      reset(TYPE_CLASS_TEXT);
      type("teh");
      click("Space");
      expect("Two signals required", "the ");
      click("Delete");
      expect("Undo vote", "teh");
    }
    reset(TYPE_CLASS_TEXT);
    type("teh");
    click("Space");
    expect("Learn original spelling", "teh ");
    runOnMainSync(
        () ->
            fields.field.setImeOptions(
                android.view.inputmethod.EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING));
    swipeExpect("Private swipe", "home");
    for (int i = 0; i < 2; i++) {
      reset(TYPE_CLASS_TEXT);
      type("teh");
      click("Space");
      expect("Skip personalized lookup", "the ");
      type("adn");
      click("Space");
      click("Delete");
      expect("Private undo", "the adn");
    }
    runOnMainSync(() -> fields.field.setImeOptions(0));
    reset(TYPE_CLASS_TEXT);
    type("adn");
    click("Space");
    expect("No private learning", "and ");
    for (int i = 0; i < 2; i++) {
      reset(TYPE_CLASS_TEXT);
      type("keyboars");
      click("keyboard");
      expect("Explicit choice", "keyboard ");
    }
    reset(TYPE_CLASS_TEXT);
    type("keyboars");
    click("Space");
    expect("Learn repeated choice", "keyboard ");
    click("Typing settings");
    click("Learn corrections");
    click("Done");
    reset(TYPE_CLASS_TEXT);
    type("teh");
    click("Space");
    expect("Paused", "the ");
    swipeExpect("Paused swipe", "home");
    click("Typing settings");
    click("Learn corrections");
    click("Done");
    reset(TYPE_CLASS_TEXT);
    type("teh");
    click("Space");
    expect("Resume", "teh ");
    swipeExpect("Resumed swipe", alternative);
    click("Typing settings");
    click("Clear learned choices");
    click("Tap again to clear");
    click("Done");
    reset(TYPE_CLASS_TEXT);
    type("teh");
    click("Space");
    expect("Forget original", "the ");
    swipeExpect("Forget swipe", "home");
    reset(TYPE_CLASS_TEXT);
    type("keyboars");
    click("Space");
    expect("Forget choice", "keyboars ");
    click("Typing settings");
    click("Learn corrections");
    click("Done");
  }

  public void onStart() {
    Bundle b = new Bundle();
    try {
      ui = getUiAutomation();
      AccessibilityServiceInfo info = ui.getServiceInfo();
      info.flags |= AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
      ui.setServiceInfo(info);
      fields =
          (Fields)
              startActivitySync(
                  new Intent(getTargetContext(), Fields.class)
                      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      SystemClock.sleep(800);
      reset(TYPE_CLASS_TEXT);
      SystemClock.sleep(1800);
      testNewEditing();
      testWords();
      reset(TYPE_CLASS_TEXT);
      click("t");
      click("e");
      click("h");
      click("Space");
      expect("Autocorrection", "the ");
      click("Delete");
      expect("Correction undo", "teh");
      click("Space");
      expect("Keep spelling after undo", "teh ");
      reset(TYPE_CLASS_TEXT);
      type("theyre");
      click("Space");
      type("tommorow");
      click(".");
      expect("Contraction and two edits", "they're tomorrow.");
      reset(TYPE_CLASS_TEXT);
      type("inpt");
      click("Space");
      type("keyboars");
      click("Space");
      expect("Preserve brand and ambiguous input", "inpt keyboars ");
      reset(TYPE_CLASS_TEXT);
      click("?123");
      click("@");
      click("ABC");
      type("teh");
      click("Space");
      expect("Preserve handle", "@teh ");
      reset(TYPE_CLASS_TEXT);
      click("h");
      click("e");
      click("l");
      click("o");
      click("hello");
      expect("Suggestion", "hello ");
      reset(TYPE_CLASS_TEXT);
      gesture(true);
      SystemClock.sleep(300);
      expect("Cancelled swipe", "");
      gesture(false);
      expect("Swipe", "home ");
      click(".");
      expect("Swipe punctuation", "home.");
      reset(TYPE_CLASS_TEXT);
      // Cut both corners on the way from H to O to M to E.
      sendPath(
          new int[][] {
            {413, 1195},
            {523, 1118},
            {582, 1091},
            {602, 1112},
            {581, 1245},
            {548, 1278},
            {450, 1223},
            {203, 1088},
            {199, 1080}
          },
          false);
      expect("Rounded swipe", "home ");
      reset(TYPE_CLASS_TEXT);
      type("eybaord");
      click("Space");
      type("eachother");
      click("Space");
      expect("Two errors and joined words", "keyboard each other ");
      click("Delete");
      expect("Undo split", "keyboard eachother");
      for (int variation :
          new int[] {
            TYPE_TEXT_VARIATION_PASSWORD,
            TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            TYPE_TEXT_VARIATION_WEB_PASSWORD,
            TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            TYPE_TEXT_FLAG_NO_SUGGESTIONS
          }) {
        reset(TYPE_CLASS_TEXT | variation);
        click("Shift");
        click("a");
        click("b");
        click("t");
        click("e");
        click("h");
        click("Space");
        expect("Shift and plain input " + variation, "Abteh ");
        if (find("the") != null) throw new AssertionError("Unexpected suggestion");
        gesture(false);
        SystemClock.sleep(180);
        expect("No swipe " + variation, "Abteh ");
      }
      reset(TYPE_CLASS_NUMBER | TYPE_NUMBER_FLAG_DECIMAL);
      click("1");
      click(".");
      click("2");
      expect("Decimal", "1.2");
      reset(TYPE_CLASS_TEXT);
      testEditing();
      testLearning();

      reset(TYPE_CLASS_TEXT);
      copy("Theme test");
      String[] names = {
        "Frutiger Aero",
        "Paper",
        "Nothing",
        "EVA-UI",
        "Frost",
        "Phosphor",
        "Amber",
        "Blueprint",
        "Sakura",
        "Midnight",
        "Monochrome",
        "Solaris",
        "Industrial",
        "Ocean",
        "Bonsai",
        "Vapor",
        "Oxide",
        "EVA-UI Modern",
        "EVA-UI Mono",
        "Gameboy",
        "Auto"
      };
      int[] bg = {
        0xffd9f7ff,
        0xfff6f5ed,
        0xff101010,
        0xff090c0d,
        0xfff0faff,
        0xff050a06,
        0xff140d06,
        0xff082b59,
        0xfffff4f4,
        0xff101022,
        0xff000000,
        0xfffff1cf,
        0xff161616,
        0xff051c29,
        0xffecf0dd,
        0xff190c32,
        0xff241913,
        0xff09090b,
        0xff0a0a0a,
        0xff9bbc0f,
        0xff000000
      };
      for (int i = 0; i < names.length; i++) {
        click("Typing settings");
        click("Theme");
        click(names[i]);
        SystemClock.sleep(650);
        if (find("Space") == null) throw new AssertionError("Picker still open");
        if (find("Paste") == null) throw new AssertionError("Missing Paste in " + names[i]);
        Bitmap screen = ui.takeScreenshot();
        int color = screen.getPixel(3, 1130);

        int lower = screen.getPixel(3, 1350);
        screen.recycle();
        if (i == 0 ? color == lower : color != bg[i])
          throw new AssertionError("Palette " + names[i]);
      }
      b.putString("result", "All field, gesture and 20 theme checks passed");
      finish(-1, b);
    } catch (Throwable t) {
      b.putString("failure", t.toString());
      finish(0, b);
    }
  }
}
