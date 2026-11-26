package com.boostff.app;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.lang.reflect.Method;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {

    // Apps que serao fechados antes de jogar (edite a lista se quiser)
    static final String[] KILL = {
            "com.zhiliaoapp.musically",
            "com.meitu.wink",
            "com.google.android.gm",
            "com.google.android.apps.photos",
            "com.android.chrome",
            "com.facebook.services",
            "com.google.android.apps.nbu.files",
            "com.google.android.documentsui"
    };
    static final String[] GAMES = {"com.dts.freefireth", "com.dts.freefiremax"};
    static final float TEMP_ALERTA = 42f;

    TextView status, log;
    Button btn, btnCache;

    final Shizuku.OnRequestPermissionResultListener permListener =
            (code, result) -> runOnUiThread(this::refresh);

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.parseColor("#111114"));
        root.setPadding(48, 96, 48, 48);

        TextView title = new TextView(this);
        title.setText("Boost FF");
        title.setTextColor(Color.WHITE);
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        status = new TextView(this);
        status.setTextColor(Color.parseColor("#CCCCCC"));
        status.setTextSize(16);
        status.setPadding(0, 32, 0, 32);
        root.addView(status);

        btn = new Button(this);
        btn.setText("Limpar RAM e abrir o jogo");
        btn.setAllCaps(false);
        btn.setOnClickListener(v -> boost());
        root.addView(btn);

        btnCache = new Button(this);
        btnCache.setText("Limpar cache dos apps");
        btnCache.setAllCaps(false);
        btnCache.setOnClickListener(v -> limparCache());
        root.addView(btnCache);

        ScrollView sv = new ScrollView(this);
        log = new TextView(this);
        log.setTextColor(Color.parseColor("#8FD18F"));
        log.setTextSize(13);
        log.setTypeface(Typeface.MONOSPACE);
        log.setPadding(0, 32, 0, 0);
        log.setGravity(Gravity.START);
        sv.addView(log);
        root.addView(sv);

        setContentView(root);
        Shizuku.addRequestPermissionResultListener(permListener);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permListener);
        super.onDestroy();
    }

    boolean shizukuPronto() {
        try {
            return Shizuku.pingBinder()
                    && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            return false;
        }
    }

    float tempBateria() {
        Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return i == null ? 0 : i.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f;
    }

    int bateria() {
        Intent i = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
        return i == null ? 0 : i.getIntExtra(BatteryManager.EXTRA_LEVEL, 0);
    }

    long ramLivreMb() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.availMem / (1024 * 1024);
    }

    long ramTotalMb() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
        am.getMemoryInfo(mi);
        return mi.totalMem / (1024 * 1024);
    }

    void refresh() {
        float t = tempBateria();
        String s = "RAM livre: " + ramLivreMb() + " / " + ramTotalMb() + " MB\n"
                + "Temperatura: " + t + " °C" + (t >= TEMP_ALERTA ? "  ⚠ QUENTE" : "") + "\n"
                + "Bateria: " + bateria() + "%\n"
                + "Shizuku: ";
        try {
            if (!Shizuku.pingBinder()) {
                s += "não está rodando";
            } else if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                s += "toque no botão para dar permissão";
            } else {
                s += "pronto";
            }
        } catch (Throwable t2) {
            s += "indisponível";
        }
        status.setText(s);
    }

    void boost() {
        try {
            if (!Shizuku.pingBinder()) {
                log.setText("Abra o Shizuku e inicie ele primeiro.");
                return;
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(1);
                return;
            }
        } catch (Throwable t) {
            log.setText("Erro com o Shizuku: " + t);
            return;
        }
        btn.setEnabled(false);
        log.setText("Limpando...\n");
        final long antes = ramLivreMb();
        new Thread(() -> {
            StringBuilder sb = new StringBuilder();
            for (String pkg : KILL) {
                sh("am force-stop " + pkg);
                sb.append("fechado: ").append(pkg).append('\n');
            }
            sh("am kill-all");
            sb.append("kill-all (cache)\n");
            try { Thread.sleep(1500); } catch (InterruptedException ignored) {}
            final long depois = ramLivreMb();
            final String out = sb + "\nRAM livre: " + antes + " -> " + depois + " MB\n";
            runOnUiThread(() -> {
                log.setText(out);
                refresh();
                btn.setEnabled(true);
                abrirJogo();
            });
        }).start();
    }

    boolean shizukuOk() {
        try {
            if (!Shizuku.pingBinder()) {
                log.setText("Abra o Shizuku e inicie ele primeiro.");
                return false;
            }
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                Shizuku.requestPermission(1);
                return false;
            }
        } catch (Throwable t) {
            log.setText("Erro com o Shizuku: " + t);
            return false;
        }
        return true;
    }

    long armazLivreMb() {
        StatFs sf = new StatFs(Environment.getDataDirectory().getPath());
        return sf.getAvailableBytes() / (1024 * 1024);
    }

    // Zera o cache de TODOS os apps instalados (nao apaga dados nem login).
    // Libera ARMAZENAMENTO, nao RAM. Inclui o cache do Free Fire.
    void limparCache() {
        if (!shizukuOk()) return;
        btn.setEnabled(false);
        btnCache.setEnabled(false);
        log.setText("Limpando cache de todos os apps...\nPode levar alguns segundos.\n");
        final long antes = armazLivreMb();
        final String meuPkg = getPackageName();
        new Thread(() -> {
            // 1) limpeza geral do sistema
            sh("pm trim-caches 999G");
            // 2) limpeza app por app (pega o que o trim-caches deixa)
            String t = sh("cmd package help 2>&1 | grep -c cache-only").trim();
            final boolean completo = !t.isEmpty() && !t.equals("0") && !t.startsWith("erro");
            String n = sh("n=0; for p in $(cmd package list packages | cut -d: -f2); do "
                    + "case $p in " + meuPkg + "|moe.shizuku.privileged.api) continue;; esac; "
                    + "cmd package clear --cache-only $p >/dev/null 2>&1; "
                    + "rm -rf /sdcard/Android/data/$p/cache/* 2>/dev/null; "
                    + "n=$((n+1)); done; echo $n").trim();
            try { Thread.sleep(1000); } catch (InterruptedException ignored) {}
            final long depois = armazLivreMb();
            final String out = "Apps processados: " + n + "\n"
                    + "Modo: " + (completo ? "completo (cache interno e externo)"
                                            : "só cache externo (Android sem --cache-only)") + "\n"
                    + "Armazenamento livre: " + antes + " -> " + depois + " MB\n"
                    + "Cache liberado: " + (depois - antes) + " MB\n";
            runOnUiThread(() -> {
                log.setText(out);
                refresh();
                btn.setEnabled(true);
                btnCache.setEnabled(true);
            });
        }).start();
    }

    void abrirJogo() {
        for (String g : GAMES) {
            Intent i = getPackageManager().getLaunchIntentForPackage(g);
            if (i != null) {
                startActivity(i);
                return;
            }
        }
        log.append("\nFree Fire não encontrado.");
    }

    static String sh(String cmd) {
        try {
            Method m = Shizuku.class.getDeclaredMethod("newProcess",
                    String[].class, String[].class, String.class);
            m.setAccessible(true);
            Process p = (Process) m.invoke(null,
                    new Object[]{new String[]{"sh", "-c", cmd}, null, null});
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = r.readLine()) != null) sb.append(line).append('\n');
            p.waitFor();
            return sb.toString();
        } catch (Throwable t) {
            return "erro: " + t;
        }
    }
}
