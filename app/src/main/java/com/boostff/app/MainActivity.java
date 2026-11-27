package com.boostff.app;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ActivityInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.BatteryManager;
import android.os.Bundle;
import android.os.Environment;
import android.os.StatFs;
import android.view.Gravity;
import android.view.View;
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
    Button btn, btnCache, btnModo, btnMapa, btnGirar, btnZerar, btnCheio;
    HeatView heat;
    static final int MAP_COLS = 24;   // eixo X do painel (retrato)
    static final int MAP_ROWS = 54;   // eixo Y do painel (retrato)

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
        title.setText("Boost FF v4");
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

        // ----- Mapa de toques (mapa de calor para ajustar o HUD) -----
        btnMapa = new Button(this);
        btnMapa.setAllCaps(false);
        btnMapa.setOnClickListener(v -> alternarGravacaoToques());
        root.addView(btnMapa);

        heat = new HeatView(this);
        heat.grid = carregarMapa();
        heat.rot = getSharedPreferences("boostff", MODE_PRIVATE).getInt("mapa_rot", 0);
        root.addView(heat);

        btnCheio = new Button(this);
        btnCheio.setText("Ver mapa em tela cheia (tamanho real)");
        btnCheio.setAllCaps(false);
        btnCheio.setOnClickListener(v -> abrirMapaCheio());
        root.addView(btnCheio);

        LinearLayout linhaMapa = new LinearLayout(this);
        linhaMapa.setOrientation(LinearLayout.HORIZONTAL);
        btnGirar = new Button(this);
        btnGirar.setText("Girar mapa");
        btnGirar.setAllCaps(false);
        btnGirar.setOnClickListener(v -> girarMapa());
        btnZerar = new Button(this);
        btnZerar.setText("Zerar mapa");
        btnZerar.setAllCaps(false);
        btnZerar.setOnClickListener(v -> zerarMapa());
        linhaMapa.addView(btnGirar, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        linhaMapa.addView(btnZerar, new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(linhaMapa);
        atualizarBotaoMapa();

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

    // ---------- MAPA DE TOQUES ----------
    // Grava os toques da tela com o getevent (via Shizuku) so enquanto voce
    // mandar gravar. O log bruto e apagado ao parar; so ficam numeros somados
    // por regiao da tela (tempo com o dedo em cada area), nada de sequencia.

    class HeatView extends View {
        float[] grid = new float[MAP_COLS * MAP_ROWS];
        int rot = 0;
        boolean cheio = false;   // true = ocupa a tela toda, no tamanho real
        final Paint p = new Paint();
        Bitmap bmp;

        HeatView(Context c) { super(c); }

        @Override
        protected void onMeasure(int wSpec, int hSpec) {
            int w = MeasureSpec.getSize(wSpec);
            if (cheio) setMeasuredDimension(w, MeasureSpec.getSize(hSpec));
            else setMeasuredDimension(w, w * MAP_COLS / MAP_ROWS);
        }

        @Override
        protected void onDraw(Canvas cv) {
            int w = getWidth(), h = getHeight();
            p.setStyle(Paint.Style.FILL);
            p.setColor(Color.parseColor("#1c1c20"));
            cv.drawRect(0, 0, w, h, p);
            float max = 0;
            for (float v : grid) if (v > max) max = v;
            if (max > 0) {
                if (bmp == null) bmp = Bitmap.createBitmap(MAP_ROWS, MAP_COLS, Bitmap.Config.ARGB_8888);
                double den = Math.log1p(max);
                for (int c = 0; c < MAP_COLS; c++) {
                    for (int r = 0; r < MAP_ROWS; r++) {
                        float v = grid[c * MAP_ROWS + r];
                        int cor = 0;
                        if (v > 0) {
                            float t = (float) (Math.log1p(v) / den);
                            float[] hsv = {240f * (1f - t), 1f, 1f};
                            cor = Color.HSVToColor((int) (70 + 185 * t), hsv);
                        }
                        int sx = rot == 0 ? r : (MAP_ROWS - 1 - r);
                        int sy = rot == 0 ? (MAP_COLS - 1 - c) : c;
                        bmp.setPixel(sx, sy, cor);
                    }
                }
                Paint bp = new Paint();
                bp.setFilterBitmap(true);
                cv.drawBitmap(bmp, null, new Rect(0, 0, w, h), bp);
            }
            if (cheio) {
                float dp = getResources().getDisplayMetrics().density;
                p.setStyle(Paint.Style.STROKE);
                p.setStrokeWidth(1f);
                p.setColor(Color.argb(60, 255, 255, 255));
                for (int i = 1; i < 10; i++) cv.drawLine(w * i / 10f, 0, w * i / 10f, h, p);
                for (int j = 1; j < 5; j++) cv.drawLine(0, h * j / 5f, w, h * j / 5f, p);
                p.setStyle(Paint.Style.FILL);
                p.setColor(Color.argb(190, 255, 255, 255));
                p.setTextSize(dp * 13f);
                cv.drawText("Toque: fechar   |   Segure: girar o mapa   |   Linhas = 10% da tela",
                        dp * 12f, h - dp * 12f, p);
            }
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(2f);
            p.setColor(Color.parseColor("#666666"));
            cv.drawRect(1, 1, w - 1, h - 1, p);
            cv.drawLine(w / 2f, 0, w / 2f, h, p);
        }
    }

    // Mostra o mapa ocupando a tela inteira, na mesma proporcao e posicao
    // que o jogo, para comparar com o HUD. A tela gira para o lado do mapa.
    void abrirMapaCheio() {
        final android.app.Dialog d = new android.app.Dialog(this,
                android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        final HeatView hv = new HeatView(this);
        hv.cheio = true;
        hv.grid = heat.grid;
        hv.rot = heat.rot;
        hv.setOnClickListener(v -> d.dismiss());
        hv.setOnLongClickListener(v -> {
            hv.rot = hv.rot == 0 ? 1 : 0;
            heat.rot = hv.rot;
            getSharedPreferences("boostff", MODE_PRIVATE).edit().putInt("mapa_rot", hv.rot).apply();
            setRequestedOrientation(hv.rot == 0
                    ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                    : ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE);
            hv.invalidate();
            heat.invalidate();
            return true;
        });
        d.setContentView(hv);
        d.setOnDismissListener(x -> setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED));
        setRequestedOrientation(hv.rot == 0
                ? ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                : ActivityInfo.SCREEN_ORIENTATION_REVERSE_LANDSCAPE);
        android.view.Window win = d.getWindow();
        if (win != null) {
            if (android.os.Build.VERSION.SDK_INT >= 28) {
                android.view.WindowManager.LayoutParams lp = win.getAttributes();
                lp.layoutInDisplayCutoutMode =
                        android.view.WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
                win.setAttributes(lp);
            }
            win.getDecorView().setSystemUiVisibility(
                    View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
        d.show();
    }

    float[] carregarMapa() {
        float[] g = new float[MAP_COLS * MAP_ROWS];
        String s = getSharedPreferences("boostff", MODE_PRIVATE).getString("mapa_grid", "");
        if (s.isEmpty()) return g;
        String[] parts = s.split(",");
        for (int i = 0; i < parts.length && i < g.length; i++) {
            try { g[i] = Float.parseFloat(parts[i]); } catch (Exception ignored) {}
        }
        return g;
    }

    void salvarMapa(float[] g) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < g.length; i++) {
            if (i > 0) b.append(',');
            b.append(String.format(java.util.Locale.US, "%.1f", g[i]));
        }
        getSharedPreferences("boostff", MODE_PRIVATE).edit()
                .putString("mapa_grid", b.toString()).apply();
    }

    boolean gravandoToques() {
        return getSharedPreferences("boostff", MODE_PRIVATE).getBoolean("mapa_gravando", false);
    }

    void atualizarBotaoMapa() {
        btnMapa.setText(gravandoToques()
                ? "Mapa de toques: GRAVANDO (toque para parar e ver)"
                : "Mapa de toques: gravar");
    }

    String resumoMapa(float[] g, int rot) {
        float total = 0, esq = 0;
        for (int c = 0; c < MAP_COLS; c++) {
            for (int r = 0; r < MAP_ROWS; r++) {
                float v = g[c * MAP_ROWS + r];
                if (v <= 0) continue;
                total += v;
                int sx = rot == 0 ? r : (MAP_ROWS - 1 - r);
                if (sx < MAP_ROWS / 2) esq += v;
            }
        }
        if (total <= 0) {
            return "Mapa vazio.\nToque em gravar, jogue uma partida e depois toque de novo para parar.\n";
        }
        int pe = Math.round(100f * esq / total);
        int tot = (int) total;
        return "Tempo com dedo na tela (soma dos dedos): " + (tot / 60) + " min " + (tot % 60) + " s\n"
                + "Metade esquerda: " + pe + "% | direita: " + (100 - pe) + "%\n"
                + "Vermelho = onde voce mais toca. Se o mapa estiver de cabeca para baixo, toque em Girar mapa.\n";
    }

    void girarMapa() {
        heat.rot = heat.rot == 0 ? 1 : 0;
        getSharedPreferences("boostff", MODE_PRIVATE).edit().putInt("mapa_rot", heat.rot).apply();
        heat.invalidate();
        log.setText(resumoMapa(heat.grid, heat.rot));
    }

    void zerarMapa() {
        if (gravandoToques()) {
            log.setText("Pare a gravacao antes de zerar.\n");
            return;
        }
        getSharedPreferences("boostff", MODE_PRIVATE).edit().remove("mapa_grid").apply();
        heat.grid = new float[MAP_COLS * MAP_ROWS];
        heat.invalidate();
        log.setText("Mapa zerado.\n");
    }

    void alternarGravacaoToques() {
        if (!shizukuOk()) return;
        if (gravandoToques()) pararGravacaoToques(); else iniciarGravacaoToques();
    }

    void iniciarGravacaoToques() {
        btnMapa.setEnabled(false);
        log.setText("Procurando a tela de toque...\n");
        new Thread(() -> {
            String info = sh("exec 2>/dev/null; for d in /dev/input/event*; do "
                    + "if getevent -pl $d | grep -q ABS_MT_POSITION_X; then echo \"DEV $d\"; "
                    + "getevent -pl $d | grep -E 'ABS_MT_POSITION_(X|Y)'; break; fi; done");
            String dev = null;
            int maxX = 0, maxY = 0;
            java.util.regex.Pattern pm = java.util.regex.Pattern.compile("max\\s+(\\d+)");
            for (String l : info.split("\n")) {
                l = l.trim();
                if (l.startsWith("DEV ")) dev = l.substring(4).trim();
                java.util.regex.Matcher m = pm.matcher(l);
                if (m.find()) {
                    if (l.contains("ABS_MT_POSITION_X")) maxX = Integer.parseInt(m.group(1));
                    else if (l.contains("ABS_MT_POSITION_Y")) maxY = Integer.parseInt(m.group(1));
                }
            }
            String msg;
            boolean ok = false;
            if (dev == null || maxX <= 0 || maxY <= 0) {
                msg = "Nao achei a tela de toque neste aparelho.\n" + info;
            } else {
                String r = sh("exec 2>/dev/null; rm -f /data/local/tmp/boostff_touch.log; "
                        + "nohup getevent -l -t " + dev + " > /data/local/tmp/boostff_touch.log 2>/dev/null & "
                        + "echo $! > /data/local/tmp/boostff_touch.pid; echo STARTED");
                ok = r.contains("STARTED");
                if (ok) {
                    getSharedPreferences("boostff", MODE_PRIVATE).edit()
                            .putBoolean("mapa_gravando", true)
                            .putInt("mapa_maxx", maxX).putInt("mapa_maxy", maxY).apply();
                    msg = "GRAVANDO os toques (" + dev + ").\n"
                            + "Abra o jogo, jogue e volte aqui para parar.\n"
                            + "Tudo que voce tocar na tela entra no mapa, inclusive menus.\n";
                } else {
                    msg = "Nao consegui iniciar a gravacao: " + r + "\n";
                }
            }
            final String out = msg;
            runOnUiThread(() -> {
                log.setText(out);
                atualizarBotaoMapa();
                btnMapa.setEnabled(true);
            });
        }).start();
    }

    void pararGravacaoToques() {
        btnMapa.setEnabled(false);
        log.setText("Parando e processando os toques...\nPode levar alguns segundos.\n");
        final android.content.SharedPreferences sp = getSharedPreferences("boostff", MODE_PRIVATE);
        final int maxX = sp.getInt("mapa_maxx", 1079);
        final int maxY = sp.getInt("mapa_maxy", 2399);
        new Thread(() -> {
            sh("exec 2>/dev/null; kill $(cat /data/local/tmp/boostff_touch.pid); sleep 0.6; echo OK");
            float[] novo = new float[MAP_COLS * MAP_ROWS];
            String erro = "";
            try {
                Process proc = shProc("exec 2>/dev/null; cat /data/local/tmp/boostff_touch.log");
                BufferedReader r = new BufferedReader(new InputStreamReader(proc.getInputStream()));
                processarLogToques(r, maxX, maxY, novo);
                try { r.close(); } catch (Throwable ignored) {}
                try { proc.destroy(); } catch (Throwable ignored) {}
            } catch (Throwable e) {
                erro = "\nErro ao ler os toques: " + e + "\n";
            }
            sh("exec 2>/dev/null; rm -f /data/local/tmp/boostff_touch.log "
                    + "/data/local/tmp/boostff_touch.pid; echo OK");
            float[] antigo = carregarMapa();
            final float[] total = new float[MAP_COLS * MAP_ROWS];
            for (int i = 0; i < total.length; i++) total[i] = antigo[i] + novo[i];
            salvarMapa(total);
            sp.edit().putBoolean("mapa_gravando", false).apply();
            final String erroF = erro;
            runOnUiThread(() -> {
                heat.grid = total;
                heat.invalidate();
                log.setText(resumoMapa(total, heat.rot) + erroF);
                atualizarBotaoMapa();
                btnMapa.setEnabled(true);
            });
        }).start();
    }

    // Le a saida do "getevent -l -t" e soma, em segundos, quanto tempo cada
    // regiao da tela ficou com um dedo em cima (tempo = entre dois SYN_REPORT).
    void processarLogToques(BufferedReader r, int maxX, int maxY, float[] grid) throws Exception {
        final int N = 16;
        int[] x = new int[N], y = new int[N];
        boolean[] ativo = new boolean[N], temX = new boolean[N], temY = new boolean[N];
        int[] px = new int[N], py = new int[N];
        boolean[] pativo = new boolean[N];
        int slot = 0;
        double ultimo = -1;
        String line;
        while ((line = r.readLine()) != null) {
            int a = line.indexOf('['), b = line.indexOf(']');
            if (a < 0 || b < 0) continue;
            double ts;
            try { ts = Double.parseDouble(line.substring(a + 1, b).trim()); }
            catch (Exception e) { continue; }
            String[] t = line.substring(b + 1).trim().split("\\s+");
            int i = 0;
            while (i < t.length && !t[i].startsWith("EV_")) i++;
            if (i + 2 >= t.length) continue;
            String tipo = t[i], cod = t[i + 1];
            long v;
            try { v = Long.parseLong(t[i + 2], 16); } catch (Exception e) { continue; }
            if (tipo.equals("EV_ABS")) {
                if (cod.equals("ABS_MT_SLOT")) {
                    slot = (int) v;
                    if (slot < 0 || slot >= N) slot = 0;
                } else if (cod.equals("ABS_MT_TRACKING_ID")) {
                    if (v == 0xffffffffL) {
                        ativo[slot] = false;
                    } else {
                        ativo[slot] = true;
                        temX[slot] = false;
                        temY[slot] = false;
                    }
                } else if (cod.equals("ABS_MT_POSITION_X")) {
                    x[slot] = (int) v;
                    temX[slot] = true;
                } else if (cod.equals("ABS_MT_POSITION_Y")) {
                    y[slot] = (int) v;
                    temY[slot] = true;
                }
            } else if (tipo.equals("EV_SYN") && cod.equals("SYN_REPORT")) {
                // o intervalo que terminou agora vale para o estado do SYN anterior
                if (ultimo >= 0) {
                    double dt = ts - ultimo;
                    if (dt > 0 && dt < 60) {
                        for (int s = 0; s < N; s++) {
                            if (!pativo[s]) continue;
                            int c = (int) ((long) px[s] * MAP_COLS / (maxX + 1));
                            int rr = (int) ((long) py[s] * MAP_ROWS / (maxY + 1));
                            if (c < 0) c = 0;
                            if (c >= MAP_COLS) c = MAP_COLS - 1;
                            if (rr < 0) rr = 0;
                            if (rr >= MAP_ROWS) rr = MAP_ROWS - 1;
                            grid[c * MAP_ROWS + rr] += (float) dt;
                        }
                    }
                }
                ultimo = ts;
                for (int s = 0; s < N; s++) {
                    pativo[s] = ativo[s] && temX[s] && temY[s];
                    px[s] = x[s];
                    py[s] = y[s];
                }
            }
        }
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

    static Process shProc(String cmd) throws Exception {
        Method m = Shizuku.class.getDeclaredMethod("newProcess",
                String[].class, String[].class, String.class);
        m.setAccessible(true);
        return (Process) m.invoke(null, new Object[]{new String[]{"sh", "-c", cmd}, null, null});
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
