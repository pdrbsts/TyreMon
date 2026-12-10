package pt.tyremon.obd;

import java.util.Locale;

/** Comparação com a pressão recomendada pelo fabricante. */
public final class PressureAdvice {
    /** Aviso quando a pressão desce mais de 10 % abaixo da recomendada. */
    public static final double WARN_FRACTION = 0.90;
    public static final double DEFAULT_TARGET_BAR = 2.3;
    private static final Locale PT = Locale.forLanguageTag("pt-PT");

    private PressureAdvice() {}

    public static double warnBelow(double targetBar) {
        return targetBar * WARN_FRACTION;
    }

    public static boolean isLow(double bar, double targetBar) {
        return bar < warnBelow(targetBar);
    }

    /** Diferença para a recomendada, arredondada a 0,01 bar: "+0,01", "-0,12" ou "±0,00". */
    public static String deviation(double bar, double targetBar) {
        long hundredths = Math.round((bar - targetBar) * 100);
        if (hundredths == 0) return "±0,00";
        return String.format(PT, "%+.2f", hundredths / 100.0);
    }

    public static boolean isValidTarget(double bar) {
        return bar >= 1.0 && bar <= TpmsDecoder.MAX_BAR;
    }
}
