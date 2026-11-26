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

    // Apps que serao fechados antes de jogar (edite a lista se quiser).
    // Baseada no diagnostico de RAM do aparelho. NAO colocar aqui: Play Services (gms),
    // teclado, launcher, SystemUI, discador/telefone, Shizuku e Termux.
    static final String[] KILL = {
            "com.instagram.android",
            "com.meitu.wink",
            "com.snaptube.premium",
            "com.android.everycine.mob",
            "com.google.android.apps.messaging",
            "com.anthropic.claude",
            "com.google.android.apps.photos",
            "com.google.android.apps.nbu.files",
            "com.android.vending",
            "com.google.android.tts",
            "com.google.android.googlequicksearchbox",
            "com.google.android.projection.gearhead",
            "ru.zdevs.zarchiver",
            "com.whatsapp",
            "org.telegram.messenger",
            "com.zhiliaoapp.musically",
            "com.android.chrome",
            "com.google.android.gm",
            "com.facebook.services",
            "com.google.android.documentsui"
    };
    static final String[] GAMES = {"com.dts.freefireth", "com.dts.freefiremax"};
    static final float TEMP_ALERTA = 42f;

    TextView status, log;
    Button btn, btnCache, btnModo;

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
        title.setText("Boost FF v2");
        title.setTextColor(Color.WHITE);
        title.setTextSize(28);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        status = new TextView(this);
        status.setTextColor(Color.parseColor("#CCCCCC"));
        status.setTextSize(16);
        status.setPadding(0, 32, 0, 32);
        root.addView(status);

        // Botao antigo "Limpar RAM e abrir o jogo": escondido, o Modo Jogo ja faz tudo isso.
        btn = new Button(this);
        btn.setText("Limpar RAM e abrir o jogo");
        btn.setAllCaps(false);
        btn.setOnClickListener(v -> boost());
        btn.setVisibility(android.view.View.GONE);
        root.addView(btn);

        // Botao principal: liga/desliga o Modo Jogo (fecha apps, bloqueia, abre o jogo)
        btnModo = new Button(this);
        btnModo.setAllCaps(false);
        btnModo.setOnClickListener(v -> alternarModoJogo());
        root.addView(btnModo);
        atualizarBotaoModo();

        // Botao secundario: libera armazenamento (nao mexe na RAM)
        btnCache = new Button(this);
        btnCache.setText("Limpar cache dos apps (armazenamento)");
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

    // Limpa o cache de todos os apps com UM unico comando do sistema
    // (pm trim-caches). Nao apaga dados nem login. Libera ARMAZENAMENTO, nao RAM.
    // O loop app por app foi removido: derrubava o system_server (Watchdog).
    void limparCache() {
        if (!shizukuOk()) return;
        btn.setEnabled(false);
        btnCache.setEnabled(false);
        final long antes = armazLivreMb();
        final boolean[] pronto = {false};
        final long inicio = System.currentTimeMillis();
        // contador de segundos, so para mostrar que esta trabalhando
        new Thread(() -> {
            while (!pronto[0]) {
                final long seg = (System.currentTimeMillis() - inicio) / 1000;
                runOnUiThread(() -> log.setText("Limpando cache de todos os apps...\n"
                        + "Tempo: " + seg + " s\n"
                        + "Armazenamento livre agora: " + armazLivreMb() + " MB\n"));
                try { Thread.sleep(1000); } catch (InterruptedException e) { return; }
            }
        }).start();
        new Thread(() -> {
            sh("pm trim-caches 999G");
            try { Thread.sleep(2000); } catch (InterruptedException ignored) {}
            sh("pm trim-caches 999G"); // segunda passada
            pronto[0] = true;
            try { Thread.sleep(1200); } catch (InterruptedException ignored) {}
            final long depois = armazLivreMb();
            final long seg = (System.currentTimeMillis() - inicio) / 1000;
            final String out = "Concluido em " + seg + " s.\n"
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

    // ---------- MODO JOGO ----------
    // Ligado: ativa Nao Perturbe, fecha os apps da lista KILL e impede que
    // eles rodem em segundo plano. Desligado: tudo volta ao normal.
    boolean modoJogoLigado() {
        return getSharedPreferences("boostff", MODE_PRIVATE).getBoolean("modo_jogo", false);
    }

    void atualizarBotaoModo() {
        btnModo.setText(modoJogoLigado()
                ? "Modo Jogo: LIGADO (toque para desligar)"
                : "Modo Jogo: desligado (toque para ligar)");
    }

    String listaKill() {
        StringBuilder b = new StringBuilder();
        for (String k : KILL) b.append(k).append(' ');
        return b.toString();
    }

    void alternarModoJogo() {
        if (!shizukuOk()) return;
        final boolean ligar = !modoJogoLigado();
        btn.setEnabled(false);
        btnCache.setEnabled(false);
        btnModo.setEnabled(false);
        log.setText(ligar ? "Ligando o Modo Jogo...\n" : "Desligando o Modo Jogo...\n");
        new Thread(() -> {
            String script;
            if (ligar) {
                script = "exec 2>/dev/null; cmd notification set_dnd on; for p in " + listaKill()
                        + "; do cmd appops set $p RUN_ANY_IN_BACKGROUND deny; am force-stop $p; "
                        + "sleep 0.3; done; am kill-all; echo FIM";
            } else {
                script = "exec 2>/dev/null; cmd notification set_dnd off; for p in " + listaKill()
                        + "; do cmd appops set $p RUN_ANY_IN_BACKGROUND default; "
                        + "sleep 0.2; done; echo FIM";
            }
            String r = sh(script);
            final boolean ok = r.contains("FIM");
            if (ok) {
                getSharedPreferences("boostff", MODE_PRIVATE).edit()
                        .putBoolean("modo_jogo", ligar).apply();
            }
            final String out = !ok ? "Nao deu certo: " + r
                    : ligar ? "Modo Jogo LIGADO.\nNao Perturbe ativado e " + KILL.length
                            + " apps fechados e bloqueados em segundo plano.\n"
                            + "Quando terminar de jogar, toque aqui de novo para desligar.\n"
                    : "Modo Jogo desligado. Apps e notificacoes voltaram ao normal.\n";
            runOnUiThread(() -> {
                log.setText(out);
                atualizarBotaoModo();
                refresh();
                btn.setEnabled(true);
                btnCache.setEnabled(true);
                btnModo.setEnabled(true);
                if (ok && ligar) abrirJogo();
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
