package dev.kayquemiguel.autoos.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.util.AttributeSet;
import android.view.View;

import androidx.core.content.res.ResourcesCompat;

import dev.kayquemiguel.autoos.R;

/** Draws the approved Golf asset and native typography; no video, GL or network decoding. */
public final class BootIntroView extends View {
    private static final int LIME = 0xffb2fa42;
    private static final int WHITE = 0xffeeeef3;
    private static final String BRAND = "Kayque Auto OS";

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final Typeface mark = Typeface.create("sans-serif", Typeface.BOLD_ITALIC);
    private final Typeface wordmark;
    private final Drawable car;
    private float elapsed;

    public BootIntroView(Context context, AttributeSet attrs) {
        super(context, attrs);
        Typeface brand = ResourcesCompat.getFont(context, R.font.chakra_petch_semibold);
        wordmark = brand != null ? brand : Typeface.DEFAULT_BOLD;
        Drawable image = ResourcesCompat.getDrawable(getResources(), R.drawable.golf_boot,
                context.getTheme());
        car = image == null ? null : image.mutate();
        if (car instanceof BitmapDrawable) ((BitmapDrawable) car).setFilterBitmap(true);
    }

    void setElapsed(float value) {
        elapsed = value;
        setAlpha(BootIntroPolicy.surfaceAlpha(value));
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        canvas.drawColor(Color.BLACK);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0f || h <= 0f) return;
        float cx = w / 2f;
        float cy = h / 2f;

        float intro = BootIntroPolicy.monogramAlpha(elapsed);
        if (intro > 0f) {
            paint.setTypeface(mark);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(Math.min(w * 0.18f, h * 0.28f));
            paint.setColor(LIME);
            paint.setAlpha(Math.round(255f * intro));
            canvas.drawText("K", cx, cy - (paint.ascent() + paint.descent()) / 2f, paint);
        }

        float contentAlpha = BootIntroPolicy.contentAlpha(elapsed);
        float heroAlpha = BootIntroPolicy.carAlpha(elapsed);
        float titleAlpha = BootIntroPolicy.wordmarkAlpha(elapsed) * contentAlpha;
        float titleSize = Math.min(w * 0.046f, h * 0.074f);
        float heroWidth = Math.min(w * 0.72f, h * 0.70f * 4f / 3f);
        float heroHeight = heroWidth * 0.75f;
        float groupHeight = heroHeight + titleSize * 1.60f;
        float top = (h - groupHeight) * 0.5f;

        if (car != null && heroAlpha > 0f && contentAlpha > 0f) {
            float scale = 0.94f + 0.06f * heroAlpha;
            float halfWidth = heroWidth * scale * 0.5f;
            float halfHeight = heroHeight * scale * 0.5f;
            float carY = top + heroHeight * 0.5f;
            car.setBounds(Math.round(cx - halfWidth), Math.round(carY - halfHeight),
                    Math.round(cx + halfWidth), Math.round(carY + halfHeight));
            car.setAlpha(Math.round(heroAlpha * contentAlpha * 255f));
            car.draw(canvas);
        }

        if (titleAlpha > 0f) {
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(titleSize);
            paint.setTypeface(mark);
            float markWidth = paint.measureText("K");
            paint.setTypeface(wordmark);
            float brandWidth = paint.measureText(BRAND);
            float gap = titleSize * 0.35f;
            float start = cx - (markWidth + gap + brandWidth) * 0.5f;
            float baseline = top + heroHeight + titleSize * 1.10f;
            // A short, quiet reveal; all elements remain inside the landscape frame.
            int alpha = Math.round(titleAlpha * 255f);
            paint.setTypeface(mark);
            paint.setColor(LIME);
            paint.setAlpha(alpha);
            canvas.drawText("K", start, baseline, paint);
            paint.setTypeface(wordmark);
            paint.setColor(WHITE);
            paint.setAlpha(alpha);
            canvas.drawText(BRAND, start + markWidth + gap, baseline, paint);
        }
    }
}
