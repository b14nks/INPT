package dev.quietkeys.input;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.widget.Toast;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyStore;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import org.json.JSONException;
import org.json.JSONObject;

// Disk and Keystore operations run serially. The IME reads only immutable snapshots.
final class PersonalWords {
  static final String ENABLED = "personal_words";
  private static final String ALIAS = "inpt.words.v1";
  private static final String DATA = "encrypted";
  static final int LIMIT = 2000;
  private static final ExecutorService worker = Executors.newSingleThreadExecutor();
  private static volatile Map<String, String> active = Collections.emptyMap();
  private static volatile int generation;
  private static SecretKey key;
  private static boolean loaded;
  private static final LinkedHashMap<String, Integer> counts = new LinkedHashMap<>();

  static Map<String, String> words() {
    return active;
  }

  private static SharedPreferences storage(Context c) {
    return c.getSharedPreferences(ALIAS, Context.MODE_PRIVATE);
  }

  static void prepare(Context c) {
    submit(c, null);
  }

  static void record(Context c, String word) {
    if (word.length() < 3
        || word.length() > Engine.MAX_WORD
        || !Engine.letters(word.substring(1))
        || !Engine.letters(word.toLowerCase(Locale.US))) return;
    submit(c, word);
  }

  private static void submit(Context c, String word) {
    submit(c, word, null, null, null);
  }

  // Negative values encode exact manual capitalization. Older positive counts
  // retain their existing format in the same encrypted store.
  private static int manual(String value) {
    int mask = 0;
    for (int i = 0; i < value.length(); i++)
      if (Character.isUpperCase(value.charAt(i))) mask |= 1 << i;
    return ~mask;
  }

  private static String display(String word, int value) {
    if (value < 0) {
      char[] letters = word.toCharArray();
      for (int i = 0; i < letters.length; i++)
        if (((~value) & (1 << i)) != 0) letters[i] = Character.toUpperCase(letters[i]);
      return new String(letters);
    }
    int total = value & 15;
    if (total < 3) return null;
    return 2 * (value >> 4) > total ? Capitalization.casing("A", word) : word;
  }

  private static boolean room() {
    if (counts.size() < LIMIT) return true;
    String victim = null;
    int min = 3;
    for (Map.Entry<String, Integer> e : counts.entrySet()) {
      int n = e.getValue() & 15;
      if (e.getValue() >= 0 && n < min) {
        victim = e.getKey();
        min = n;
      }
    }
    if (victim == null) return false;
    counts.remove(victim);
    return true;
  }

  interface Callback {
    void result(Map<String, String> words, int error);
  }

  static void manage(Context c, String old, String value, Callback callback) {
    submit(c, null, old, value, callback);
  }

