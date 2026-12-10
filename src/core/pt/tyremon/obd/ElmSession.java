package pt.tyremon.obd;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Conversa com o ELM327: inicialização para a centralina TPMS (750/758, ext. 2A) e leitura dos pneus.
 *
 * O endereçamento estendido é feito à mão: o Carista responde OK a ATCEA mas não o aplica, por isso
 * usamos ATCAF0 e enviamos as tramas completas ("2A 03 22 10 05") e o flow control ("2A 30 ...").
 */
public final class ElmSession {
    public static final List<String> INIT_COMMANDS = Collections.unmodifiableList(Arrays.asList(
            "ATZ", "ATE0", "ATL0", "ATS1", "ATH1", "ATSP6",
            "ATSH750", "ATCRA758", "ATCAF0"));

    static final String RX_HEADER = "758";
    static final int EXT_ADDR = 0x2A;
    /** Flow control: ContinueToSend, block size 0 (tudo), STmin 0, com o byte de endereço estendido. */
    static final String FLOW_CONTROL = "2A30000000000000";
    static final long RESET_TIMEOUT_MS = 5000;
    static final long COMMAND_TIMEOUT_MS = 2000;

    /** Ordem por omissão se a centralina não indicar posições: sensor 1..4 = FL, FR, RL, RR. */
    static final int[] SLOT_ORDER = {TyreSnapshot.FL, TyreSnapshot.FR, TyreSnapshot.RL, TyreSnapshot.RR};

    private final Transport transport;
    /** Roda de cada sensor, lida uma vez da centralina (22 20 21). */
    private int[] positions;

    public ElmSession(Transport transport) {
        this.transport = transport;
    }

    /** Envia um comando e devolve a resposta em bruto (até ao '>'). */
    public String command(String cmd, long timeoutMs) throws IOException {
        transport.drainInput();
        transport.write(cmd + "\r");
        return transport.readUntilPrompt(timeoutMs);
    }

    public void initialize() throws IOException, ObdException {
        for (String cmd : INIT_COMMANDS) {
            boolean reset = cmd.equals("ATZ");
            String r = command(cmd, reset ? RESET_TIMEOUT_MS : COMMAND_TIMEOUT_MS);
            if (!reset && !r.toUpperCase().contains("OK")) {
                throw new ObdException(cmd + " falhou: " + r.replace("\r", " ").replace(">", "").trim());
            }
        }
    }

    public TyreSnapshot readTyres() throws IOException, ObdException {
        if (positions == null) {
            try {
                positions = TpmsDecoder.decodePositions(request("222021"));
            } catch (ObdException e) {
                positions = SLOT_ORDER;
            }
        }
        Double[] p = TpmsDecoder.decodePressures(request("221005"));
        Integer[] t = TpmsDecoder.decodeTemperatures(request("221004"));
        return new TyreSnapshot(TpmsDecoder.remap(p, positions), TpmsDecoder.remap(t, positions));
    }

    /** Envia um pedido UDS (ex.: "221005") como trama em bruto com endereço estendido e junta a resposta. */
    private byte[] request(String uds) throws IOException, ObdException {
        String frame = String.format("%02X%02X%s", EXT_ADDR, uds.length() / 2, uds);
        List<String> lines = new ArrayList<>(ElmResponseParser.cleanLines(command(frame, COMMAND_TIMEOUT_MS), frame));
        if (hasFirstFrame(lines)) {
            lines.addAll(ElmResponseParser.cleanLines(command(FLOW_CONTROL, COMMAND_TIMEOUT_MS), FLOW_CONTROL));
        }
        return IsoTpAssembler.assemble(lines, RX_HEADER, EXT_ADDR);
    }

    /** Há uma first frame ISO-TP (PCI 0x1N a seguir ao byte 2A) vinda da centralina? */
    static boolean hasFirstFrame(List<String> lines) {
        String prefix = RX_HEADER + String.format("%02X", EXT_ADDR) + "1";
        for (String l : lines) {
            if (l.replace(" ", "").toUpperCase().startsWith(prefix)) return true;
        }
        return false;
    }
}
