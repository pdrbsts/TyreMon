package pt.tyremon;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import pt.tyremon.obd.PressureAdvice;
import pt.tyremon.obd.TyreSnapshot;

public class MainActivity extends Activity implements Poller.Listener {
    static final String PREFS = "tyremon";
    static final String KEY_DEVICE = "device";
    static final String KEY_TARGET = "targetBar";
    private static final int REQ_BT = 1;

    private SharedPreferences prefs;
    private TextView statusView;
    private TextView errorView;
    private TyreView tyres;
    private Button connectButton;
    private boolean openingConsole;
    private int consecutiveErrors;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(TyreView.BG);
        int pad = dp(12);
        root.setPadding(pad, pad, pad, pad);

        statusView = new TextView(this);
        statusView.setTextSize(18);
        statusView.setTextColor(0xFFFFFFFF);
        root.addView(statusView);

        errorView = new TextView(this);
        errorView.setTextSize(13);
        errorView.setTextColor(TyreView.LOW);
        root.addView(errorView);

        tyres = new TyreView(this);
        root.addView(tyres, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout row1 = row();
        connectButton = button(row1, "Ligar", v -> toggleConnection());
        button(row1, "Dispositivo", v -> chooseDevice());
        root.addView(row1);
        LinearLayout row2 = row();
        button(row2, "Pressão", v -> editTarget());
        button(row2, "Consola", v -> openConsole());
        root.addView(row2);

        setContentView(root);
        Insets.applySystemBars(root, pad);
        tyres.setTarget(target());
        ensurePermission();
    }

    @Override
    protected void onStart() {
        super.onStart();
        openingConsole = false;
        Poller.get().setListener(this);
        Poller.get().pausePolling(false);
        updateButton();
    }

    @Override
    protected void onStop() {
        super.onStop();
        Poller.get().setListener(null);
        // Só lê os pneus enquanto a app está visível; a consola reutiliza a ligação
        // e uma mudança de configuração (tema noturno, modo carro, fonte) não deve desligar.
        if (!openingConsole && !isChangingConfigurations()) Poller.get().stop();
    }

    // ---- Poller.Listener ----

    @Override
    public void onStatus(String status) {
        statusView.setText(status);
        boolean disconnected = "Desligado".equals(status);
        if (disconnected) {
            tyres.setSnapshot(null); // na dúvida, "--"
            getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        } else {
            tyres.setStale();
            getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        }
        updateButton();
    }

    @Override
    public void onSnapshot(TyreSnapshot s) {
        consecutiveErrors = 0;
        errorView.setText("");
        tyres.setSnapshot(s);
    }

    @Override
    public void onError(String message) {
        errorView.setText(message);
        // uma falha isolada deixa os valores a cinzento; a partir da segunda passam a "--"
        if (++consecutiveErrors >= 2) tyres.setSnapshot(null);
        else tyres.setStale();
    }

    // ---- ações ----

    private void toggleConnection() {
        Poller p = Poller.get();
        if (p.isRunning()) {
            p.stop();
            return;
        }
        if (!ensurePermission()) return;
        BluetoothDevice d = savedDevice();
        if (d == null) {
            chooseDevice();
            return;
        }
        errorView.setText("");
        consecutiveErrors = 0;
        p.start(d);
        updateButton();
    }

    private void chooseDevice() {
        if (!ensurePermission()) return;
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (a == null) {
            toast("Este telemóvel não tem Bluetooth");
            return;
        }
        if (!a.isEnabled()) {
            toast("Ligue o Bluetooth primeiro");
            return;
        }
        final List<BluetoothDevice> devices = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        try {
            Set<BluetoothDevice> bonded = a.getBondedDevices();
            for (BluetoothDevice d : bonded) {
                devices.add(d);
                String n = d.getName();
                labels.add((n != null ? n : "?") + "\n" + d.getAddress());
            }
        } catch (SecurityException e) {
            toast("Sem permissão Bluetooth");
            return;
        }
        if (devices.isEmpty()) {
            toast("Nenhum dispositivo emparelhado. Emparelhe o Carista nas definições de Bluetooth.");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Adaptador OBD2")
                .setItems(labels.toArray(new String[0]), (dlg, which) -> {
                    prefs.edit().putString(KEY_DEVICE, devices.get(which).getAddress()).apply();
                    toast("Dispositivo guardado");
                })
                .show();
    }

    private double target() {
        return prefs.getFloat(KEY_TARGET, (float) PressureAdvice.DEFAULT_TARGET_BAR);
    }

    private void editTarget() {
        final EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setText(String.format(Locale.ROOT, "%.2f", target()));
        input.setGravity(Gravity.CENTER);
        new AlertDialog.Builder(this)
                .setTitle("Pressão recomendada (bar)")
                .setMessage("A frio, indicada pelo fabricante. O aviso aparece 10 % abaixo.")
                .setView(input)
                .setPositiveButton("OK", (dlg, w) -> {
                    try {
                        float v = Float.parseFloat(input.getText().toString().trim().replace(',', '.'));
                        if (!PressureAdvice.isValidTarget(v)) throw new NumberFormatException();
                        prefs.edit().putFloat(KEY_TARGET, v).apply();
                        tyres.setTarget(v);
                    } catch (NumberFormatException e) {
                        toast("Valor inválido (1,0–3,8 bar)");
                    }
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void openConsole() {
        openingConsole = true;
        Poller.get().pausePolling(true);
        startActivity(new Intent(this, ConsoleActivity.class));
    }

    // ---- utilitários ----

    private BluetoothDevice savedDevice() {
        String mac = prefs.getString(KEY_DEVICE, null);
        BluetoothAdapter a = BluetoothAdapter.getDefaultAdapter();
        if (mac == null || a == null || !BluetoothAdapter.checkBluetoothAddress(mac)) return null;
        return a.getRemoteDevice(mac);
    }

    private boolean ensurePermission() {
        if (Build.VERSION.SDK_INT < 31) return true;
        if (checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED) return true;
        requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, REQ_BT);
        return false;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        if (code == REQ_BT && (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED)) {
            toast("O TyreMon precisa da permissão de dispositivos próximos para falar com o adaptador");
        }
    }

    private void updateButton() {
        connectButton.setText(Poller.get().isRunning() ? "Desligar" : "Ligar");
    }

    private LinearLayout row() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.HORIZONTAL);
        return r;
    }

    private Button button(LinearLayout parent, String label, android.view.View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(label);
        b.setOnClickListener(l);
        parent.addView(b, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        return b;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private void toast(String m) {
        Toast.makeText(this, m, Toast.LENGTH_LONG).show();
    }
}
