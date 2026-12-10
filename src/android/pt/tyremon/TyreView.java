package pt.tyremon;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.View;

import java.util.Locale;

import pt.tyremon.obd.PressureAdvice;
import pt.tyremon.obd.TyreSnapshot;

/** Carro visto de cima com a pressão (bar) e temperatura (°C) de cada pneu. */
final class TyreView extends View {
    static final int BG = Color.rgb(0x12, 0x18, 0x1D);
    static final int BODY = Color.rgb(0x2A, 0x36, 0x40);
    static final int OK = Color.rgb(0x6F, 0xCF, 0x97);
    static final int LOW = Color.rgb(0xEB, 0x57, 0x57);
    static final int MUTED = Color.rgb(0x82, 0x8F, 0x99);
    private static final Locale PT = Locale.forLanguageTag("pt-PT");

    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private TyreSnapshot snapshot;
    private double target = PressureAdvice.DEFAULT_TARGET_BAR;
    private boolean stale = true;

    TyreView(Context c) {
        super(c);
        text.setTextAlign(Paint.Align.CENTER);
    }

    void setSnapshot(TyreSnapshot s) {
        snapshot = s;
        stale = false;
        invalidate();
    }

    /** Marca os valores como desatualizados (mostrados a cinzento) sem os apagar. */
    void setStale() {
        stale = true;
        invalidate();
    }

    /** Pressão recomendada pelo fabricante; o aviso é 10 % abaixo dela. */
    void setTarget(double bar) {
        target = bar;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas c) {
        float w = getWidth(), h = getHeight();
        c.drawColor(BG);
        float dp = getResources().getDisplayMetrics().density;

        // carrocaria
        float bw = w * 0.34f, bh = h * 0.78f;
        float cx = w / 2f, cy = h / 2f;
        fill.setColor(BODY);
        r.set(cx - bw / 2, cy - bh / 2, cx + bw / 2, cy + bh / 2);
        c.drawRoundRect(r, bw * 0.35f, bw * 0.35f, fill);
        // para-brisas (frente em cima)
        fill.setColor(BG);
        r.set(cx - bw * 0.36f, cy - bh * 0.30f, cx + bw * 0.36f, cy - bh * 0.18f);
        c.drawRoundRect(r, 8 * dp, 8 * dp, fill);
        text.setColor(MUTED);
        text.setTextSize(12 * dp);
        c.drawText("FRENTE", cx, cy - bh / 2 - 8 * dp, text);

        float colL = (cx - bw / 2) / 2f, colR = w - colL;
        float rowF = cy - bh * 0.28f, rowR = cy + bh * 0.28f;
        drawTyre(c, TyreSnapshot.FL, colL, rowF, dp);
        drawTyre(c, TyreSnapshot.FR, colR, rowF, dp);
        drawTyre(c, TyreSnapshot.RL, colL, rowR, dp);
        drawTyre(c, TyreSnapshot.RR, colR, rowR, dp);

        text.setColor(MUTED);
        text.setTextSize(13 * dp);
        c.drawText(String.format(PT, "Recomendada %.2f bar · aviso abaixo de %.2f", target,
                PressureAdvice.warnBelow(target)), cx, cy + bh / 2 + 22 * dp, text);
    }

    private void drawTyre(Canvas c, int pos, float x, float y, float dp) {
        Double bar = snapshot == null ? null : snapshot.pressureBar[pos];
        Integer temp = snapshot == null ? null : snapshot.tempC[pos];
        int color = bar == null || stale ? MUTED : (PressureAdvice.isLow(bar, target) ? LOW : OK);

        float tw = 26 * dp, th = 64 * dp;
        float tx = pos == TyreSnapshot.FL || pos == TyreSnapshot.RL ? getWidth() / 2f - getWidth() * 0.17f - tw * 0.2f
                : getWidth() / 2f + getWidth() * 0.17f - tw * 0.8f;
        fill.setColor(color);
        r.set(tx, y - th / 2, tx + tw, y + th / 2);
        c.drawRoundRect(r, 6 * dp, 6 * dp, fill);

        text.setColor(color);
        text.setFakeBoldText(true);
        text.setTextSize(30 * dp);
        c.drawText(bar == null ? "--" : String.format(PT, "%.2f", bar), x, y, text);
        text.setFakeBoldText(false);
        text.setTextSize(14 * dp);
        text.setColor(MUTED);
        c.drawText(bar == null ? "bar" : "bar  " + PressureAdvice.deviation(bar, target), x, y + 18 * dp, text);
        text.setTextSize(16 * dp);
        text.setColor(Color.WHITE);
        c.drawText(temp == null ? "-- °C" : temp + " °C", x, y + 42 * dp, text);
    }
}
