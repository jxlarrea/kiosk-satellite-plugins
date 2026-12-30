// SPDX-License-Identifier: Apache-2.0
package example.visualizers;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import me.jxl.kiosk.plugins.AudioFrame;
import me.jxl.kiosk.plugins.VisualizerStage;
import me.jxl.kiosk.plugins.VisualizerView;

/** Mirrored bars, low sounds in the middle. They jump with the music and fall on their own. */
final class BarsView extends VisualizerView {
    private static final float FALL_PER_SECOND = 1.6f;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF bar = new RectF();
    private float[] left = new float[0], right = new float[0];
    private VisualizerStage stage;
    private long lastDraw;

    BarsView(Context context) { super(context); }

    @Override
    public void onStage(VisualizerStage stage) {
        this.stage = stage;
        invalidate();
    }

    @Override
    public void onAudio(AudioFrame frame) {
        left = raise(left, frame.spectrumLeft());
        right = raise(right, frame.spectrumRight());
        invalidate();
    }

    /** The frame's arrays are reused, so keep the values and not the array. */
    private static float[] raise(float[] bars, float[] now) {
        float[] out = bars.length == now.length ? bars : new float[now.length];
        for (int i = 0; i < out.length; i++) out[i] = Math.max(out[i], now[i]);
        return out;
    }

    private static boolean fall(float[] bars, float by) {
        boolean moving = false;
        for (int i = 0; i < bars.length; i++) {
            bars[i] = Math.max(0f, bars[i] - by);
            moving |= bars[i] > 0f;
        }
        return moving;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (stage == null || left.length == 0) return;
        long now = System.nanoTime();
        float seconds = Math.min(0.1f, (now - lastDraw) / 1e9f);
        lastDraw = now;
        RectF focus = stage.focus();
        int[] colors = stage.colors();
        float step = focus.width() / (left.length * 2f);
        for (int i = 0; i < left.length; i++) {
            paint.setColor(colors[i * 3 / left.length]);
            draw(canvas, focus, focus.centerX() - (i + 0.5f) * step, step, left[i]);
            draw(canvas, focus, focus.centerX() + (i + 0.5f) * step, step, right[i]);
        }
        // Keeps falling after the last frame of a song, then stops asking for more.
        boolean moving = fall(left, FALL_PER_SECOND * seconds) | fall(right, FALL_PER_SECOND * seconds);
        if (moving) postInvalidateOnAnimation();
    }

    private void draw(Canvas canvas, RectF focus, float x, float step, float level) {
        float width = step * 0.6f;
        float height = Math.max(width, Math.min(1f, level * stage.intensity()) * focus.height() * 0.8f);
        bar.set(x - width / 2f, focus.centerY() - height / 2f, x + width / 2f, focus.centerY() + height / 2f);
        canvas.drawRoundRect(bar, width / 2f, width / 2f, paint);
    }
}
