package pt.tyremon;

import android.bluetooth.BluetoothDevice;
import android.os.Handler;
import android.os.Looper;

import java.io.IOException;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import pt.tyremon.obd.ElmSession;
import pt.tyremon.obd.ObdException;
import pt.tyremon.obd.TyreSnapshot;

/**
 * Thread de I/O única (singleton de processo): liga ao adaptador, inicializa e lê os pneus a cada 5 s.
 * Toda a comunicação com o adaptador passa por aqui; os callbacks correm na UI thread.
 */
final class Poller {
    interface Listener {
        void onStatus(String status);
        void onSnapshot(TyreSnapshot s);
        void onError(String message);
    }

    interface ResultCallback {
        void onResult(String text);
    }

    static final long INTERVAL_MS = 5000;
    /** Falhas seguidas que levam a reinicializar o adaptador (p.ex. depois de um reset por baixa tensão). */
    static final int REINIT_AFTER_FAILURES = 3;

    private static final Poller INSTANCE = new Poller();

    static Poller get() {
        return INSTANCE;
    }

    private final Handler ui = new Handler(Looper.getMainLooper());
    private final LinkedBlockingQueue<Runnable> jobs = new LinkedBlockingQueue<>();
    private volatile Listener listener;
    private volatile boolean paused;
    private volatile boolean needInit;
    private volatile boolean running;
    private volatile String status = "Desligado";
    private volatile Thread thread;
    private BluetoothTransport transport;
    private ElmSession session;

    private Poller() {}

    void setListener(Listener l) {
        listener = l;
        if (l != null) {
            final String s = status;
            ui.post(() -> { if (listener != null) listener.onStatus(s); });
        }
    }

    boolean isRunning() {
        return running;
    }

    /** Ao sair da pausa (consola) reinicializa, porque comandos AT à mão podem ter mudado o estado do ELM. */
    void pausePolling(boolean p) {
        if (paused && !p) needInit = true;
        paused = p;
    }

    synchronized void start(final BluetoothDevice device) {
        if (running) return;
        running = true;
        jobs.clear();
        needInit = false;
        thread = new Thread(() -> loop(device), "tyremon-io");
        thread.start();
    }

    synchronized void stop() {
        running = false;
        BluetoothTransport t = transport;
        if (t != null) t.close(); // desbloqueia I/O em curso
        if (thread != null) thread.interrupt();
        thread = null;
    }

    /** Envia um comando em bruto na thread de I/O; o resultado (ou erro) volta na UI thread. */
    void rawCommand(final String cmd, final ResultCallback cb) {
        rawCommands(new String[]{cmd}, cb);
    }

    /** Envia os comandos de seguida na thread de I/O e devolve as respostas juntas. */
    void rawCommands(final String[] cmds, final ResultCallback cb) {
        if (!running) {
            ui.post(() -> cb.onResult("(desligado)"));
            return;
        }
        jobs.add(() -> {
            String result;
            try {
                if (session == null) throw new IOException("Ainda a ligar");
                StringBuilder sb = new StringBuilder();
                for (String c : cmds) {
                    if (sb.length() > 0) sb.append("\n— ").append(c).append(" —\n");
                    sb.append(session.command(c, 5000));
                }
                result = sb.toString();
            } catch (IOException e) {
                result = "ERRO: " + e.getMessage();
            }
            final String r = result;
            ui.post(() -> cb.onResult(r));
        });
    }

    /** Esta thread continua a ser a ligação ativa? */
    private boolean alive() {
        return running && thread == Thread.currentThread();
    }

    private void loop(BluetoothDevice device) {
        BluetoothTransport own = null;
        try {
            postStatus("A ligar a " + safeName(device) + "…");
            own = BluetoothTransport.connect(device);
            final ElmSession s = new ElmSession(own);
            synchronized (this) {
                if (thread != Thread.currentThread()) return; // stop() durante a ligação (finally fecha)
                transport = own;
                session = s;
            }
            postStatus("A inicializar adaptador…");
            boolean initOk = initialize(s);
            postStatus(initOk ? "Ligado" : "Ligado (inicialização falhou)");
            long nextPoll = 0;
            int failures = 0;
            while (alive()) {
                long wait = Math.max(0, nextPoll - System.currentTimeMillis());
                Runnable job = jobs.poll(wait, TimeUnit.MILLISECONDS);
                if (job != null) {
                    job.run();
                    continue;
                }
                if (!alive()) break;
                nextPoll = System.currentTimeMillis() + INTERVAL_MS;
                if (paused) continue;
                if (needInit || failures >= REINIT_AFTER_FAILURES) {
                    needInit = false;
                    failures = 0;
                    initialize(s);
                }
                try {
                    final TyreSnapshot snap = s.readTyres();
                    failures = 0;
                    ui.post(() -> { Listener l = listener; if (l != null) l.onSnapshot(snap); });
                } catch (ObdException e) {
                    failures++;
                    postError(e.getMessage());
                }
            }
        } catch (IOException e) {
            android.util.Log.w(BluetoothTransport.TAG, "Ligação terminou", e);
            if (alive()) postError("Ligação: " + e.getMessage());
        } catch (InterruptedException ignored) {
            // stop()
        } catch (SecurityException e) {
            postError("Sem permissão Bluetooth");
        } finally {
            if (own != null) own.close();
            synchronized (this) {
                // só limpa o estado se nenhuma ligação nova tiver começado entretanto
                if (transport == own) {
                    transport = null;
                    session = null;
                }
                if (thread == Thread.currentThread() || thread == null) {
                    running = false;
                    thread = null;
                    postStatus("Desligado");
                }
            }
        }
    }

    private boolean initialize(ElmSession s) throws IOException {
        try {
            s.initialize();
            return true;
        } catch (ObdException e) {
            android.util.Log.w(BluetoothTransport.TAG, "Inicialização falhou: " + e.getMessage());
            postError("Inicialização: " + e.getMessage());
            return false;
        }
    }

    @SuppressWarnings("MissingPermission")
    private static String safeName(BluetoothDevice d) {
        try {
            String n = d.getName();
            return n != null ? n : d.getAddress();
        } catch (SecurityException e) {
            return d.getAddress();
        }
    }

    private void postStatus(final String s) {
        status = s;
        ui.post(() -> { Listener l = listener; if (l != null) l.onStatus(s); });
    }

    private void postError(final String m) {
        ui.post(() -> { Listener l = listener; if (l != null) l.onError(m); });
    }
}
