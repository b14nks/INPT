package dev.quietkeys.input;

import static dev.quietkeys.input.Setup.dp;
import static dev.quietkeys.input.Setup.label;
import static dev.quietkeys.input.Setup.prefs;
import static dev.quietkeys.input.Setup.rounded;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

final class Look {
  final String name;
  final int bg, panel, fg, muted, accent, secondary, line, radius;
  final Typeface font;

  Look(String n, int b, int p, int f, int m, int a, int s, int l, int r) {
    name = n;
    bg = b;
    panel = p;
    fg = f;
    muted = m;
    accent = a;
    secondary = s;
    line = l;
    radius = r;
    font =
        n.matches("EVA.*|Amber|Phosphor|Blueprint|Industrial|Gameboy|Nothing")
            ? Typeface.MONOSPACE
            : n.matches("Sakura|Bonsai|Oxide|Paper") ? Typeface.SERIF : Typeface.DEFAULT;
  }

  private static Look[] palettes;

  private static synchronized Look[] palettes(Context c) {
    if (palettes != null) return palettes;
    android.content.res.TypedArray ids = c.getResources().obtainTypedArray(R.array.palettes);
    try {
      Look[] loaded = new Look[ids.length()];
      for (int i = 0; i < loaded.length; i++) {
        String[] p = c.getResources().getStringArray(ids.getResourceId(i, 0));
        loaded[i] =
            new Look(
                p[0],
                Color.parseColor(p[1]),
                Color.parseColor(p[2]),
                Color.parseColor(p[3]),
                Color.parseColor(p[4]),
                Color.parseColor(p[5]),
                Color.parseColor(p[6]),
                Color.parseColor(p[7]),
                Integer.parseInt(p[8]));
      }
      return palettes = loaded;
    } finally {
      ids.recycle();
    }
  }

  private static final String AUTO = "Auto";

  // Resolve missing or obsolete preferences as Auto without changing saved choices.
  private static Look pinned(Context c) {
    String saved;
    try {
      saved = prefs(c).getString("theme", AUTO);
    } catch (ClassCastException invalidType) {
      return null;
    }
    if (AUTO.equals(saved)) return null;
    for (Look look : palettes(c)) if (look.name.equals(saved)) return look;
    return null;
  }

  static Look current(Context c) {
    Look choice = pinned(c);
    return choice != null ? choice : systemDefault(c);
  }

  private static Look systemDefault(Context c) {
    int mode = c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
    String name = mode == Configuration.UI_MODE_NIGHT_YES ? "Monochrome" : "Paper";
    for (Look look : palettes(c)) if (look.name.equals(name)) return look;
    throw new IllegalStateException("Missing default palette: " + name);
  }

  static LinearLayout picker(Context c, Runnable update) {
    Look choice = pinned(c);
    String selected = choice != null ? choice.name : AUTO;
    Look look = choice != null ? choice : systemDefault(c);
    LinearLayout holder = new LinearLayout(c);
    holder.setOrientation(LinearLayout.VERTICAL);
    TextView button = label(c, "", 15);
    String title =
        c.getString(
            R.string.title,
            selected.equals(AUTO) ? c.getString(R.string.automatic, look.name) : selected);
    button.setText(title + "   ▾");
    button.setTextColor(look.accent);
    button.setGravity(Gravity.CENTER);
    button.setBackground(rounded(look.panel, dp(c, look.radius)));
    holder.addView(button, -1, dp(c, 48));
    LinearLayout grid = new LinearLayout(c);
    grid.setOrientation(LinearLayout.VERTICAL);
    grid.setVisibility(View.GONE);
    holder.addView(grid);
    button.setOnClickListener(
        v -> {
          boolean open = grid.getVisibility() != View.VISIBLE;
          grid.setVisibility(open ? View.VISIBLE : View.GONE);
          button.setText(title + (open ? "   ▴" : "   ▾"));
        });
    LinearLayout row = null;
    Look[] all = palettes(c);
    for (int i = -1; i < all.length; i++) {
      if (i < 0 || i % 2 == 0) {
        row = new LinearLayout(c);
        grid.addView(row, -1, dp(c, 54));
      }
      Look option = i < 0 ? look : all[i];
      String key = i < 0 ? AUTO : option.name;
      TextView t =
          label(
              c,
              (selected.equals(key) ? "✓ " : "")
                  + (i < 0 ? c.getString(R.string.auto_follow) : key),
              14);
      t.setTextColor(option.accent);
      t.setTypeface(option.font, Typeface.BOLD);
      t.setGravity(Gravity.CENTER);
      t.setBackground(rounded(option.bg, dp(c, option.radius)));
      t.setOnClickListener(
          v -> {
            prefs(c).edit().putString("theme", key).apply();
            update.run();
          });
      LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1);
      lp.setMargins(dp(c, 2), dp(c, 3), dp(c, 2), dp(c, 2));
      row.addView(t, lp);
    }
    return holder;
  }
}
