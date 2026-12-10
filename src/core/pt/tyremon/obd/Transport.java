package pt.tyremon.obd;

import java.io.IOException;

/** Canal de texto para o adaptador ELM327 (Bluetooth no Android, simulado nos testes). */
public interface Transport {
    void write(String s) throws IOException;

    /** Devolve tudo até ao prompt '>' inclusive; IOException se o prazo expirar. */
    String readUntilPrompt(long timeoutMs) throws IOException;

    /** Descarta bytes pendentes (p.ex. resposta atrasada de um comando que expirou). */
    void drainInput() throws IOException;

    void close();
}