  private static void submit(Context c, String word, String old, String value, Callback callback) {
    Context app = c.getApplicationContext();
    int epoch = generation;
    worker.execute(
        () -> {
          if (epoch != generation) return;
          boolean enabled = Setup.prefs(app).getBoolean(ENABLED, false);
          if (callback == null && !enabled) return;
          try {
            boolean changed = !loaded || callback != null;
            int error = 0;
            if (!loaded) load(app);
            if (callback != null && (old != null || value != null)) {
              String from = old == null ? null : old.toLowerCase(Locale.US);
              String to = value == null ? null : value.toLowerCase(Locale.US);
              if (to != null && !value.matches("[a-zA-Z]{2,22}")) error = R.string.invalid_word;
              else if (to != null
                  && !to.equals(from)
                  && counts.containsKey(to)
                  && display(to, counts.get(to)) != null) error = R.string.duplicate_word;
              else if (from == null && !counts.containsKey(to) && !room())
                error = R.string.dictionary_full;
              else {
                if (from != null) counts.remove(from);
                if (to != null) counts.put(to, manual(value));
                save(app);
              }
            }
            if (word != null) {
              String w = word.toLowerCase(Locale.US);
              int previous = counts.getOrDefault(w, 0);
              // Low nibble counts uses, high nibble counts initial capitals.
              if (previous < 0 || (previous & 15) >= 9) return;
              if (previous == 0 && !room()) return;
              int next = previous + 1 + (Character.isUpperCase(word.charAt(0)) ? 16 : 0);
              counts.put(w, next);
              save(app);
              changed = changed || (next & 15) >= 3;
            }
            if (changed) {
              Map<String, String> snapshot = new LinkedHashMap<>();
              for (Map.Entry<String, Integer> e : counts.entrySet()) {
                String spelling = display(e.getKey(), e.getValue());
                if (spelling != null) snapshot.put(e.getKey(), spelling);
              }
              synchronized (PersonalWords.class) {
                if (epoch == generation && enabled && !active.equals(snapshot))
                  active = Collections.unmodifiableMap(snapshot);
              }
              if (callback != null) {
                int message = error;
                new Handler(Looper.getMainLooper())
                    .post(
                        () -> {
                          if (epoch == generation) callback.result(snapshot, message);
                        });
              }
              if (!enabled) {
                counts.clear();
                key = null;
                loaded = false;
              }
            }
          } catch (GeneralSecurityException
              | IOException
              | JSONException
              | RuntimeException failure) {
            loaded = false;
            counts.clear();
            new Handler(Looper.getMainLooper())
                .post(
                    () -> {
                      if (epoch != generation) return;
                      active = Collections.emptyMap();
                      if (callback != null) callback.result(active, R.string.words_error);
                      Setup.prefs(app).edit().putBoolean(ENABLED, false).apply();
                      Toast.makeText(app, R.string.words_error, Toast.LENGTH_LONG).show();
                    });
          }
        });
  }

  static synchronized void pause() {
    generation++;
    active = Collections.emptyMap();
    worker.execute(
        () -> {
          counts.clear();
          loaded = false;
          key = null;
        });
  }

  static synchronized void clear(Context c) {
    pause();
    Context app = c.getApplicationContext();
    worker.execute(
        () -> {
          boolean ok = storage(app).edit().clear().commit();
          new Handler(Looper.getMainLooper())
              .post(
                  () ->
                      Toast.makeText(
                              app,
                              ok ? R.string.words_cleared : R.string.words_clear_failed,
                              Toast.LENGTH_SHORT)
                          .show());
        });
  }

  private static void load(Context app)
      throws GeneralSecurityException, IOException, JSONException {
    KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
    ks.load(null);
    key = (SecretKey) ks.getKey(ALIAS, null);
    if (key == null) {
      KeyGenerator gen =
          KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
      gen.init(
          new KeyGenParameterSpec.Builder(
                  ALIAS, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
              .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
              .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
              .setKeySize(256)
              .build());
      key = gen.generateKey();
    }
    counts.clear();
    String stored = storage(app).getString(DATA, null);
    if (stored != null) {
      byte[] blob = Base64.decode(stored, Base64.NO_WRAP);
      Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
      cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(128, blob, 0, 12));
      byte[] plain = cipher.doFinal(blob, 12, blob.length - 12);
      try {
        JSONObject obj = new JSONObject(new String(plain, StandardCharsets.UTF_8));
        java.util.Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
          String w = keys.next();
          counts.put(w, obj.getInt(w));
        }
      } finally {
        Arrays.fill(plain, (byte) 0);
      }
    }
    loaded = true;
  }

  private static void save(Context app) throws GeneralSecurityException, IOException {
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(Cipher.ENCRYPT_MODE, key);
    byte[] plain = new JSONObject(counts).toString().getBytes(StandardCharsets.UTF_8);
    try {
      byte[] encrypted = cipher.doFinal(plain);
      byte[] iv = cipher.getIV();
      if (iv.length != 12) throw new GeneralSecurityException();
      byte[] blob = Arrays.copyOf(iv, iv.length + encrypted.length);
      System.arraycopy(encrypted, 0, blob, iv.length, encrypted.length);
      if (!storage(app)
          .edit()
          .putString(DATA, Base64.encodeToString(blob, Base64.NO_WRAP))
          .commit()) throw new IOException();
    } finally {
      Arrays.fill(plain, (byte) 0);
    }
  }
}
