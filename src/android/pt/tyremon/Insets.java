package pt.tyremon;

import android.os.Build;
import android.view.View;
import android.view.WindowInsets;

/** Android 15+ desenha por baixo das barras do sistema (edge-to-edge): aplica-as como padding. */
final class Insets {
    private Insets() {}

    static void applySystemBars(View root, int basePad) {
        root.setOnApplyWindowInsetsListener((v, wi) -> {
            int l, t, r, b;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets i = wi.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime()
                        | WindowInsets.Type.displayCutout());
                l = i.left; t = i.top; r = i.right; b = i.bottom;
            } else {
                l = wi.getSystemWindowInsetLeft(); t = wi.getSystemWindowInsetTop();
                r = wi.getSystemWindowInsetRight(); b = wi.getSystemWindowInsetBottom();
            }
            v.setPadding(basePad + l, basePad + t, basePad + r, basePad + b);
            return wi;
        });
        root.requestApplyInsets();
    }
}
