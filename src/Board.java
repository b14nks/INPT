package dev.quietkeys.input;

import static dev.quietkeys.input.Setup.accent;
import static dev.quietkeys.input.Setup.base;
import static dev.quietkeys.input.Setup.controls;
import static dev.quietkeys.input.Setup.dp;
import static dev.quietkeys.input.Setup.ink;
import static dev.quietkeys.input.Setup.label;
import static dev.quietkeys.input.Setup.rounded;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

final class Board extends LinearLayout {
  final Keyboard ime;
  final TextView[] suggestions = new TextView[3];
  final List<TextView> letters = new ArrayList<>();
  final Paint trail = new Paint(Paint.ANTI_ALIAS_FLAG);
  final Path path = new Path();
  static final int MAX_POINTS = 512, REPEAT_DELAY_MS = 400, REPEAT_MS = 62;
  static final float SWIPE_THRESHOLD = .65f;
  final float[] points = new float[MAX_POINTS * 2];
  final int pad, gap;
  int count, height, top;
  boolean settings, tracking, dragging, repeating;
  TextView shift;
  private boolean longSpace;
  private final TapBias bias = new TapBias();

  void resetBias() {
    bias.reset();
  }

  Look look;
  boolean aero;

  Aero surface(int kind) {
    return new Aero(kind, getResources().getDisplayMetrics().density);
  }

  public WindowInsets onApplyWindowInsets(WindowInsets insets) {
    if (android.os.Build.VERSION.SDK_INT >= 35) {
      android.graphics.Insets nav =
          insets.getInsetsIgnoringVisibility(
              WindowInsets.Type.navigationBars() | WindowInsets.Type.displayCutout());
      setPadding(
          pad + nav.left, 0, pad + nav.right, pad + nav.bottom + (nav.bottom > 0 ? dp(ime, 8) : 0));
    }
    return super.onApplyWindowInsets(insets);
  }

  final Runnable repeat =
      new Runnable() {
        public void run() {
          repeating = true;
          ime.key("Delete");
          postDelayed(this, REPEAT_MS);
        }
      };

  Board(Keyboard k) {
    super(k);
    ime = k;
    setOrientation(VERTICAL);
    setBackgroundColor(base(k));
    pad = dp(k, 4);
    gap = dp(k, 2);
    setPadding(pad, 0, pad, pad);
    trail.setStrokeWidth(dp(k, 8));
    trail.setStrokeCap(Paint.Cap.ROUND);
    trail.setStrokeJoin(Paint.Join.ROUND);
    trail.setStyle(Paint.Style.STROKE);
    trail.setColor(accent(k));
    trail.setAlpha(158);
    build();
  }

  TextView button(String title, int size, int fill) {
    TextView v = label(ime, title, size);
    v.setGravity(Gravity.CENTER);
    v.setSingleLine();
    v.setIncludeFontPadding(false);
    v.setFocusable(true);
    v.setClickable(true);
    v.setAccessibilityDelegate(
        new AccessibilityDelegate() {
          public void onInitializeAccessibilityNodeInfo(
              View view, android.view.accessibility.AccessibilityNodeInfo node) {
            super.onInitializeAccessibilityNodeInfo(view, node);
            node.setClassName("android.widget.Button");
          }
        });
    v.setBackground(buttonBackground(fill));
    return v;
  }

  private InsetDrawable buttonBackground(int fill) {
    StateListDrawable bg = new StateListDrawable();
    int radius = look.radius;
    bg.addState(
        new int[] {android.R.attr.state_pressed},
        aero ? surface(Aero.DOWN) : rounded(look.line, dp(ime, radius)));
    GradientDrawable face = rounded(fill, dp(ime, radius));
    if (fill != 0 && fill != look.accent) {
      face.setStroke(1, look.line);
    }
    bg.addState(
        new int[] {},
        aero && fill != 0
            ? surface(fill == look.accent ? Aero.LIME : fill == look.line ? Aero.BLUE : Aero.GLASS)
            : face);
    return new InsetDrawable(bg, gap, dp(ime, 3), gap, dp(ime, 3));
  }

  LinearLayout row(int h) {
    LinearLayout r = new LinearLayout(ime);
    r.setGravity(Gravity.CENTER);
    addView(r, -1, h);
    return r;
  }

  private ImageButton paste;

