package pt.tyremon.obd;

import java.io.ByteArrayOutputStream;
import java.util.List;

/**
 * Junta frames CAN (ATH1, com cabeçalho) numa mensagem ISO-TP completa.
 * Suporta endereçamento estendido (byte extAddr antes do PCI).
 */
public final class IsoTpAssembler {
    private IsoTpAssembler() {}

    public static byte[] assemble(List<String> lines, String rxHeader, int extAddr) throws ObdException {
        ByteArrayOutputStream data = new ByteArrayOutputStream();
        int expected = -1;
        int nextSeq = 1;
        for (String line : lines) {
            String compact = line.replace(" ", "").toUpperCase();
            if (!compact.startsWith(rxHeader.toUpperCase())) continue;
            byte[] f = parseHex(compact.substring(rxHeader.length()), line);
            int i = 0;
            if (f.length > 0 && (f[0] & 0xFF) == extAddr) i = 1;
            if (i >= f.length) throw new ObdException("Frame vazio: " + line);
            int pci = f[i] & 0xFF;
            switch (pci >> 4) {
                case 0x0: { // single frame
                    int len = pci & 0x0F;
                    if (i + 1 + len > f.length) throw new ObdException("Frame curto: " + line);
                    byte[] out = new byte[len];
                    System.arraycopy(f, i + 1, out, 0, len);
                    // 7F xx 78 = "response pending": a resposta verdadeira vem a seguir
                    if (len >= 3 && (out[0] & 0xFF) == 0x7F && (out[2] & 0xFF) == 0x78) continue;
                    return out;
                }
                case 0x1: { // first frame
                    if (i + 2 > f.length) throw new ObdException("Frame curto: " + line);
                    expected = ((pci & 0x0F) << 8) | (f[i + 1] & 0xFF);
                    data.reset();
                    data.write(f, i + 2, f.length - (i + 2));
                    nextSeq = 1;
                    break;
                }
                case 0x2: { // consecutive frame
                    if (expected < 0) throw new ObdException("Frame consecutivo sem first frame: " + line);
                    int seq = pci & 0x0F;
                    if (seq != nextSeq) throw new ObdException("Sequência errada: esperava " + nextSeq + ", veio " + seq);
                    nextSeq = (nextSeq + 1) & 0x0F;
                    data.write(f, i + 1, f.length - (i + 1));
                    break;
                }
                default:
                    break; // flow control ou desconhecido: ignorar
            }
        }
        if (expected < 0) throw new ObdException("Sem resposta de " + rxHeader);
        byte[] all = data.toByteArray();
        if (all.length < expected) throw new ObdException("Mensagem incompleta: " + all.length + "/" + expected + " bytes");
        byte[] out = new byte[expected];
        System.arraycopy(all, 0, out, 0, expected);
        return out;
    }

    private static byte[] parseHex(String hex, String line) throws ObdException {
        if (hex.length() % 2 != 0) throw new ObdException("Hex inválido: " + line);
        byte[] b = new byte[hex.length() / 2];
        try {
            for (int i = 0; i < b.length; i++) b[i] = (byte) Integer.parseInt(hex.substring(2 * i, 2 * i + 2), 16);
        } catch (NumberFormatException e) {
            throw new ObdException("Hex inválido: " + line);
        }
        return b;
    }
}
