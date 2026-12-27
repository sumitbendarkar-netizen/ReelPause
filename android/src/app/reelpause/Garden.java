package app.reelpause;

import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Random;

/** A native illustration. Additional leaves and flowers reflect today's focus minutes. */
final class Garden extends View {
  final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  int minutes;
  boolean breathing;
  long start;

  Garden(Context c, int mins) {
    super(c);
    minutes = mins;
    setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
  }

  void color(int c) {
    paint.setColor(c);
    paint.setStyle(Paint.Style.FILL);
  }

  void oval(Canvas c, float x, float y, float w, float h, int col) {
    color(col);
    c.drawOval(x - w, y - h, x + w, y + h, paint);
  }

  void leaf(Canvas c, float x, float y, float size, float angle, int col) {
    c.save();
    c.translate(x, y);
    c.rotate(angle);
    color(col);
    Path p = new Path();
    p.moveTo(0, 0);
    p.quadTo(-size * .6f, -size * .6f, 0, -size);
    p.quadTo(size * .6f, -size * .6f, 0, 0);
    c.drawPath(p, paint);
    c.restore();
  }

  @Override
  public void onDraw(Canvas c) {
    if (breathing) {
      float f = ((System.currentTimeMillis() - start) % 10000) / 10000f;
      float a = (f < .4f ? f / .4f : (1 - f) / .6f), r = getHeight() * (.24f + .17f * a);
      for (int i = 3; i >= 0; i--)
        oval(
            c,
            getWidth() / 2f,
            getHeight() / 2f,
            r + i * 6,
            r + i * 6,
            i == 0 ? 0xff96d7ac : 0x2450b787);
      postInvalidateDelayed(40);
      return;
    }
    c.scale(getWidth() / 344f, getHeight() / 170f);
    Path clip = new Path();
    clip.addRoundRect(0, 0, 344, 170, 21, 21, Path.Direction.CW);
    c.clipPath(clip);
    paint.setShader(
        new LinearGradient(0, 0, 340, 150, 0xffe7f4da, 0xff9cd5bc, Shader.TileMode.CLAMP));
    c.drawRect(0, 0, 344, 170, paint);
    paint.setShader(null);
    oval(c, 285, 52, 31, 31, 0xffffedb0);
    oval(c, 247, 54, 30, 3, 0xcafffae0);
    oval(c, 244, 51, 10, 5, 0xbffffbe4);
    oval(c, 351, 153, 177, 76, 0xff89baa1);
    oval(c, 350, 178, 151, 82, 0xff4c9378);
    oval(c, 258, 180, 136, 48, 0xff26715b);
    oval(c, 332, 184, 95, 43, 0xff145441);
    oval(c, 257, 143, 33, 4, 0x46223a26);
    float size = Math.min(1, minutes / 120f);
    float top = 91 - 35 * size;
    color(0xff285a40);
    paint.setStrokeWidth(5);
    paint.setStrokeCap(Paint.Cap.ROUND);
    c.drawLine(257, 143, 257, top, paint);
    for (int i = 0; i < 4; i++) {
      float y = 123 - i * 11;
      c.drawLine(257, y, 257 + (i % 2 == 0 ? -19 : 19), y - 21, paint);
    }
    Random rand = new Random(77);
    for (int i = 0; i < 12 + (int) (size * 26); i++) {
      float x = 258 + rand.nextFloat() * 62 - 31, y = top + rand.nextFloat() * 32 - 15;
      int tone = new int[] {0xff277056, 0xff328461, 0xff62a95e, 0xffa8d66f}[i % 4];
      oval(c, x, y, 16 + size * 3, 14 + size * 2, tone);
    }
    rand = new Random(114);
    for (int i = 0; i < Math.min(15, minutes / 8); i++) {
      float x = 229 + rand.nextFloat() * 55, y = top + rand.nextFloat() * 38 - 19;
      for (int j = 0; j < 5; j++) leaf(c, x, y, 6, j * 72, 0xffffc984);
      oval(c, x, y, 2, 2, 0xfffff6cc);
    }
    for (int i = 0; i < 15; i++)
      leaf(c, 155 + i * 14, 167, 8 + rand.nextFloat() * 18, rand.nextFloat() * 65 - 35, 0xff6eaa65);
  }
}