  void updatePaste() {
    if (paste == null) return;
    paste.cancelLongPress();
    paste.setVisibility(ime.hasClipboardText() ? VISIBLE : GONE);
  }

  void build() {
    paste = null;
    stop();
    clearSuggestions();
    removeAllViews();
    letters.clear();
    shift = null;
    look = Look.current(ime);
    aero = look.name.equals("Frutiger Aero");
    if (aero && !settings) setBackground(surface(Aero.SKY));
    else setBackgroundColor(look.bg);
    trail.setColor(look.accent);
    trail.setAlpha(158);
    int screen = getResources().getConfiguration().screenHeightDp;
    boolean landscape =
        getResources().getConfiguration().orientation
            == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
    int cap =
        landscape
            ? Math.max(35, Math.min(46, (screen - 172) / 4))
            : Math.max(36, (screen - 150) / 4);
    height = dp(ime, Math.min(ime.prefs.getInt("height", 56), cap));
    top = dp(ime, landscape ? 40 : 48);
    if (android.os.Build.VERSION.SDK_INT >= 30) {
      WindowInsetsController controller = ime.getWindow().getWindow().getInsetsController();
      int light = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
      if (controller != null)
        controller.setSystemBarsAppearance(Color.luminance(look.bg) > .45f ? light : 0, light);
    }
    LinearLayout strip = row(top);
    if (settings) {
      strip.addView(label(ime, ime.getString(R.string.settings), 18), new LayoutParams(0, -1, 1));
    } else {
      for (int i = 0; i < 3; i++) {
        int index = i;
        TextView v = button("", 15, 0);
        suggestions[i] = v;
        v.setEllipsize(android.text.TextUtils.TruncateAt.END);
        v.setOnClickListener(view -> ime.choose(index, v.getText().toString()));
        strip.addView(v, new LayoutParams(0, -1, 1));
      }
      paste = new ImageButton(ime);
      paste.setBackground(buttonBackground(0));
      paste.setPadding(0, 0, 0, 0);
      paste.setImageResource(R.drawable.ic_paste);
      paste.setColorFilter(accent(ime));
      paste.setContentDescription(ime.getString(R.string.paste));
      paste.setOnClickListener(v -> ime.paste());
      paste.setOnLongClickListener(
          v -> {
            ime.clearClipboard();
            return true;
          });
      updatePaste();
      strip.addView(paste, dp(ime, 48), -1);
    }
    TextView gear = button(settings ? ime.getString(R.string.done) : "⚙", settings ? 15 : 23, 0);
    gear.setTextColor(accent(ime));
    gear.setContentDescription(
        settings ? ime.getString(R.string.close) : ime.getString(R.string.settings));
    gear.setOnClickListener(
        v -> {
          settings = !settings;
          build();
          ime.refresh();
        });
    strip.addView(gear, dp(ime, settings ? 64 : 48), -1);
    if (settings) {
      ScrollView scroll = new ScrollView(ime);
      scroll.setPadding(dp(ime, 16), 0, dp(ime, 16), 0);
      LinearLayout options = controls(ime);
      options.addView(
          Look.picker(
              ime,
              () -> {
                settings = false;
                build();
                ime.refresh();
              }),
          0);
      scroll.addView(options);
      addView(scroll, -1, 4 * height);
      return;
    }
    if (!ime.symbols) {
      chars(row(height), Engine.ROWS[0]);
      LinearLayout middle = row(height);
      middle.setWeightSum(10);
      chars(middle, Engine.ROWS[1]);
      LinearLayout end = row(height);
      key(end, "Shift", 1.5f);
      chars(end, Engine.ROWS[2]);
      key(end, "Delete", 1.5f);
    } else {
      chars(row(height), ime.extra ? "~`|•√π÷×{}" : "1234567890");
      chars(row(height), ime.extra ? "£€¥¢^°=<>%" : "@#$%&-+()/");
      LinearLayout end = row(height);
      key(end, "More", 1.5f);
      chars(end, ime.extra ? "[]_©®™…" : "*!?':;\"");
      key(end, "Delete", 1.5f);
    }
    LinearLayout bottom = row(height);
    key(bottom, ime.symbols ? "ABC" : "?123", 1.6f);
    key(bottom, ",", 1.1f);
    key(bottom, "Space", 4.6f);
    key(bottom, ".", 1.1f);
    key(bottom, "Enter", 1.6f);
    labels();
  }

