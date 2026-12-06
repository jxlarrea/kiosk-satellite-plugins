// SPDX-License-Identifier: Apache-2.0
package example.livecards;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import java.util.Map;
import java.util.Random;
import me.jxl.kiosk.plugins.CardRenderer;
import me.jxl.kiosk.plugins.CardSurface;

/** Particles that drift and glow, quicker as the light gets brighter. A touch throws a burst. */
final class Particles implements CardRenderer {
    private static final int COUNT = 160;
    private final float[] x = new float[COUNT], y = new float[COUNT], vx = new float[COUNT], vy = new float[COUNT];
    private final Random random = new Random();
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int accent = Color.CYAN;
    private double level = 0.3;
    private boolean active;
    private double loadMs;
    private long last;

    Particles(CardSurface surface, Map<String, Object> args) {
        onArgs(surface, args);
        for (int i = 0; i < COUNT; i++) {
            x[i] = random.nextFloat() * surface.width();
            y[i] = random.nextFloat() * surface.height();
            vx[i] = (random.nextFloat() - 0.5f) * 80;
            vy[i] = (random.nextFloat() - 0.5f) * 80;
        }
    }

    @Override public void onArgs(CardSurface surface, Map<String, Object> args) {
        Object a = args.get("accent");
        if (a instanceof String && ((String) a).startsWith("#") && ((String) a).length() >= 7) {
            accent = Color.parseColor(((String) a).substring(0, 7));
        }
        level = args.get("level") instanceof Number ? ((Number) args.get("level")).doubleValue() : 0.3;
        active = Boolean.TRUE.equals(args.get("active"));
        loadMs = args.get("load") instanceof Number ? ((Number) args.get("load")).doubleValue() : 0;
    }

    @Override public void onTouch(CardSurface surface, int action, float tx, float ty) {
        if (action != CardSurface.TOUCH_DOWN && action != CardSurface.TOUCH_MOVE) return;
        for (int i = 0; i < 12; i++) {
            int k = random.nextInt(COUNT);
            x[k] = tx; y[k] = ty;
            double angle = random.nextDouble() * Math.PI * 2, speed = 150 + random.nextDouble() * 250;
            vx[k] = (float) (Math.cos(angle) * speed); vy[k] = (float) (Math.sin(angle) * speed);
        }
    }

    @Override public void onFrame(CardSurface surface, long time) {
        float dt = last == 0 ? 0.016f : Math.min(0.1f, (time - last) / 1e9f);
        last = time;
        int w = surface.width(), h = surface.height();
        float speed = (float) (0.4 + (active ? level : 0) * 1.6);
        for (int i = 0; i < COUNT; i++) {
            x[i] += vx[i] * dt * speed; y[i] += vy[i] * dt * speed;
            if (x[i] < 0) { x[i] = 0; vx[i] = Math.abs(vx[i]); } else if (x[i] > w) { x[i] = w; vx[i] = -Math.abs(vx[i]); }
            if (y[i] < 0) { y[i] = 0; vy[i] = Math.abs(vy[i]); } else if (y[i] > h) { y[i] = h; vy[i] = -Math.abs(vy[i]); }
            vx[i] *= 0.995f; vy[i] *= 0.995f;
            if (Math.abs(vx[i]) + Math.abs(vy[i]) < 20) { vx[i] = (random.nextFloat() - 0.5f) * 80; vy[i] = (random.nextFloat() - 0.5f) * 80; }
        }
        // Stands in for an expensive renderer, to see the CPU budget at work.
        if (loadMs > 0) { long until = System.nanoTime() + (long) (loadMs * 1e6); while (System.nanoTime() < until) { } }
        Canvas canvas = surface.lockCanvas();
        if (canvas == null) return;
        try {
            canvas.drawColor(Color.rgb(12, 16, 24));
            float r = surface.density() * 2.2f;
            for (int i = 0; i < COUNT; i++) {
                paint.setColor(accent);
                paint.setAlpha(active ? 200 : 110);
                canvas.drawCircle(x[i], y[i], r, paint);
            }
        } finally {
            surface.unlockCanvasAndPost(canvas);
        }
        surface.requestFrame();
    }
}
