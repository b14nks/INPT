package dev.quietkeys.input;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

public class Setup extends Activity {
  LinearLayout page;
  TextView status;
  Look applied;
  EditText test;

  static SharedPreferences prefs(Context c) {
    return c.getSharedPreferences("typing", 0);
  }

  static int dp(Context c, int n) {
    return Math.round(c.getResources().getDisplayMetrics().density * n);
  }

  static int ink(Context c) {
    return Look.current(c).fg;
  }

  static int base(Context c) {
    return Look.current(c).bg;
  }

  static int accent(Context c) {
    return Look.current(c).accent;
  }

  static GradientDrawable rounded(int color, int radius) {
    GradientDrawable g = new GradientDrawable();
    g.setColor(color);
    g.setCornerRadius(radius);
    return g;
  }

  static TextView label(Context c, String text, int size) {
    TextView t = new TextView(c);
    t.setText(text);
    t.setTextSize(size);
    t.setTextColor(ink(c));
    t.setTypeface(Look.current(c).font);
    t.setGravity(Gravity.CENTER_VERTICAL);
    return t;
  }

  private static void toggle(LinearLayout box, String id, int title, boolean initial) {
    Context c = box.getContext();
    SharedPreferences p = prefs(c);
    Switch s = new Switch(c);
    s.setText(title);
    s.setTextColor(ink(c));
    s.setTextSize(16);
    s.setTypeface(Look.current(c).font);
    s.setThumbTintList(
        new android.content.res.ColorStateList(
            new int[][] {{android.R.attr.state_checked}, {}},
            new int[] {accent(c), Look.current(c).muted}));
    s.setTrackTintList(android.content.res.ColorStateList.valueOf(Look.current(c).line));
    s.setChecked(p.getBoolean(id, initial));
    s.setOnCheckedChangeListener(
        (v, on) -> {
          p.edit().putBoolean(id, on).apply();
          if (!on && "adaptive".equals(id)) {
            c.getSharedPreferences("tap_bias", 0).edit().clear().apply();
            if (c instanceof Keyboard && ((Keyboard) c).board != null)
              ((Keyboard) c).board.resetBias();
          }
          if (on && CorrectionMemory.ENABLED.equals(id)) CorrectionMemory.prepare(c);
          if (PersonalWords.ENABLED.equals(id)) {
            if (on) PersonalWords.prepare(c);
            else PersonalWords.pause();
          }
        });
    box.addView(s, -1, dp(c, 48));
  }

  static LinearLayout controls(Context c) {
    SharedPreferences p = prefs(c);
    LinearLayout box = new LinearLayout(c);
    box.setOrientation(LinearLayout.VERTICAL);
    toggle(box, "swipe", R.string.swipe, true);
    toggle(box, "correct", R.string.correct, true);
    toggle(box, CorrectionMemory.ENABLED, R.string.learning, false);
    toggle(box, PersonalWords.ENABLED, R.string.words, false);
    toggle(box, "adaptive", R.string.adaptive, false);
    toggle(box, "period", R.string.double_space, false);
    toggle(box, "buzz", R.string.buzz, false);
    Button manage = new Button(c);
    manage.setText(R.string.manage);
    manage.setAllCaps(false);
    manage.setTextColor(accent(c));
    manage.setBackground(rounded(Look.current(c).panel, dp(c, Look.current(c).radius)));
    manage.setOnClickListener(
        v -> {
          Intent intent = new Intent(c, DictionaryActivity.class);
          if (!(c instanceof Activity))
            intent.addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_MULTIPLE_TASK
                    | Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
          c.startActivity(intent);
        });
    box.addView(manage, -1, dp(c, 48));
    TextView h = label(c, c.getString(R.string.height, p.getInt("height", 56)), 15);
    box.addView(h, -1, dp(c, 32));
    SeekBar bar = new SeekBar(c);
    bar.setMax(20);
    bar.setProgress(p.getInt("height", 56) - 48);
    bar.setContentDescription(c.getString(R.string.height_label));
    bar.setOnSeekBarChangeListener(
        new SeekBar.OnSeekBarChangeListener() {
          public void onProgressChanged(SeekBar b, int i, boolean user) {
            h.setText(c.getString(R.string.height, 48 + i));
          }

          public void onStartTrackingTouch(SeekBar b) {}

          public void onStopTrackingTouch(SeekBar b) {
            p.edit().putInt("height", 48 + b.getProgress()).apply();
          }
        });
    bar.setThumbTintList(android.content.res.ColorStateList.valueOf(accent(c)));
    bar.setProgressTintList(android.content.res.ColorStateList.valueOf(accent(c)));
    box.addView(bar, -1, dp(c, 42));
    box.addView(label(c, c.getString(R.string.gestures), 14), -1, -2);
    TextView info = label(c, c.getString(R.string.learn_info), 14);
    info.setPadding(0, dp(c, 10), 0, dp(c, 8));
    box.addView(info, -1, -2);
    clearButton(c, box, R.string.clear_learning, () -> CorrectionMemory.clear(c));
    TextView details = label(c, c.getString(R.string.words_info), 14);
    details.setPadding(0, dp(c, 12), 0, dp(c, 8));
    box.addView(details, -1, -2);
    clearButton(c, box, R.string.clear_words, () -> PersonalWords.clear(c));
    return box;
  }

