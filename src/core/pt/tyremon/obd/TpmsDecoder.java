package pt.tyremon.obd;

/**
 * Descodifica as respostas da centralina TPMS Toyota.
 * D[] = bytes depois de "62 xx xx".
 */
public final class TpmsDecoder {
    static final double MAX_BAR = 3.8;

    private TpmsDecoder() {}

    /** 22 10 05: pressões em D[1], D[3], D[5], D[7], D[9]; bar = raw/58 - 0.5, válido 0..3.8. */
    public static Double[] decodePressures(byte[] msg) throws ObdException {
        byte[] d = payload(msg, 0x10, 0x05, 10);
        Double[] out = new Double[5];
        for (int i = 0; i < 5; i++) {
            double bar = (d[2 * i + 1] & 0xFF) / 58.0 - 0.5;
            out[i] = (bar < 0 || bar > MAX_BAR) ? null : bar;
        }
        return out;
    }

    /** 22 10 04: temperaturas em D[0..4]; °C = raw - 40, raw 0 (-40) é inválido. */
    public static Integer[] decodeTemperatures(byte[] msg) throws ObdException {
        byte[] d = payload(msg, 0x10, 0x04, 5);
        Integer[] out = new Integer[5];
        for (int i = 0; i < 5; i++) {
            int raw = d[i] & 0xFF;
            out[i] = raw == 0 ? null : raw - 40;
        }
        return out;
    }

    /**
     * 22 20 21: roda onde está cada sensor. D[0..3] = posição do sensor 1..4 (1=FL 2=FR 3=RL 4=RR).
     * Devolve, por sensor (0..3), o índice TyreSnapshot da roda.
     */
    public static int[] decodePositions(byte[] msg) throws ObdException {
        byte[] d = payload(msg, 0x20, 0x21, 4);
        int[] pos = new int[4];
        boolean[] seen = new boolean[4];
        for (int i = 0; i < 4; i++) {
            int v = d[i] & 0xFF;
            if (v < 1 || v > 4 || seen[v - 1]) throw new ObdException("Posições de sensores inválidas");
            seen[v - 1] = true;
            pos[i] = v - 1;
        }
        return pos;
    }

    /** Reordena valores por sensor para valores por roda; o suplente (índice 4) mantém-se. */
    public static <T> T[] remap(T[] bySlot, int[] positions) {
        T[] byWheel = java.util.Arrays.copyOf(bySlot, bySlot.length);
        for (int slot = 0; slot < positions.length; slot++) byWheel[positions[slot]] = bySlot[slot];
        return byWheel;
    }

    private static byte[] payload(byte[] msg, int didHi, int didLo, int minLen) throws ObdException {
        if (msg.length >= 3 && (msg[0] & 0xFF) == 0x7F) {
            throw new ObdException(String.format("Resposta negativa NRC 0x%02X", msg[2] & 0xFF));
        }
        if (msg.length < 3 || (msg[0] & 0xFF) != 0x62 || (msg[1] & 0xFF) != didHi || (msg[2] & 0xFF) != didLo) {
            throw new ObdException(String.format("Resposta inesperada para 22%02X%02X", didHi, didLo));
        }
        if (msg.length - 3 < minLen) {
            throw new ObdException("Resposta curta: " + (msg.length - 3) + "/" + minLen + " bytes");
        }
        byte[] d = new byte[msg.length - 3];
        System.arraycopy(msg, 3, d, 0, d.length);
        return d;
    }
}
