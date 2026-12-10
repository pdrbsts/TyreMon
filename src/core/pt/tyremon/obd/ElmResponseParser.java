package pt.tyremon.obd;

import java.util.ArrayList;
import java.util.List;

/** Limpa a resposta em texto de um ELM327 e deteta mensagens de erro. */
public final class ElmResponseParser {
    private static final String[] ERRORS = {
            "NO DATA", "?", "CAN ERROR", "UNABLE TO CONNECT", "BUFFER FULL", "STOPPED", "BUS BUSY", "DATA ERROR"};

    private ElmResponseParser() {}

    public static List<String> cleanLines(String raw) throws ObdException {
        return cleanLines(raw, null);
    }

    /** @param echo o comando enviado, para remover o eco caso ATE0 ainda não esteja ativo (pode ser null). */
    public static List<String> cleanLines(String raw, String echo) throws ObdException {
        List<String> out = new ArrayList<>();
        for (String line : raw.split("[\\r\\n]+")) {
            String l = line.replace(">", "").trim();
            if (l.isEmpty() || l.startsWith("SEARCHING")) continue;
            if (echo != null && l.equalsIgnoreCase(echo.trim())) continue;
            String up = l.toUpperCase();
            for (String e : ERRORS) {
                if (up.equals(e)) throw new ObdException(l);
            }
            if (up.contains("ERROR")) throw new ObdException(l);
            out.add(l);
        }
        return out;
    }
}