  private static void clearButton(Context c, LinearLayout box, int title, Runnable action) {
    Button clear = new Button(c);
    clear.setText(title);
    clear.setAllCaps(false);
    clear.setTextColor(accent(c));
    clear.setBackground(rounded(Look.current(c).panel, dp(c, Look.current(c).radius)));
    Runnable cancel =
        () -> {
          clear.setTag(null);
          clear.setText(title);
        };
    clear.setOnClickListener(
        v -> {
          clear.removeCallbacks(cancel);
          if (clear.getTag() == null) {
            clear.setTag(Boolean.TRUE);
            clear.setText(R.string.confirm_clear);
            clear.postDelayed(cancel, 3500);
          } else {
            action.run();
            cancel.run();
          }
        });
    box.addView(clear, -1, dp(c, 48));
  }

  void action(String title, Runnable task) {
    Button b = new Button(this);
    b.setAllCaps(false);
    b.setText(title);
    b.setTextColor(accent(this));
    b.setTextSize(16);
    Look l = Look.current(this);
    b.setTypeface(l.font);
    b.setBackground(rounded(l.panel, dp(this, l.radius)));
    b.setOnClickListener(v -> task.run());
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(this, 50));
    lp.bottomMargin = dp(this, 12);
    page.addView(b, lp);
  }

  public void onCreate(Bundle state) {
    Look look = applied = Look.current(this);
    boolean light = android.graphics.Color.luminance(look.bg) > .45f;
    if (!light) setTheme(android.R.style.Theme_Material_NoActionBar);
    super.onCreate(state);
    getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(look.bg));
    ScrollView scroll = new ScrollView(this);
    scroll.setBackgroundColor(base(this));
    page = new LinearLayout(this);
    page.setOrientation(LinearLayout.VERTICAL);
    int pad = dp(this, 22);
    page.setPadding(pad, pad, pad, pad);
    scroll.addView(page);
    if (android.os.Build.VERSION.SDK_INT >= 35)
      scroll.setOnApplyWindowInsetsListener(
          (v, in) -> {
            android.graphics.Insets edges =
                in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(edges.left, edges.top, edges.right, edges.bottom);
            return in;
          });
    setContentView(scroll);
    if (android.os.Build.VERSION.SDK_INT >= 30) {
      int flags =
          WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
              | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
      getWindow().getInsetsController().setSystemBarsAppearance(light ? flags : 0, flags);
    } else if (light)
      getWindow()
          .getDecorView()
          .setSystemUiVisibility(
              View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    page.addView(label(this, getString(R.string.name), 31));
    status = label(this, "", 16);
    page.addView(status, -1, dp(this, 60));
    action(
        getString(R.string.enable),
        () -> startActivity(new Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)));
    action(
        getString(R.string.choose),
        () -> getSystemService(InputMethodManager.class).showInputMethodPicker());
    test = new EditText(this);
    test.setHint(getString(R.string.hint));
    test.setHintTextColor(accent(this));
    test.setTextColor(ink(this));
    if (getLastNonConfigurationInstance() instanceof String) {
      test.setText((String) getLastNonConfigurationInstance());
      test.setSelection(test.length());
    }
    test.setMaxLines(3);
    page.addView(test, -1, dp(this, 68));
    test.setTypeface(look.font);
    test.setBackgroundTintList(android.content.res.ColorStateList.valueOf(look.accent));
    page.addView(label(this, getString(R.string.language), 14), -1, dp(this, 40));
    options = new LinearLayout(this);
    options.setOrientation(LinearLayout.VERTICAL);
    page.addView(options);
    page.addView(label(this, getString(R.string.privacy), 14), -1, dp(this, 80));
    action(
        getString(R.string.credits),
        () -> {
          try (java.io.InputStream in = getAssets().open("LICENSE.txt")) {
            String license = new java.util.Scanner(in, "UTF-8").useDelimiter("\\A").next();
            new android.app.AlertDialog.Builder(this)
                .setTitle(getString(R.string.dictionary))
                .setMessage("github.com/wolfgarbe/SymSpell" + (char) 10 + license)
                .setPositiveButton(android.R.string.ok, null)
                .show();
          } catch (java.io.IOException | java.util.NoSuchElementException failure) {
            Toast.makeText(this, R.string.dictionary_error, Toast.LENGTH_LONG).show();
          }
        });
  }

  public Object onRetainNonConfigurationInstance() {
    return test.getText().toString();
  }

  LinearLayout options;

  void updateOptions() {
    options.removeAllViews();
    options.addView(Look.picker(this, this::updateOptions));
    options.addView(controls(this));
  }

  final SharedPreferences.OnSharedPreferenceChangeListener sync =
      (p, key) -> {
        if ("theme".equals(key) && applied != Look.current(this)) {
          options.post(this::recreate);
          return;
        }
        options.post(this::updateOptions);
      };

  protected void onPause() {
    prefs(this).unregisterOnSharedPreferenceChangeListener(sync);
    super.onPause();
  }

  protected void onResume() {
    super.onResume();
    if (applied != Look.current(this)) {
      recreate();
      return;
    }
    updateOptions();
    prefs(this).registerOnSharedPreferenceChangeListener(sync);
    String current =
        Settings.Secure.getString(getContentResolver(), Settings.Secure.DEFAULT_INPUT_METHOD);
    boolean enabled = false;
    for (android.view.inputmethod.InputMethodInfo info :
        getSystemService(InputMethodManager.class).getEnabledInputMethodList())
      if (info.getPackageName().equals(getPackageName())) enabled = true;
    status.setText(
        current != null && current.startsWith(getPackageName() + "/")
            ? getString(R.string.selected)
            : enabled ? getString(R.string.enabled) : getString(R.string.disabled));
  }
}
