package pt.tyremon.obd;

import java.util.Locale;

/**
 * Só deixam sair para o carro comandos do adaptador (AT) e leituras:
 * 22 + DID (UDS), 21 + id local (KWP), e — para endereçamento estendido feito à mão com ATCAF0 —
 * tramas em bruto "EA 0N 21/22 ..." e flow control "EA 30 ..." (no máximo 8 bytes).
 */
public final class CommandPolicy {
    private CommandPolicy() {}

    /** Devolve o comando normalizado (sem espaços, maiúsculas) ou null se não for permitido. */
    public static String normalize(String input) {
        if (input == null) return null;
        String c = input.replaceAll("\\s+", "").toUpperCase(Locale.ROOT);
        if (c.startsWith("AT") && c.length() > 2) return c;
        if (c.matches("22[0-9A-F]{4}")) return c;
        if (c.matches("21[0-9A-F]{2}")) return c;
        if (c.length() <= 16 && c.length() % 2 == 0) {
            if (c.matches("[0-9A-F]{2}0[2-7](21|22)[0-9A-F]{2,}")) return c; // trama de leitura
            if (c.matches("[0-9A-F]{2}30[0-9A-F]{6,}")) return c;            // flow control
        }
        return null;
    }
}
