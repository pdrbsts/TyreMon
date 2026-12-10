package pt.tyremon;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import pt.tyremon.obd.CommandPolicy;
import pt.tyremon.obd.ElmSession;

/** Envia comandos à mão e mostra as respostas em bruto. O polling dos pneus fica em pausa. */
public class ConsoleActivity extends Activity {
    private TextView log;
    private ScrollView scroll;
    private EditText input;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(TyreView.BG);

        LinearLayout quick = new LinearLayout(this);
        // Pedidos à centralina TPMS com endereço estendido feito à mão (ATCAF0): trama + flow control.
        final String fc = ";2A30000000000000";
        String[][] quickButtons = {
                {"INIT", null},
                {"Pressão", "2A03221005" + fc},
                {"Temp.", "2A03221004" + fc},
                {"IDs", "2A03222021" + fc},
                {"ATRV", "ATRV"},
                {"ATDP", "ATDP"}};
        for (final String[] q : quickButtons) {
            Button b = new Button(this);
            b.setText(q[0]);
            b.setAllCaps(false);
            b.setOnClickListener(v -> {
                if (q[1] == null) {
                    for (String i : ElmSession.INIT_COMMANDS) send(i);
                } else {
                    send(q[1]);
                }
            });
            quick.addView(b);
        }
        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.addView(quick);
        root.addView(hs);

        log = new TextView(this);
        log.setTypeface(Typeface.MONOSPACE);
        log.setTextSize(13);
        log.setTextColor(0xFFDDE3E8);
        log.setTextIsSelectable(true);
        int pad = (int) (8 * getResources().getDisplayMetrics().density);
        log.setPadding(pad, pad, pad, pad);
        scroll = new ScrollView(this);
        scroll.addView(log);
        root.addView(scroll, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout bottom = new LinearLayout(this);
        input = new EditText(this);
        input.setHint("ex.: 2A03221005;2A30000000000000");
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setImeOptions(EditorInfo.IME_ACTION_SEND);
        input.setOnEditorActionListener((v, actionId, ev) -> {
            boolean enter = ev != null && ev.getKeyCode() == KeyEvent.KEYCODE_ENTER && ev.getAction() == KeyEvent.ACTION_DOWN;
            if (actionId == EditorInfo.IME_ACTION_SEND || enter) {
                sendInput();
                return true;
            }
            return false;
        });
        bottom.addView(input, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Button send = new Button(this);
        send.setText("Enviar");
        send.setOnClickListener(v -> sendInput());
        bottom.addView(send);
        root.addView(bottom);

        setContentView(root);
        Insets.applySystemBars(root, 0);
        append(Poller.get().isRunning() ? "Ligado. Polling dos pneus em pausa." : "Não está ligado: volte atrás e carregue em Ligar.");
    }

    @Override
    protected void onStart() {
        super.onStart();
        Poller.get().pausePolling(true);
    }

    @Override
    protected void onStop() {
        super.onStop();
        // Se a app foi para segundo plano (e não apenas "voltar"), liberta o adaptador.
        if (!isFinishing() && !isChangingConfigurations()) Poller.get().stop();
    }

    private void sendInput() {
        String text = input.getText().toString();
        if (text.trim().isEmpty()) return;
        input.setText("");
        send(text);
    }

    /** Vários comandos separados por ';' são enviados de seguida, sem pausa (útil para flow control manual). */
    private void send(String text) {
        String[] parts = text.split(";");
        final String[] cmds = new String[parts.length];
        for (int i = 0; i < parts.length; i++) {
            cmds[i] = CommandPolicy.normalize(parts[i]);
            if (cmds[i] == null) {
                append("✗ " + parts[i].trim() + "\nSó são permitidos comandos AT e leituras (21/22)");
                return;
            }
        }
        append("> " + String.join(" ; ", cmds));
        Poller.get().rawCommands(cmds, r -> append(r.replace("\r", "\n").replace(">", "").trim()));
    }

    private void append(String s) {
        log.append(s + "\n\n");
        scroll.post(() -> scroll.fullScroll(ScrollView.FOCUS_DOWN));
    }
}
