package dev.quietkeys.input;

import android.os.Build;
import android.text.TextUtils;
import android.view.inputmethod.ExtractedText;
import android.view.inputmethod.ExtractedTextRequest;
import android.view.inputmethod.InputConnection;
import android.view.inputmethod.SurroundingText;

/**
 * Only used for fields that permit assistance. Never delete a word before committing its
 * replacement.
 */
final class Editor {
  static String lastWord(String left) {
    int i = left.length();
    while (i > 0 && (left.charAt(i - 1) == ' ' || left.charAt(i - 1) == '\t')) i--;
    while (i > 0 && !Character.isWhitespace(left.charAt(i - 1))) i--;
    // Don't cut a long token in half or cross a newline.
    if (i == 0 && left.length() == 128) return "";
    return left.substring(i);
  }

  static boolean matches(InputConnection ic, String suffix) {
    if (suffix.isEmpty() || !TextUtils.isEmpty(ic.getSelectedText(0))) return false;
    CharSequence before = ic.getTextBeforeCursor(suffix.length(), 0);
    return before != null && suffix.contentEquals(before);
  }

  private static int wordEnd(InputConnection ic, String old) {
    if (Build.VERSION.SDK_INT >= 31) {
      SurroundingText s = ic.getSurroundingText(old.length(), 0, 0);
      if (s == null || s.getOffset() < 0 || s.getSelectionStart() != s.getSelectionEnd()) return -1;
      return checkedEnd(s.getText(), s.getSelectionEnd(), s.getOffset(), old);
    }
    ExtractedTextRequest req = new ExtractedTextRequest();
    req.hintMaxChars = old.length() + 1;
    req.hintMaxLines = 1;
    ExtractedText e = ic.getExtractedText(req, 0);
    if (e == null || e.selectionStart != e.selectionEnd) return -1;
    return checkedEnd(e.text, e.selectionEnd, e.startOffset, old);
  }

  private static int checkedEnd(CharSequence content, int cursor, int offset, String old) {
    if (content == null || offset < 0 || cursor < old.length() || cursor > content.length())
      return -1;
    return old.contentEquals(content.subSequence(cursor - old.length(), cursor))
        ? offset + cursor
        : -1;
  }

  static boolean replace(InputConnection ic, String old, String text) {
    if (old.isEmpty()) return false;
    ic.beginBatchEdit();
    try {
      int end = wordEnd(ic, old);
      if (end < old.length()) return false;
      int start = end - old.length();
      if (Build.VERSION.SDK_INT >= 34) return ic.replaceText(start, end, text, 1, null);
      if (!ic.setComposingRegion(start, end)) return false;
      try {
        return ic.commitText(text, 1);
      } finally {
        ic.finishComposingText();
      }
    } finally {
      ic.endBatchEdit();
    }
  }
}
