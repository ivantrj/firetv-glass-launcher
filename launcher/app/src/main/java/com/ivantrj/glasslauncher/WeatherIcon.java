package com.ivantrj.glasslauncher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** Thin line-drawn weather glyphs, drawn in code so they stay crisp and match Outfit's weight. */
public class WeatherIcon extends View {

    enum Kind { SUN, MOON, PARTLY_DAY, PARTLY_NIGHT, CLOUD, FOG, RAIN, SNOW, THUNDER }

    private final Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint knock = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF oval = new RectF();
    private Kind kind = Kind.SUN;

    public WeatherIcon(Context context, AttributeSet attrs) {
        super(context, attrs);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeCap(Paint.Cap.ROUND);
        line.setStrokeJoin(Paint.Join.ROUND);
        line.setColor(0xF2FFFFFF);
        fill.setColor(0xF2FFFFFF);
        knock.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.CLEAR));
        // Own layer, so the cut-out behind a cloud reveals the wallpaper rather than the window
        setLayerType(LAYER_TYPE_HARDWARE, null);
    }

    void setKind(Kind k) {
        if (k != kind) {
            kind = k;
            invalidate();
        }
    }

    @Override
    protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 24f; // draw on a 24-unit grid
        line.setStrokeWidth(1.5f * s);
        c.save();
        c.translate((getWidth() - 24 * s) / 2f, (getHeight() - 24 * s) / 2f);
        switch (kind) {
            case SUN: sun(c, s, 12, 12, 4.2f, true); break;
            case MOON: moon(c, s, 12, 12, 7f); break;
            case PARTLY_DAY: sun(c, s, 8.5f, 8.5f, 3.2f, true); cloud(c, s, 1.5f, 2.5f); break;
            case PARTLY_NIGHT: moon(c, s, 8.5f, 8f, 5f); cloud(c, s, 1.5f, 2.5f); break;
            case CLOUD: cloud(c, s, 0, 0); break;
            case FOG:
                cloud(c, s, 0, -3);
                c.drawLine(4 * s, 19 * s, 20 * s, 19 * s, line);
                c.drawLine(6 * s, 22 * s, 18 * s, 22 * s, line);
                break;
            case RAIN:
                cloud(c, s, 0, -3);
                for (int i = 0; i < 3; i++) c.drawLine((8 + 4 * i) * s, 18 * s, (7 + 4 * i) * s, 21.5f * s, line);
                break;
            case SNOW:
                cloud(c, s, 0, -3);
                for (int i = 0; i < 3; i++) c.drawCircle((8 + 4 * i) * s, (i == 1 ? 21 : 19.5f) * s, 1.1f * s, fill);
                break;
            case THUNDER:
                cloud(c, s, 0, -3);
                path.reset();
                path.moveTo(13 * s, 16 * s);
                path.lineTo(10.5f * s, 19.5f * s);
                path.lineTo(13.5f * s, 19.5f * s);
                path.lineTo(11 * s, 23 * s);
                c.drawPath(path, line);
                break;
        }
        c.restore();
    }

    private void sun(Canvas c, float s, float cx, float cy, float r, boolean rays) {
        c.drawCircle(cx * s, cy * s, r * s, line);
        if (!rays) return;
        for (int i = 0; i < 8; i++) {
            double a = Math.PI / 4 * i;
            float x0 = (float) (cx + Math.cos(a) * (r + 2.2f)), y0 = (float) (cy + Math.sin(a) * (r + 2.2f));
            float x1 = (float) (cx + Math.cos(a) * (r + 4f)), y1 = (float) (cy + Math.sin(a) * (r + 4f));
            c.drawLine(x0 * s, y0 * s, x1 * s, y1 * s, line);
        }
    }

    /** Crescent: an outer arc with a smaller inner arc cut out towards the top right. */
    private void moon(Canvas c, float s, float cx, float cy, float r) {
        path.reset();
        oval.set((cx - r) * s, (cy - r) * s, (cx + r) * s, (cy + r) * s);
        path.arcTo(oval, -40, 280);
        float ir = r * 0.78f, ix = cx + r * 0.45f, iy = cy - r * 0.38f;
        oval.set((ix - ir) * s, (iy - ir) * s, (ix + ir) * s, (iy + ir) * s);
        path.arcTo(oval, 145, -250);
        path.close();
        c.drawPath(path, line);
    }

    /** A cloud outline built from three arcs over a flat base, offset by (dx, dy) units. */
    private void cloud(Canvas c, float s, float dx, float dy) {
        path.reset();
        path.moveTo((6 + dx) * s, (19 + dy) * s);
        oval.set((2 + dx) * s, (11 + dy) * s, (10 + dx) * s, (19 + dy) * s);
        path.arcTo(oval, 90, 160);
        oval.set((6.5f + dx) * s, (6 + dy) * s, (16.5f + dx) * s, (16 + dy) * s);
        path.arcTo(oval, 205, 135);
        oval.set((13 + dx) * s, (10.5f + dy) * s, (21.5f + dx) * s, (19 + dy) * s);
        path.arcTo(oval, 270, 180);
        path.close();
        if (kind == Kind.PARTLY_DAY || kind == Kind.PARTLY_NIGHT) c.drawPath(path, knock); // hide the sun/moon behind it
        c.drawPath(path, line);
    }
}
