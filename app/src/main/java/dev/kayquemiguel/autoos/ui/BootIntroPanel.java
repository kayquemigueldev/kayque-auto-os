package dev.kayquemiguel.autoos.ui;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;

import java.util.IdentityHashMap;
import java.util.Map;

import dev.kayquemiguel.autoos.R;

/** A temporary app-content overlay, not a splash Activity or a boot/firmware modification. */
public final class BootIntroPanel {
    private final AppCompatActivity screen;
    private final OnBackPressedCallback back;
    private final Map<View, Integer> previousAccessibility = new IdentityHashMap<>();
    private BootIntroView root;
    private ValueAnimator animator;
    private final Runnable start = this::startAnimation;
    private final Runnable deadline = this::finish;
    private Runnable onFinished;

    public BootIntroPanel(AppCompatActivity screen) {
        this.screen = screen;
        back = new OnBackPressedCallback(false) {
            @Override public void handleOnBackPressed() { dismiss(); }
        };
        screen.getOnBackPressedDispatcher().addCallback(screen, back);
    }

    public void show(boolean preview) {
        show(preview, null);
    }

    /** Run completion only after normal finish, never on skip, pause or destruction. */
    public boolean show(boolean preview, Runnable completion) {
        if (root != null || screen.isFinishing() || screen.isDestroyed()) return false;
        boolean animate = Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled();
        // Respect reduced-motion settings. An explicit preview can still show the static hero.
        if (!animate && !preview) return false;
        ViewGroup host = screen.findViewById(android.R.id.content);
        if (host == null) return false;
        BootIntroView intro = (BootIntroView) screen.getLayoutInflater()
                .inflate(R.layout.layout_boot_intro, host, false);

        for (int i = 0; i < host.getChildCount(); i++) {
            View child = host.getChildAt(i);
            previousAccessibility.put(child, child.getImportantForAccessibility());
            child.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        }
        root = intro;
        onFinished = completion;
        intro.setElapsed(animate ? 0f : BootIntroPolicy.REVEAL_END_MS);
        intro.setOnClickListener(v -> dismiss());
        intro.setContentDescription("Animação de abertura. Toque para pular.");
        host.addView(intro, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        back.setEnabled(true);
        intro.requestFocus();
        // The watchdog is independent of animation duration scaling and frame delivery.
        intro.postDelayed(deadline, BootIntroPolicy.DURATION_MS + 100L);
        if (animate) intro.postOnAnimation(start);
        return true;
    }

    private void startAnimation() {
        if (root == null) return;
        ValueAnimator animation = ValueAnimator.ofFloat(0f, BootIntroPolicy.DURATION_MS);
        animator = animation;
        animation.setInterpolator(new LinearInterpolator());
        animation.setDuration(BootIntroPolicy.DURATION_MS);
        animation.addUpdateListener(value -> {
            BootIntroView shown = root;
            if (shown != null && animator == value) shown.setElapsed((float) value.getAnimatedValue());
        });
        animation.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator value) {
                if (animator == value) finish();
            }
        });
        animation.start();
    }

    private void finish() {
        if (root == null) return;
        Runnable completion = onFinished;
        dismiss();
        if (completion != null) completion.run();
    }

    /** May be invoked by a tap, Back, pause, destroy, animation end or the deadline. */
    public void dismiss() {
        BootIntroView intro = root;
        if (intro == null) return;
        root = null;
        onFinished = null;
        back.setEnabled(false);
        intro.removeCallbacks(start);
        intro.removeCallbacks(deadline);
        ValueAnimator running = animator;
        animator = null;
        if (running != null) {
            running.removeAllListeners();
            running.removeAllUpdateListeners();
            running.cancel();
        }
        if (intro.getParent() instanceof ViewGroup) {
            ((ViewGroup) intro.getParent()).removeView(intro);
        }
        for (Map.Entry<View, Integer> entry : previousAccessibility.entrySet()) {
            entry.getKey().setImportantForAccessibility(entry.getValue());
        }
        previousAccessibility.clear();
    }
}
