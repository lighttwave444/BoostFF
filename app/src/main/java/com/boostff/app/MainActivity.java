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

    // false = limpa so apps instalados pelo usuario (modo seguro).
    // O pm trim-caches ja cobre o cache geral do sistema.
    static final boolean LIMPAR_SISTEMA = false;

    // Apps do sistema que NUNCA devem ser limpos (mexer neles trava a interface).
    static final String[] NUNCA_LIMPAR = {
            "android", "com.android.systemui", "com.android.settings", "com.android.phone",
            "com.android.server.telecom", "com.android.bluetooth", "com.android.nfc",
            "com.android.shell", "com.android.keychain", "com.android.networkstack",
            "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.google.android.gms", "com.google.android.gsf",
            "com.motorola.launcher3", "com.android.launcher3",
            "com.google.android.apps.nexuslauncher", "moe.shizuku.privileged.api"
    };

    static boolean intocavel(String p) {
        for (String n : NUNCA_LIMPAR) if (p.equals(n)) return true;
        return p.startsWith("com.android.providers.") || p.contains("inputmethod")
                || p.contains("keyboard") || p.contains("systemui")
                || p.contains(".overlay") || p.contains(".launcher");
    }

    String nomeApp(String pkg) {
        try {
            PackageManager pm = getPackageManager();
            return pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString();
        } catch (Throwable t) {
            return pkg;
        }
    }

    String progresso(int atual, int total, String nome, java.util.List<String> recentes) {
        int pct = atual * 100 / total;
        int cheios = pct / 5;
        StringBuilder b = new StringBuilder();
        b.append("Limpando cache... ").append(atual).append("/").append(total)
                .append(" (").append(pct).append("%)\n[");
        for (int k = 0; k < 20; k++) b.append(k < cheios ? "#" : "-");
        b.append("]\n\nAgora: ").append(nome).append("\n\n");
        for (String r : recentes) b.append(r).append("\n");
        return b.toString();
    }

    // Zera o cache de TODOS os apps instalados (nao apaga dados nem login).
    // Libera ARMAZENAMENTO, nao RAM. Inclui o cache do Free Fire.
    // Usa UM unico processo no Shizuku (menos carga no sistema) e le o
    // progresso em tempo real. Apps de terceiros primeiro, sistema depois.
    void limparCache() {
        if (!shizukuOk()) return;
        btn.setEnabled(false);
        btnCache.setEnabled(false);
        log.setText("Preparando a limpeza...\n");
        final long antes = armazLivreMb();
        final String meuPkg = getPackageName();
        new Thread(() -> {
            sh("pm trim-caches 999G");
            String t = sh("cmd package help 2>&1 | grep -c cache-only").trim();
            final boolean completo = !t.isEmpty() && !t.equals("0") && !t.startsWith("erro");

            java.util.List<String> pkgs = new java.util.ArrayList<>();
            String[] listas = LIMPAR_SISTEMA
                    ? new String[]{"cmd package list packages -3 | cut -d: -f2",
                                   "cmd package list packages -s | cut -d: -f2"}
                    : new String[]{"cmd package list packages -3 | cut -d: -f2"};
            for (String cmdLista : listas) {
                for (String l : sh(cmdLista).split("\n")) {
                    l = l.trim();
                    if (l.isEmpty() || l.equals(meuPkg) || intocavel(l)) continue;
                    pkgs.add(l);
                }
            }
            final int total = pkgs.size();
            StringBuilder lista = new StringBuilder();
            for (String x : pkgs) lista.append(x).append(' ');

            String script = "exec 2>/dev/null; T=''; command -v timeout >/dev/null && T='timeout 6'; "
                    + "i=0; for p in " + lista + "; do i=$((i+1)); echo \"A $i $p\"; "
                    + "if $T cmd package clear --user 0 --cache-only $p >/dev/null 2>&1; "
                    + "then echo \"O $p\"; else echo \"S $p\"; fi; "
                    + (completo ? "" : "rm -rf /sdcard/Android/data/$p/cache/* >/dev/null 2>&1; ")
                    + "sleep 0.2; done; echo FIM";

            int puladas = 0;
            int idx = 0;
            boolean terminou = false;
            java.util.LinkedList<String> recentes = new java.util.LinkedList<>();
            String erro = "";
            try {
                Method m = Shizuku.class.getDeclaredMethod("newProcess",
                        String[].class, String[].class, String.class);
                m.setAccessible(true);
                final Process proc = (Process) m.invoke(null,
                        new Object[]{new String[]{"sh", "-c", script}, null, null});
                final long[] ultimo = {System.currentTimeMillis()};
                final boolean[] fim = {false};
                // Vigia: se ficar 25 s sem nenhuma resposta, cancela tudo
                Thread vigia = new Thread(() -> {
                    while (!fim[0]) {
                        try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
                        if (System.currentTimeMillis() - ultimo[0] > 25000) {
                            try { proc.destroy(); } catch (Throwable ignored) {}
                            return;
                        }
                    }
                });
                vigia.start();
                BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream()));
                String line;
                while ((line = r.readLine()) != null) {
                    ultimo[0] = System.currentTimeMillis();
                    if (line.startsWith("A ")) {
                        String[] a2 = line.split(" ", 3);
                        idx = Integer.parseInt(a2[1]);
                        final String txt = progresso(idx, total, nomeApp(a2[2]), recentes);
                        runOnUiThread(() -> log.setText(txt));
                    } else if (line.startsWith("O ")) {
                        recentes.addFirst("OK      " + nomeApp(line.substring(2)));
                        if (recentes.size() > 8) recentes.removeLast();
                    } else if (line.startsWith("S ")) {
                        puladas++;
                        recentes.addFirst("PULADO  " + nomeApp(line.substring(2)));
                        if (recentes.size() > 8) recentes.removeLast();
                    } else if (line.startsWith("FIM")) {
                        terminou = true;
                    }
                }
                fim[0] = true;
                try { r.close(); } catch (Throwable ignored) {}
                try { proc.destroy(); } catch (Throwable ignored) {}
            } catch (Throwable e) {
                erro = "\nErro: " + e;
            }

            try { Thread.sleep(1000); } catch (InterruptedException ignored) {}
            final long depois = armazLivreMb();
            final int puladasF = puladas;
            final int feitas = Math.max(0, idx - puladas);
            final boolean terminouF = terminou;
            final String erroF = erro;
            final String out = (terminouF ? "Concluido! " : "INTERROMPIDO (um app travou).\n")
                    + feitas + " apps limpos"
                    + (puladasF > 0 ? ", " + puladasF + " pulados" : "") + ".\n"
                    + "Modo: " + (completo ? "completo (cache interno e externo)"
                                            : "só cache externo (Android sem --cache-only)") + "\n"
                    + "Armazenamento livre: " + antes + " -> " + depois + " MB\n"
                    + "Cache liberado: " + (depois - antes) + " MB" + erroF + "\n";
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

    // Roda um comando com limite de tempo; mata o processo se passar do limite.
    // Retorna true se terminou a tempo.
    static boolean shTimeout(String cmd, long ms) {
        try {
            Method m = Shizuku.class.getDeclaredMethod("newProcess",
                    String[].class, String[].class, String.class);
            m.setAccessible(true);
            Process p = (Process) m.invoke(null,
                    new Object[]{new String[]{"sh", "-c", cmd}, null, null});
            long fim = System.currentTimeMillis() + ms;
            while (System.currentTimeMillis() < fim) {
                try {
                    p.exitValue();
                    return true;
                } catch (IllegalThreadStateException e) {
                    Thread.sleep(100);
                }
            }
            try { p.destroy(); } catch (Throwable ignored) {}
            return false;
        } catch (Throwable t) {
            return false;
        }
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
