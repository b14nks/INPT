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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import javax.crypto.KeyGenerator;
import javax.crypto.Mac;
import javax.crypto.SecretKey;

/** Exact feedback only. Persist a keyed identifier and a two-vote decision, never the text. */
final class CorrectionMemory {
  static final String ENABLED = "learning";
  private static final String ALIAS = "inpt.corrections.v1";
  private static final String STORE = "correction_votes";
  private static final int MAX_RULES = 256;
  private static final int CONFIRMED = 4;
  private static volatile SecretKey key;
  private static boolean loading;

  private static SharedPreferences votes(Context context) {
    return context.getSharedPreferences(STORE, Context.MODE_PRIVATE);
  }

  static synchronized void prepare(Context context) {
    if (key != null || loading) return;
    loading = true;
    Context app = context.getApplicationContext();
    new Thread(
            () -> {
              try {
                KeyStore store = KeyStore.getInstance("AndroidKeyStore");
                store.load(null);
                SecretKey existing = (SecretKey) store.getKey(ALIAS, null);
                if (existing != null) {
                  key = existing;
                  return;
                }
                KeyGenerator generator =
                    KeyGenerator.getInstance(
                        KeyProperties.KEY_ALGORITHM_HMAC_SHA256, "AndroidKeyStore");
                generator.init(
                    new KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_SIGN)
                        .setKeySize(256)
                        .build());
                key = generator.generateKey();
              } catch (GeneralSecurityException | IOException | RuntimeException failure) {
                unavailable(app);
              } finally {
                synchronized (CorrectionMemory.class) {
                  loading = false;
                }
              }
            },
            "INPT preference key")
        .start();
  }

  private static void unavailable(Context context) {
    Context app = context.getApplicationContext();
    new Handler(Looper.getMainLooper())
        .post(
            () -> {
              Setup.prefs(app).edit().putBoolean(ENABLED, false).apply();
              Toast.makeText(app, R.string.learning_error, Toast.LENGTH_LONG).show();
            });
  }

  static void clear(Context context) {
    votes(context).edit().clear().apply();
    Toast.makeText(context, R.string.cleared, Toast.LENGTH_SHORT).show();
  }

  // Include the ordered candidates so dictionary changes cannot silently redirect a choice.
  private static String identifier(Context context, String input, Autocorrect.Result result) {
    if (input.length() < 2 || result.options[0] == null) return null;
    return fingerprint(context, input + "|" + result.options[0] + "|" + result.options[1]);
  }

  private static String fingerprint(Context context, String value) {
    if (!Setup.prefs(context).getBoolean(ENABLED, false)) return null;
    if (key == null) {
      prepare(context);
      return null;
    }
    byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(key);
      return Base64.encodeToString(mac.doFinal(bytes), Base64.NO_WRAP);
    } catch (GeneralSecurityException | RuntimeException failure) {
      unavailable(context);
      return null;
    } finally {
      Arrays.fill(bytes, (byte) 0);
    }
  }

  static String apply(Context context, String input, Autocorrect.Result result) {
    SharedPreferences data = votes(context);
    if (!data.contains("used")) return result.automatic;
    String id = identifier(context, input, result);
    if (id == null) return result.automatic;
    int decision = data.getInt(id, 0) - CONFIRMED;
    if (decision == 0) return input;
    if (decision > 0 && decision <= result.options.length && result.options[decision - 1] != null)
      return result.options[decision - 1];
    return result.automatic;
  }

  static void record(Context context, Engine engine, String typed, String chosen) {
    String input = typed.toLowerCase(Locale.US);
    Autocorrect.Result result = engine.correction(input);
    int choice = chosen.equalsIgnoreCase(typed) ? 0 : -1;
    for (int i = 0; i < result.options.length; i++)
      if (chosen.equalsIgnoreCase(result.options[i])) choice = i + 1;
    // Exclude prefix completions, next-word predictions and swipe alternatives.
    if (choice < 0 || result.options[0] == null) return;
    vote(context, identifier(context, input, result), choice);
  }

  // Keep the original winner fixed. Small path variations can swap the two runners-up.
  static String swipeId(Context context, List<String> candidates) {
    if (candidates.size() < 2) return null;
    return fingerprint(context, "swipe:v1|" + String.join("|", candidates));
  }

  static int preferredSwipe(Context context, String id, int size) {
    if (id == null) return 0;
    int index = votes(context).getInt(id, 0) - CONFIRMED;
    return index > 0 && index < size ? index : 0;
  }

  static void vote(Context context, String id, int choice) {
    if (id == null || choice < 0 || choice >= Engine.MAX_CHOICES) return;
    SharedPreferences data = votes(context);
    int prior = data.getInt(id, -1);
    int next = prior == choice || prior == choice + CONFIRMED ? choice + CONFIRMED : choice;
    if (next == prior) return;
    SharedPreferences.Editor edit = data.edit();
    if (prior == -1) {
      Map<String, ?> entries = data.getAll();
      if (entries.size() > MAX_RULES) {
        String evict = null;
        for (String k : entries.keySet()) {
          if (k.equals("used")) continue;
          evict = k;
          if (data.getInt(k, 0) < CONFIRMED) break;
        }
        if (evict != null) edit.remove(evict);
      }
    }
    edit.putBoolean("used", true).putInt(id, next).apply();
  }
}
