package dev.quietkeys.input;

import static dev.quietkeys.input.Setup.*;

import android.app.*;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;

public final class DictionaryActivity extends Activity {
  private final List<String> all = new ArrayList<>(), shown = new ArrayList<>();
  private EditText search;
  private TextView count, empty;
  private BaseAdapter rows;
  private Look theme;

  private int px(int n) {
    return dp(this, n);
  }

  private Button action(int title, Runnable onTap) {
    Button v = new Button(this);
    v.setAllCaps(false);
    v.setText(title);
    v.setTextColor(theme.accent);
    v.setTypeface(theme.font);
    v.setBackground(rounded(theme.panel, px(theme.radius)));
    v.setOnClickListener(ignored -> onTap.run());
    return v;
  }

  private EditText input(int hint) {
    EditText v = new EditText(this);
    v.setHint(hint);
    v.setSingleLine();
    v.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
    v.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING | EditorInfo.IME_ACTION_DONE);
    v.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
    v.setSaveEnabled(false);
    return v;
  }

  public void onCreate(Bundle state) {
    theme = Look.current(this);
    if (android.graphics.Color.luminance(theme.bg) < .45f)
      setTheme(android.R.style.Theme_Material_NoActionBar);
    super.onCreate(state);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    LinearLayout page = new LinearLayout(this);
    page.setOrientation(LinearLayout.VERTICAL);
    page.setBackgroundColor(theme.bg);
    int margin = px(16);
    page.setPadding(margin, margin, margin, margin);
    if (android.os.Build.VERSION.SDK_INT >= 30)
      page.setOnApplyWindowInsetsListener(
          (v, in) -> {
            android.graphics.Insets edge =
                in.getInsets(
                    WindowInsets.Type.systemBars()
                        | WindowInsets.Type.ime()
                        | WindowInsets.Type.displayCutout());
            v.setPadding(
                margin + edge.left, margin + edge.top, margin + edge.right, margin + edge.bottom);
            return in;
          });
    setContentView(page);
    LinearLayout header = new LinearLayout(this);
    header.addView(
        label(this, getString(R.string.manage), 20), new LinearLayout.LayoutParams(0, -1, 1));
    header.addView(action(R.string.done, this::finish), px(72), -1);
    page.addView(header, -1, px(54));
    count = label(this, "", 14);
    page.addView(count, -1, px(40));
    if (!prefs(this).getBoolean(PersonalWords.ENABLED, false))
      page.addView(label(this, getString(R.string.paused_words), 14));
    LinearLayout tools = new LinearLayout(this);
    search = input(R.string.search_words);
    search.setTextColor(theme.fg);
    search.setHintTextColor(theme.muted);
    tools.addView(search, new LinearLayout.LayoutParams(0, -1, 1));
    tools.addView(action(R.string.add_word, () -> edit(null)), px(104), -1);
    page.addView(tools, -1, px(50));
    empty = label(this, "", 16);
    empty.setGravity(Gravity.CENTER);
    page.addView(empty, -1, px(72));
    ListView list = new ListView(this);
    rows =
        new BaseAdapter() {
          public int getCount() {
            return shown.size();
          }

          public String getItem(int i) {
            return shown.get(i);
          }

          public long getItemId(int i) {
            return i;
          }

          public View getView(int i, View old, ViewGroup parent) {
            LinearLayout row = (LinearLayout) old;
            if (row == null) {
              row = new LinearLayout(DictionaryActivity.this);
              row.setPadding(0, px(6), 0, px(6));
              TextView name = label(DictionaryActivity.this, "", 17);
              name.setSingleLine();
              name.setEllipsize(TextUtils.TruncateAt.END);
              row.addView(name, new LinearLayout.LayoutParams(0, px(48), 1));
              row.addView(
                  action(R.string.edit_word, () -> edit(name.getText().toString())),
                  px(65),
                  px(48));
              row.addView(new Space(DictionaryActivity.this), px(8), 1);
              row.addView(
                  action(R.string.forget, () -> forget(name.getText().toString())), px(76), px(48));
            }
            ((TextView) row.getChildAt(0)).setText(getItem(i));
            return row;
          }
        };
    list.setAdapter(rows);
    list.setEmptyView(empty);
    page.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
    search.addTextChangedListener(
        new TextWatcher() {
          public void beforeTextChanged(CharSequence s, int i, int n, int a) {}

          public void onTextChanged(CharSequence s, int i, int b, int n) {}

          public void afterTextChanged(Editable e) {
            filter();
          }
        });
    update(null, null, null);
  }

  private void filter() {
    String query = search.getText().toString().trim().toLowerCase(Locale.US);
    shown.clear();
    for (String word : all) if (word.toLowerCase(Locale.US).contains(query)) shown.add(word);
    empty.setText(all.isEmpty() ? R.string.empty_words : R.string.empty_search);
    rows.notifyDataSetChanged();
  }

  private void update(String old, String value, AlertDialog dialog) {
    PersonalWords.manage(
        this,
        old,
        value,
        (words, error) -> {
          if (isFinishing() || isDestroyed()) return;
          if (error != 0) {
            Toast.makeText(this, error, Toast.LENGTH_SHORT).show();
            return;
          }
          if (dialog != null) dialog.dismiss();
          all.clear();
          all.addAll(words.values());
          Collections.sort(all, String.CASE_INSENSITIVE_ORDER);
          count.setText(getString(R.string.word_count, all.size(), PersonalWords.LIMIT));
          if (all.size() == PersonalWords.LIMIT) count.setText(R.string.dictionary_full);
          if (value != null) search.setText("");
          filter();
        });
  }

  private void edit(String old) {
    EditText field = input(R.string.add_word);
    if (old != null) {
      field.setText(old);
      field.selectAll();
    }
    LinearLayout wrapper = new LinearLayout(this);
    wrapper.setPadding(px(20), 0, px(20), 0);
    wrapper.addView(field, -1, -2);
    AlertDialog d =
        new AlertDialog.Builder(this)
            .setTitle(old == null ? R.string.add_word : R.string.edit_word)
            .setView(wrapper)
            .setPositiveButton(R.string.save_word, null)
            .setNegativeButton(android.R.string.cancel, null)
            .create();
    d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    d.show();
    d.getButton(AlertDialog.BUTTON_POSITIVE)
        .setOnClickListener(v -> update(old, field.getText().toString().trim(), d));
  }

  private void forget(String word) {
    AlertDialog d =
        new AlertDialog.Builder(this)
            .setMessage(getString(R.string.forget_confirm, word))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.forget, (dialog, id) -> update(word, null, null))
            .create();
    d.getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
    d.show();
  }
}