  void chars(LinearLayout row, String text) {
    for (int i = 0; i < text.length(); i++) key(row, text.substring(i, i + 1), 1);
  }

  void key(LinearLayout row, String k, float weight) {
    boolean space = k.equals("Space"),
        enter = k.equals("Enter"),
        del = k.equals("Delete"),
        up = k.equals("Shift");
    boolean special = k.length() > 1 && !space;
    String title =
        space
            ? ime.getString(R.string.space)
            : enter
                ? "↵"
                : del ? "⌫" : up ? "⇧" : k.equals("More") ? (ime.extra ? "123" : "=\\<") : k;
    int fill = enter ? look.accent : special ? look.line : look.panel;
    TextView v = button(title, space ? 13 : enter || up ? 25 : del ? 21 : special ? 15 : 21, fill);
    v.setContentDescription(k);
    v.setTag(k);
    if (enter) v.setTextColor(aero ? 0xff204700 : look.bg);
    if (special && !enter) v.setTypeface(Typeface.DEFAULT);
    if (space) {
      v.setTextColor(look.muted);
      v.setOnLongClickListener(
          view -> {
            longSpace = true;
            ime.getSystemService(android.view.inputmethod.InputMethodManager.class)
                .showInputMethodPicker();
            return true;
          });
    }
    if (up) shift = v;
    if (!ime.symbols && k.length() == 1 && Character.isLetter(k.charAt(0))) letters.add(v);
    v.setOnClickListener(
        view -> {
          if (!del || !repeating) ime.key(k);
          repeating = false;
        });
    if (space || del) v.setOnTouchListener(new EditGesture(space));
    else if (!ime.symbols && k.length() == 1 && Character.isLetter(k.charAt(0))) {
      v.setOnTouchListener(
          (view, e) -> {
            if (e.getActionMasked() != MotionEvent.ACTION_UP
                || !view.isPressed()
                || !ime.adaptive()
                || e.getPointerCount() != 1) return false;
            float offset = e.getX() / view.getWidth() - .5f;
            int step = bias.tap(ime, offset);
            if (step == 0) return false;
            String rowLetters = Engine.ROWS[(int) Engine.Y[k.charAt(0) - 'a']];
            int target = rowLetters.indexOf(k) + step;
            if (target < 0 || target >= rowLetters.length()) return false;
            view.setPressed(false);
            ime.key(rowLetters.substring(target, target + 1));
            return true;
          });
    }
    row.addView(v, new LayoutParams(0, -1, weight));
  }

  private final class EditGesture implements View.OnTouchListener {
    final boolean space;
    float start, y;
    int steps;
    boolean moving, canceled;

    EditGesture(boolean space) {
      this.space = space;
    }

    public boolean onTouch(View v, MotionEvent e) {
      int action = e.getActionMasked();
      if (action == MotionEvent.ACTION_DOWN) {
        longSpace = repeating = moving = canceled = false;
        start = e.getX();
        y = e.getY();
        steps = 0;
        if (!space) postDelayed(repeat, REPEAT_DELAY_MS);
        return false;
      }
      if (action == MotionEvent.ACTION_CANCEL) {
        removeCallbacks(repeat);
        return false;
      }
      float dx = e.getX() - start;
      if (action == MotionEvent.ACTION_UP) removeCallbacks(repeat);
      if (longSpace || repeating || (!space && !ime.assist)) return false;
      if (e.getPointerCount() > 1 || Math.abs(e.getY() - y) > dp(ime, 36)) canceled = true;
      if (canceled || moving || (space ? Math.abs(dx) >= dp(ime, 14) : dx <= -dp(ime, 30))) {
        moving = true;
        v.cancelLongPress();
        v.setPressed(false);
        removeCallbacks(repeat);
        if (!canceled) {
          if (space) {
            int next = (int) (dx / dp(ime, 14));
            if (steps != next) ime.moveCursor(next - steps);
            steps = next;
          } else if (action == MotionEvent.ACTION_UP && dx <= -dp(ime, 30)) ime.deleteWord();
        }
        return true;
      }
      return false;
    }
  }

