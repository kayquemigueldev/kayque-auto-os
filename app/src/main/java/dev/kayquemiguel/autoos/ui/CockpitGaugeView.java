package dev.kayquemiguel.autoos.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.res.ResourcesCompat;

import java.util.Objects;
import dev.kayquemiguel.autoos.R;

/** Lightweight Canvas instrument. The number never clamps to the decorative scale. */
public final class CockpitGaugeView extends View {
    private static final int GREEN = 0xffb2fa42;
    private static final int PURPLE = 0xffae75f0;
    private static final int TRACK = 0xff292d31;
    private static final int ACCENT = 0xff7750a8;
    private static final int FRAME = 0xff35283f;
    private static final int TICK = 0xff3c4148;
    private static final int WHITE = 0xffeeeeF3;
    private static final int MUTED = 0xffaaa8b5;
    private static final int SCALE_MAX = 240;
    private static final float START = 140f;
    private static final float SWEEP = 260f;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF arc = new RectF();
    private final Typeface medium;
    private final Typeface digits;
    private Integer speedKmh;
    private boolean current;
    private String speedLabel = "—";

    public CockpitGaugeView(Context context, AttributeSet attrs) {
        super(context, attrs);
        medium = ResourcesCompat.getFont(context, R.font.chakra_petch_medium);
        digits = ResourcesCompat.getFont(context, R.font.chakra_petch_semibold);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setContentDescription("Velocidade indisponível");
    }

    public void setReading(Integer speedKmh, boolean current) {
        if (speedKmh != null && speedKmh < 0) speedKmh = null;
        current = current && speedKmh != null;
        if (Objects.equals(this.speedKmh, speedKmh) && this.current == current) return;
        this.speedKmh = speedKmh;
        this.current = current;
        speedLabel = speedKmh == null ? "—" : Integer.toString(speedKmh);
        setContentDescription(speedKmh == null ? "Velocidade indisponível"
                : speedLabel + " km/h" + (current ? "" : ", última leitura"));
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float width = getWidth();
        float height = getHeight();
        float r = Math.min(width * 0.48f, height * 0.46f);
        if (r <= 0f) return;
        float cx = width / 2f;
        float cy = height / 2f;
        arc.set(cx - r, cy - r, cx + r, cy + r);

        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.BUTT);

        // Thin outer frame, with violet terminations separate from the speed scale.
        paint.setStrokeWidth(Math.max(1f, r * 0.012f));
        paint.setColor(FRAME);
        canvas.drawArc(arc, START, SWEEP, false, paint);
        paint.setStrokeWidth(r * 0.025f);
        paint.setColor(ACCENT);
        canvas.drawArc(arc, START, 12f, false, paint);
        canvas.drawArc(arc, START + SWEEP - 12f, 12f, false, paint);

        // Fine radial scale: each small increment represents 5 km/h.
        for (int i = 0; i <= 48; i++) {
            double angle = Math.toRadians(START + SWEEP * i / 48f);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            boolean major = i % 12 == 0;
            float innerTick = r * (major ? 0.88f : 0.94f);
            paint.setColor(major ? MUTED : TICK);
            paint.setStrokeWidth(Math.max(1f, r * (major ? 0.014f : 0.009f)));
            canvas.drawLine(cx + innerTick * cos, cy + innerTick * sin,
                    cx + r * 0.98f * cos, cy + r * 0.98f * sin, paint);
        }

        // Continuous inner track. Both colored strokes represent actual speed.
        float meter = r * 0.81f;
        arc.set(cx - meter, cy - meter, cx + meter, cy + meter);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(r * 0.055f);
        paint.setColor(TRACK);
        canvas.drawArc(arc, START, SWEEP, false, paint);
        if (speedKmh != null) {
            float progress = SWEEP * Math.min(speedKmh, SCALE_MAX) / (float) SCALE_MAX;
            if (progress > 0f) {
                paint.setColor(current ? 0xff263b10 : 0xff39254d);
                paint.setStrokeWidth(r * 0.095f);
                canvas.drawArc(arc, START, progress, false, paint);
                paint.setColor(current ? GREEN : PURPLE);
                paint.setStrokeWidth(r * 0.045f);
                canvas.drawArc(arc, START, progress, false, paint);
            }
            // Compact marker at the exact reading, including a valid zero.
            double angle = Math.toRadians(START + progress);
            float cos = (float) Math.cos(angle);
            float sin = (float) Math.sin(angle);
            paint.setColor(current ? GREEN : PURPLE);
            paint.setStrokeWidth(r * 0.035f);
            canvas.drawLine(cx + r * 0.76f * cos, cy + r * 0.76f * sin,
                    cx + r * 0.86f * cos, cy + r * 0.86f * sin, paint);
        }

        paint.setStyle(Paint.Style.FILL);
        paint.setTextAlign(Paint.Align.CENTER);
        paint.setTypeface(medium);
        paint.setTextSize(r * 0.115f);
        paint.setColor(MUTED);
        // Leave lateral space clear for a three-digit speed.
        for (int i = 0; i <= 4; i += 2) {
            double angle = Math.toRadians(START + SWEEP * i / 4f);
            canvas.drawText(Integer.toString(i * 60),
                    cx + (float) Math.cos(angle) * r * 0.67f,
                    cy + (float) Math.sin(angle) * r * 0.67f + r * 0.038f, paint);
        }

        paint.setTypeface(digits);
        paint.setTextSize(r * 0.94f);
        float maxTextWidth = r * 1.18f;
        float textWidth = paint.measureText(speedLabel);
        if (textWidth > maxTextWidth) paint.setTextSize(paint.getTextSize() * maxTextWidth / textWidth);
        paint.setColor(speedKmh == null ? MUTED : WHITE);
        float baseline = cy - (paint.ascent() + paint.descent()) / 2f - r * 0.07f;
        canvas.drawText(speedLabel, cx, baseline, paint);
        paint.setTypeface(medium);
        paint.setTextSize(r * 0.19f);
        paint.setColor(speedKmh == null ? MUTED : current ? GREEN : PURPLE);
        canvas.drawText("km/h", cx, cy + r * 0.48f, paint);
    }
}
