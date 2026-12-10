package pt.tyremon;

import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.util.Log;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import pt.tyremon.obd.Transport;

/** Ligação SPP (RFCOMM) ao adaptador ELM327. */
final class BluetoothTransport implements Transport {
    static final UUID SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    static final String TAG = "TyreMon";

    private final BluetoothSocket socket;
    private final InputStream in;
    private final OutputStream out;
    /** Bytes recebidos ainda não consumidos; preenchido pela thread de leitura. */
    private final StringBuilder rx = new StringBuilder();
    private volatile boolean closed;

    private BluetoothTransport(BluetoothSocket socket) throws IOException {
        this.socket = socket;
        this.in = socket.getInputStream();
        this.out = socket.getOutputStream();
        // Leitura bloqueante numa thread própria: available() não é fiável em todos os Android.
        Thread reader = new Thread(this::readLoop, "tyremon-rx");
        reader.setDaemon(true);
        reader.start();
    }

    private void readLoop() {
        byte[] buf = new byte[512];
        try {
            int n;
            while ((n = in.read(buf)) >= 0) {
                if (n == 0) continue;
                String chunk = new String(buf, 0, n, StandardCharsets.ISO_8859_1);
                Log.d(TAG, "RX " + printable(chunk));
                synchronized (rx) {
                    rx.append(chunk);
                    rx.notifyAll();
                }
            }
        } catch (IOException e) {
            Log.d(TAG, "RX terminou: " + e.getMessage());
        } finally {
            closed = true;
            synchronized (rx) {
                rx.notifyAll();
            }
        }
    }

    /** Tenta socket seguro, depois inseguro, depois o canal 1 por reflexão (comum em clones ELM327). */
    @SuppressWarnings("MissingPermission")
    static BluetoothTransport connect(BluetoothDevice device) throws IOException {
        try {
            BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
            if (a != null) a.cancelDiscovery();
        } catch (SecurityException ignored) {
            // cancelDiscovery exige BLUETOOTH_SCAN no Android 12+; não é essencial
        }
        IOException last = null;
        for (int attempt = 0; attempt < 3; attempt++) {
            BluetoothSocket s = null;
            try {
                if (attempt == 0) s = device.createRfcommSocketToServiceRecord(SPP);
                else if (attempt == 1) s = device.createInsecureRfcommSocketToServiceRecord(SPP);
                else {
                    Method m = device.getClass().getMethod("createRfcommSocket", int.class);
                    s = (BluetoothSocket) m.invoke(device, 1);
                }
                s.connect();
                return new BluetoothTransport(s);
            } catch (IOException e) {
                last = e;
                closeQuietly(s);
            } catch (ReflectiveOperationException e) {
                last = new IOException("Sem fallback RFCOMM: " + e);
            }
        }
        throw last != null ? last : new IOException("Falha na ligação");
    }

    @Override
    public void write(String s) throws IOException {
        Log.d(TAG, "TX " + printable(s));
        out.write(s.getBytes(StandardCharsets.US_ASCII));
        out.flush();
    }

    @Override
    public String readUntilPrompt(long timeoutMs) throws IOException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        synchronized (rx) {
            while (true) {
                int p = rx.indexOf(">");
                if (p >= 0) {
                    String r = rx.substring(0, p + 1);
                    rx.delete(0, p + 1); // o que vier depois do '>' fica para a próxima leitura
                    return r;
                }
                if (closed) throw new IOException("Ligação fechada");
                long left = deadline - System.currentTimeMillis();
                if (left <= 0) {
                    String partial = rx.toString();
                    Log.d(TAG, "TIMEOUT, parcial: " + printable(partial));
                    throw new IOException("Sem resposta do adaptador (timeout)"
                            + (partial.isEmpty() ? "" : ": " + partial.trim()));
                }
                try {
                    rx.wait(left);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new IOException("Interrompido");
                }
            }
        }
    }

    @Override
    public void drainInput() {
        synchronized (rx) {
            if (rx.length() > 0) Log.d(TAG, "descartado: " + printable(rx.toString()));
            rx.setLength(0);
        }
    }

    private static String printable(String s) {
        return s.replace("\r", "\\r").replace("\n", "\\n");
    }

    @Override
    public void close() {
        closed = true;
        closeQuietly(socket);
    }

    private static void closeQuietly(BluetoothSocket s) {
        if (s == null) return;
        try {
            s.close();
        } catch (IOException ignored) {
        }
    }
}
