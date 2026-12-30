package dev.kayquemiguel.autoos.ui;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.View;

import dev.kayquemiguel.autoos.R;
import dev.kayquemiguel.autoos.infrastructure.BrightnessPolicy;

/** A drawable, not a touchable View or a system overlay. Scoped to one app content window. */
final class VisualBrightnessLayer extends ColorDrawable implements View.OnLayoutChangeListener {
    private VisualBrightnessLayer() {
        super(Color.BLACK);
    }

    static void apply(View host, int requestedAlpha) {
        if (host == null) return;
        int alpha = Math.max(0, Math.min(BrightnessPolicy.MAX_OVERLAY_ALPHA, requestedAlpha));
        VisualBrightnessLayer layer = (VisualBrightnessLayer) host.getTag(R.id.visualBrightnessLayer);
        if (alpha == 0) {
            if (layer != null) {
                host.getOverlay().remove(layer);
                host.removeOnLayoutChangeListener(layer);
                host.setTag(R.id.visualBrightnessLayer, null);
            }
            return;
        }
        if (layer == null) {
            layer = new VisualBrightnessLayer();
            layer.setBounds(0, 0, host.getWidth(), host.getHeight());
            // Set the complete ARGB value to avoid alpha multiplication/rounding on older Android.
            layer.setColor(Color.argb(alpha, 0, 0, 0));
            host.setTag(R.id.visualBrightnessLayer, layer);
            host.addOnLayoutChangeListener(layer);
            host.getOverlay().add(layer);
        } else {
            layer.setBounds(0, 0, host.getWidth(), host.getHeight());
            layer.setColor(Color.argb(alpha, 0, 0, 0));
        }
    }

    @Override public void onLayoutChange(View host, int left, int top, int right, int bottom,
                                          int oldLeft, int oldTop, int oldRight, int oldBottom) {
        setBounds(0, 0, host.getWidth(), host.getHeight());
    }
}