  void labels() {
    for (TextView v : letters) {
      String s = (String) v.getTag();
      v.setText(ime.caps.letter(s));
    }
    if (shift != null) {
      shift.setText(ime.caps.locked ? "⇪" : ime.caps.shifted ? "▲" : "⇧");
      shift.setTextColor(ime.caps.shifted ? look.accent : look.fg);
    }
  }

  void clearSuggestions() {
    for (TextView v : suggestions)
      if (v != null) {
        v.setText("");
        v.setEnabled(false);
      }
  }

  void suggest(List<String> choices) {
    if (settings) return;
    for (int i = 0; i < 3; i++) {
      TextView v = suggestions[i];
      String word = i < choices.size() ? choices.get(i) : "";
      boolean active = i == (!ime.swiped.isEmpty() ? 0 : 1) && !word.isEmpty();
      v.setText(word);
      v.setEnabled(!word.isEmpty());
      v.setTextColor(active ? accent(ime) : ink(ime));
      v.setTypeface(look.font, active ? Typeface.BOLD : Typeface.NORMAL);
      if (aero && active) {
        v.setTextColor(Color.WHITE);
        v.setShadowLayer(dp(ime, 2), 0, 1, 0xff004573);
      } else v.setShadowLayer(0, 0, 0, 0);
      v.setBackground(
          new InsetDrawable(
              aero && active
                  ? surface(Aero.SELECTED)
                  : rounded(active ? look.panel : 0, dp(ime, look.radius)),
              gap,
              dp(ime, 7),
              gap,
              dp(ime, 7)));
    }
  }

  float x(float px) {
    return 10 * (px - getPaddingLeft()) / (getWidth() - getPaddingLeft() - getPaddingRight());
  }

  float y(float py) {
    return (py - top) / height - .5f;
  }

  void addPoint(float px, float py) {
    // Keep the whole gesture on long swipes, including the final turn.
    if (count == points.length) {
      int next = 2;
      for (int i = 4; i < count; i += 4) {
        points[next++] = points[i];
        points[next++] = points[i + 1];
      }
      Arrays.fill(points, next, count, 0f);
      count = next;
    }
    points[count++] = x(px);
    points[count++] = y(py);
    path.lineTo(px, py);
  }

  public boolean dispatchTouchEvent(MotionEvent e) {
    int action = e.getActionMasked();
    float px = e.getX(), py = e.getY();
    if (action == MotionEvent.ACTION_DOWN) {
      if (!settings && py >= top) ime.buzz();
      float col = x(px), r = y(py);
      tracking =
          !settings
              && ime.swipeEnabled()
              && r >= -.5f
              && r < 2.5f
              && (r < .5f || (r < 1.5f ? col >= .5f && col < 9.5f : col >= 1.5f && col < 8.5f));
      resetTrace();
      if (tracking) {
        path.moveTo(px, py);
        addPoint(px, py);
      }
    }
    if (tracking && action == MotionEvent.ACTION_POINTER_DOWN && !dragging) tracking = false;
    if (tracking && action == MotionEvent.ACTION_MOVE) {
      for (int i = 0; i < e.getHistorySize(); i++)
        addPoint(e.getHistoricalX(i), e.getHistoricalY(i));
      addPoint(px, py);
      if (!dragging && Math.hypot(x(px) - points[0], y(py) - points[1]) > SWIPE_THRESHOLD) {
        dragging = true;
        MotionEvent cancel = MotionEvent.obtain(e);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
      }
    }
    if (dragging) {
      if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
        dragging = tracking = false;
        try {
          if (action == MotionEvent.ACTION_UP) {
            addPoint(px, py);
            ime.swipe(points, count);
          }
        } finally {
          resetTrace();
        }
      }
      invalidate();
      return true;
    }
    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
      tracking = false;
      resetTrace();
    }
    return super.dispatchTouchEvent(e);
  }

  protected void dispatchDraw(Canvas canvas) {
    super.dispatchDraw(canvas);
    if (dragging) canvas.drawPath(path, trail);
  }

  private void resetTrace() {
    Arrays.fill(points, 0, count, 0f);
    count = 0;
    dragging = false;
    path.reset();
  }

  void stop() {
    removeCallbacks(repeat);
    tracking = false;
    resetTrace();
  }

  protected void onDetachedFromWindow() {
    stop();
    super.onDetachedFromWindow();
  }
}
