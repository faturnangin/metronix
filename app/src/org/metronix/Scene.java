package org.metronix;
import android.content.Context;
import android.graphics.*;
import android.view.View;

/** The picture on the start page: a calm morning in flat colours, drawn at the size of the screen. */
final class Scene extends View {
    private static final int LINE = 0xff34506b; private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path s = new Path(); private float k;
    Scene(Context c) { super(c); setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO); }
    private void fill(Canvas c, int color) { p.setShader(null); p.setStyle(Paint.Style.FILL); p.setColor(color); c.drawPath(s, p); }
    private void line(Canvas c, float width) { p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(width * k); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeJoin(Paint.Join.ROUND); p.setColor(LINE); c.drawPath(s, p); }
    /** One flat cloud: three round tops on a straight foot. */
    private void cloud(Canvas c, float x, float y, float r, int color) { s.reset(); s.addCircle(x, y, r * .62f, Path.Direction.CW); s.addCircle(x + r * .9f, y - r * .34f, r * .86f, Path.Direction.CW); s.addCircle(x + r * 1.9f, y, r * .6f, Path.Direction.CW); s.addRect(x - r * .62f, y, x + r * 2.5f, y + r, Path.Direction.CW); c.save(); c.clipRect(x - r * 2, y - r * 2, x + r * 4, y + r * .42f); fill(c, color); c.restore(); }
    @Override protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight(), sea = h * .66f; k = h / 260;
        p.setStyle(Paint.Style.FILL); p.setShader(new LinearGradient(0, 0, 0, sea, 0xff9ed8f2, 0xfffdf1e4, Shader.TileMode.CLAMP)); c.drawRect(0, 0, w, h, p);
        p.setShader(null); p.setColor(0xfff58a78); c.drawCircle(w * .27f, h * .46f, 25 * k, p);
        cloud(c, w * .07f, h * .56f, 24 * k, 0xffffffff); cloud(c, w * .79f, h * .42f, 21 * k, 0xccffffff);
        // The mountain, its snow, and the shadow on its far side
        float x = w * .58f, top = h * .27f, half = 150 * k; Path hill = new Path(); hill.moveTo(x - half, sea); hill.quadTo(x - half * .38f, sea - 28 * k, x - 15 * k, top); hill.quadTo(x, top + 5 * k, x + 15 * k, top); hill.quadTo(x + half * .38f, sea - 28 * k, x + half, sea); hill.close();
        s.set(hill); fill(c, 0xff7fa9cc); c.save(); c.clipPath(hill);
        s.reset(); s.moveTo(x + 4 * k, top); s.lineTo(x + 20 * k, h * .5f); s.lineTo(x + 8 * k, sea); s.lineTo(x + half, sea); s.lineTo(x + half, top); s.close(); fill(c, 0xff6f99be);
        s.reset(); s.moveTo(x - 60 * k, top - 5 * k); s.lineTo(x - 34 * k, top + 34 * k); s.lineTo(x - 17 * k, top + 22 * k); s.lineTo(x - 6 * k, top + 41 * k); s.lineTo(x + 9 * k, top + 24 * k); s.lineTo(x + 20 * k, top + 37 * k); s.lineTo(x + 60 * k, top - 5 * k); s.close(); fill(c, 0xffffffff); c.restore();
        // The sea
        s.reset(); s.addRect(0, sea, w, h, Path.Direction.CW); fill(c, 0xff67bfd3); p.setColor(0x80ffffff); p.setStyle(Paint.Style.STROKE); p.setStrokeCap(Paint.Cap.ROUND); p.setStrokeWidth(1.6f * k);
        for (float[] a : new float[][] { { .12f, 9, 34 }, { .36f, 18, 52 }, { .7f, 10, 60 }, { .52f, 26, 26 } }) c.drawLine(w * a[0], sea + a[1] * k, w * a[0] + a[2] * k, sea + a[1] * k, p);
        // The near hill, in two greens
        s.reset(); s.moveTo(0, h * .84f); s.cubicTo(w * .3f, h * .72f, w * .5f, h * .97f, w, h * .8f); s.lineTo(w, h); s.lineTo(0, h); s.close(); fill(c, 0xff7fcfa4); s.reset(); s.moveTo(0, h * .93f); s.cubicTo(w * .35f, h * .84f, w * .6f, h * 1.03f, w, h * .9f); s.lineTo(w, h); s.lineTo(0, h); s.close(); fill(c, 0xff63bd92);
        // A cat looking at the mountain
        c.save(); c.translate(w * .21f, h * .81f); Path cat = new Path(); cat.moveTo(-12 * k, 0); cat.cubicTo(-15 * k, -17 * k, -9 * k, -25 * k, -8 * k, -30 * k); cat.cubicTo(-12 * k, -36 * k, -11 * k, -42 * k, -9 * k, -49 * k); cat.lineTo(-3 * k, -44 * k); cat.lineTo(4 * k, -44 * k); cat.lineTo(10 * k, -49 * k); cat.cubicTo(12 * k, -42 * k, 13 * k, -36 * k, 8 * k, -30 * k); cat.cubicTo(11 * k, -23 * k, 15 * k, -14 * k, 13 * k, 0); cat.close();
        s.reset(); s.moveTo(-10 * k, -4 * k); s.cubicTo(-27 * k, 4 * k, -30 * k, -12 * k, -22 * k, -18 * k); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(6.5f * k); p.setColor(LINE); c.drawPath(s, p); p.setStrokeWidth(4 * k); p.setColor(0xfffffaf2); c.drawPath(s, p);
        s.set(cat); fill(c, 0xfffffaf2); c.save(); c.clipPath(cat); s.reset(); s.addOval(2 * k, -52 * k, 20 * k, -34 * k, Path.Direction.CW); s.addOval(3 * k, -20 * k, 22 * k, 6 * k, Path.Direction.CW); fill(c, 0xfff3b27a); c.restore(); s.set(cat); line(c, 1.3f); c.restore();
        // Where the picture ends, the page begins
        s.reset(); s.moveTo(0, h + 2); s.lineTo(0, h - 9 * k); s.quadTo(w / 2, h + 7 * k, w, h - 9 * k); s.lineTo(w, h + 2); s.close(); fill(c, Start.BACK);
    }
}
