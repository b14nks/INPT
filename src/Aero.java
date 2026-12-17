package dev.quietkeys.input;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;

/** Glossy surfaces for Frutiger Aero. Shader geometry follows the actual key bounds. */
final class Aero extends Drawable {
  static final int SKY = 0, GLASS = 1, BLUE = 2, LIME = 3, SELECTED = 4, DOWN = 5;
  private static final int[][] COLORS = {
    {0xff9ee6ff, 0xffc7f8ff, 0xff47b9f3, 0xff73dff5, 0xffe4ffc3},
    {0xffffffff, 0xecffffff, 0xddecfcff, 0xd1b5eaff, 0xeef0ffff, 0xff89cfe9},
    {0xffefffff, 0xffbcf3ff, 0xff98e5ff, 0xff57c5f4, 0xff91edff, 0xff39addf},
    {0xfffaffdf, 0xffdfff87, 0xffc0f64c, 0xff86d514, 0xffc6ff46, 0xff68b915},
    {0xffb4f6ff, 0xff49bced, 0xff1989c4, 0xff0063a8, 0xff0085c7, 0xff57e4ff},
    {0xff86d5fa, 0xffa7eaff, 0xffb0eeff, 0xff92e6ff, 0xffecffff, 0xffc0eeff}
  };
  private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final RectF face = new RectF();
  private final int kind;
  private final float d;
  private Shader fill, glow;

  Aero(int kind, float density) {
    this.kind = kind;
    d = density;
  }

  protected void onBoundsChange(Rect b) {
    if (b.isEmpty()) return;
    if (kind == SKY) {
      fill =
          new LinearGradient(
              0,
              0,
              b.width() * .12f,
              b.height(),
              COLORS[SKY],
              new float[] {0, .2f, .54f, .77f, 1},
              Shader.TileMode.CLAMP);
      glow =
          new RadialGradient(
              b.width() * .82f,
              b.height() * .08f,
              b.height() * .31f,
              0xfaffffff,
              0x00ffffff,
              Shader.TileMode.CLAMP);
    } else {
      face.set(b.left + d, b.top + d, b.right - d, b.bottom - d * 1.5f);
      fill =
          new LinearGradient(
              0,
              face.top,
              0,
              face.bottom,
              COLORS[kind],
              new float[] {0, .13f, .43f, .46f, .9f, 1},
              Shader.TileMode.CLAMP);
    }
  }

  private void solid(int color) {
    p.setShader(null);
    p.setColor(color);
    p.setStyle(Paint.Style.FILL);
  }

  private void bubble(Canvas c, float x, float y, float r) {
    solid(0x26ffffff);
    c.drawCircle(x, y, r, p);
    solid(0xbaffffff);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(d * .75f);
    c.drawCircle(x, y, r, p);
    solid(0xeaffffff);
    c.drawCircle(x - r * .32f, y - r * .52f, r * .19f, p);
  }

  private void sky(Canvas c) {
    float w = getBounds().width(), h = getBounds().height();
    solid(Color.WHITE);
    p.setShader(fill);
    c.drawRect(getBounds(), p);
    p.setShader(glow);
    c.drawRect(getBounds(), p);
    solid(0x52ffffff);
    c.drawOval(-w * .55f, -h * .38f, w * .78f, h * .16f, p);
    solid(0x8bffffff);
    c.drawOval(-w * .21f, h * .72f, w * 1.83f, h * 1.3f, p);
    solid(0xffaee94d);
    c.drawOval(-w * .19f, h * .745f, w * 1.84f, h * 1.34f, p);
    solid(0xff80d937);
    c.drawOval(-w * .96f, h * .78f, w * .86f, h * 1.48f, p);
    solid(0x83eaffaa);
    c.drawOval(-w * .77f, h * .89f, w * 1.15f, h * 1.39f, p);
    bubble(c, w * .035f, h * .07f, 7 * d);
    bubble(c, w * .062f, h * .038f, 3 * d);
    bubble(c, w * .82f, h * .09f, 10 * d);
    bubble(c, w * .79f, h * .035f, 4 * d);
    bubble(c, w * .036f, h * .51f, 7 * d);
    bubble(c, w * .963f, h * .445f, 9 * d);
  }

  public void draw(Canvas c) {
    if (fill == null) return;
    if (kind == SKY) {
      sky(c);
      return;
    }
    float r = Math.min(kind == SELECTED ? 18 * d : 10 * d, face.width() / 2);
    solid(0x48005998);
    c.drawRoundRect(
        face.left - d * .5f, face.top + d, face.right + d * .5f, face.bottom + 1.4f * d, r, r, p);
    solid(Color.WHITE);
    p.setShader(fill);
    c.drawRoundRect(face, r, r, p);
    solid(0xdfffffff);
    p.setStyle(Paint.Style.STROKE);
    p.setStrokeWidth(d);
    c.drawRoundRect(face, r, r, p);
    solid(0x9bffffff);
    c.drawRoundRect(
        face.left + 4 * d, face.top + 2 * d, face.right - 4 * d, face.top + 3 * d, d, d, p);
  }

  public void setAlpha(int alpha) {
    p.setAlpha(alpha);
  }

  public void setColorFilter(ColorFilter filter) {
    p.setColorFilter(filter);
  }

  public int getOpacity() {
    return PixelFormat.TRANSLUCENT;
  }
}
