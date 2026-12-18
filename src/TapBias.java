package dev.quietkeys.input;

import android.content.Context;
import android.content.SharedPreferences;

// Only an aggregate horizontal offset per orientation is saved. Ignore ambiguous edge taps.
final class TapBias {
  private float sum;
  private int count, orientation;

  int tap(Context c, float offset) {
    int mode = c.getResources().getConfiguration().orientation;
    if (mode != orientation) {
      reset();
      orientation = mode;
    }
    SharedPreferences p = c.getSharedPreferences("tap_bias", 0);
    String key = Integer.toString(mode);
    float average = p.getFloat(key, 0f);
    if (Math.abs(offset) <= .36f) {
      sum += offset;
      if (++count == 24) {
        average = .5f * average + .5f * sum / count;
        p.edit().putFloat(key, average).apply();
        reset();
      }
    }
    return adjust(offset, average);
  }

  static int adjust(float offset, float average) {
    if (Math.abs(offset) > .5f || Math.abs(average) < .04f) return 0;
    float relative = offset - Math.max(-.11f, Math.min(.11f, average));
    return relative < -.5f ? -1 : relative > .5f ? 1 : 0;
  }

  void reset() {
    sum = 0;
    count = 0;
  }
}
