package co.juancromo.lectordomis;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.GeolocationPermissions;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

public class MainActivity extends Activity {

    static final String BASE = "https://juancromo.github.io/mapa-domis/";
    static final String HOST = "juancromo.github.io";
    static final String ABRIR_LISTA = "co.juancromo.lectordomis.ABRIR_LISTA";
    private static final int REQ_ARCHIVOS = 42;

    private WebView web;
    private TextView estado;
    private ValueCallback<Uri[]> archivos;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Lista.crearCanal(this);

        LinearLayout raiz = new LinearLayout(this);
        raiz.setOrientation(LinearLayout.VERTICAL);

        LinearLayout barra = new LinearLayout(this);
        barra.setOrientation(LinearLayout.HORIZONTAL);
        barra.setGravity(Gravity.CENTER_VERTICAL);
        barra.setBackgroundColor(Color.parseColor("#1f2937"));
        int pad = dp(6);
        barra.setPadding(dp(10), pad, pad, pad);

        estado = new TextView(this);
        estado.setTextColor(Color.WHITE);
        estado.setTextSize(13);
        estado.setOnClickListener(v -> { if (!servicioActivo()) explicarPermiso(); else cargarLista(); });
        barra.addView(estado, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        Button lista = new Button(this);
        lista.setText("🔄 Lista");
        lista.setAllCaps(false);
        lista.setOnClickListener(v -> cargarLista());
        barra.addView(lista);

        Button menu = new Button(this);
        menu.setText("⚙");
        menu.setOnClickListener(this::mostrarMenu);
        barra.addView(menu);

        raiz.addView(barra, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        web = new WebView(this);
        configurarWeb();
        raiz.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(raiz);

        pedirPermisos();
        atender(getIntent(), true);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        setIntent(i);
        atender(i, false);
    }

    @Override
    protected void onResume() {
        super.onResume();
        actualizarEstado();
        if (!servicioActivo() && !Lista.prefs(this).getBoolean("explicado", false)) {
            Lista.prefs(this).edit().putBoolean("explicado", true).apply();
            explicarPermiso();
        }
    }

    private void atender(Intent i, boolean primera) {
        if (i != null && ABRIR_LISTA.equals(i.getAction())) {
            i.setAction(Intent.ACTION_MAIN); // no volver a cargarla si la pantalla gira
            cargarLista();
        } else if (primera) {
            web.loadUrl(BASE);
        }
    }

    private void cargarLista() {
        String t = Lista.texto(this);
        if (TextUtils.isEmpty(t)) {
            Toast.makeText(this, "Aún no he leído ninguna lista. Abre Disponibles en Mensajeros Urbanos.", Toast.LENGTH_LONG).show();
            if (web.getUrl() == null) web.loadUrl(BASE);
            return;
        }
        web.loadUrl(BASE + "?text=" + URLEncoder.encode(t, StandardCharsets.UTF_8));
        actualizarEstado();
    }

    // ---------- estado del lector ----------
    private boolean servicioActivo() {
        String activos = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (activos == null) return false;
        ComponentName yo = new ComponentName(this, LectorService.class);
        for (String s : activos.split(":")) {
            ComponentName c = ComponentName.unflattenFromString(s);
            if (yo.equals(c)) return true;
        }
        return false;
    }

    private void actualizarEstado() {
        if (!servicioActivo()) {
            estado.setText("⚠ Lector apagado. Toca aquí para activarlo.");
            return;
        }
        if (!Lista.activo(this)) {
            estado.setText("⏸ Lector en pausa (⚙ para reanudar)");
            return;
        }
        long h = Lista.hora(this);
        if (h == 0) {
            estado.setText("✅ Lector listo. Abre Disponibles en Mensajeros.");
        } else {
            long min = (System.currentTimeMillis() - h) / 60000;
            int pedidos = Math.max(1, (Lista.direcciones(this) + 1) / 2);
            estado.setText("✅ Última lista: unos " + pedidos + " pedidos, " + (min < 1 ? "hace menos de 1 min" : "hace " + min + " min"));
        }
    }

    private void mostrarMenu(View ancla) {
        PopupMenu m = new PopupMenu(this, ancla);
        m.getMenu().add(0, 1, 0, "Activar el lector (accesibilidad)");
        m.getMenu().add(0, 2, 0, Lista.activo(this) ? "Pausar el lector" : "Reanudar el lector");
        m.getMenu().add(0, 3, 0, "Ver el texto que leyó");
        m.getMenu().add(0, 4, 0, "Abrir la lista en el navegador");
        m.getMenu().add(0, 5, 0, "Abrir Mensajeros Urbanos");
        m.getMenu().add(0, 6, 0, "Recargar Mapa Domis");
        m.setOnMenuItemClickListener(it -> {
            switch (it.getItemId()) {
                case 1: explicarPermiso(); break;
                case 2: Lista.setActivo(this, !Lista.activo(this)); actualizarEstado(); break;
                case 3: verTexto(); break;
                case 4: abrirEnNavegador(); break;
                case 5: abrirMU(); break;
                case 6: web.loadUrl(BASE); break;
            }
            return true;
        });
        m.show();
    }

    private void explicarPermiso() {
        String msg = "Para leer la lista sin capturas, activa Lector Domis en Accesibilidad:\n\n"
                + "1. Toca «Ir a Accesibilidad».\n"
                + "2. Busca Lector Domis (en Xiaomi suele estar en «Apps descargadas» o «Servicios descargados»).\n"
                + "3. Actívalo y acepta.\n\n"
                + "Si sale apagado en gris o dice «Ajuste restringido», primero toca «Permitir ajustes restringidos»: "
                + "se abre la info de la app; ahí toca ⋮ (arriba a la derecha) → «Permitir ajustes restringidos», y vuelve a intentarlo.\n\n"
                + "El lector solo lee Mensajeros Urbanos. No toca nada ni acepta pedidos.";
        new AlertDialog.Builder(this)
                .setTitle("Activar el lector")
                .setMessage(msg)
                .setPositiveButton("Ir a Accesibilidad", (d, w) -> abrir(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)))
                .setNeutralButton("Permitir ajustes restringidos", (d, w) -> abrir(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName()))))
                .setNegativeButton("Ahora no", null)
                .show();
    }

    private void verTexto() {
        String lista = Lista.texto(this);
        String crudo = Lista.crudo(this);
        String t = "LISTA QUE PASA AL MAPA:\n" + (lista.isEmpty() ? "(nada aún)" : lista)
                + "\n\n---\nLO ÚLTIMO QUE VIO EN MENSAJEROS:\n" + (crudo.isEmpty() ? "(nada aún)" : crudo);
        TextView tv = new TextView(this);
        tv.setText(t);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(16), dp(8), dp(16), dp(8));
        ScrollView sv = new ScrollView(this);
        sv.addView(tv);
        new AlertDialog.Builder(this)
                .setTitle("Texto leído")
                .setView(sv)
                .setPositiveButton("Copiar", (d, w) -> copiar(t))
                .setNegativeButton("Cerrar", null)
                .show();
    }

    private void abrirEnNavegador() {
        String t = Lista.texto(this);
        String url = TextUtils.isEmpty(t) ? BASE : BASE + "?text=" + URLEncoder.encode(t, StandardCharsets.UTF_8);
        abrir(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    }

    private void abrirMU() {
        Intent i = getPackageManager().getLaunchIntentForPackage(LectorService.MU);
        if (i != null) abrir(i);
        else Toast.makeText(this, "No encontré Mensajeros Urbanos en este celular.", Toast.LENGTH_LONG).show();
    }

    private void abrir(Intent i) {
        try { startActivity(i); } catch (Exception e) {
            Toast.makeText(this, "No pude abrir eso en este celular.", Toast.LENGTH_LONG).show();
        }
    }

    private void copiar(String t) {
        ClipboardManager cm = getSystemService(ClipboardManager.class);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("Lector Domis", t));
    }

    // ---------- Mapa Domis dentro de la app ----------
    private void configurarWeb() {
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setGeolocationEnabled(true);
        s.setAllowFileAccess(false);
        s.setMediaPlaybackRequiresUserGesture(true);
        web.addJavascriptInterface(new Puente(), "LectorDomis");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                Uri u = r.getUrl();
                String esquema = u.getScheme() == null ? "" : u.getScheme();
                if (esquema.equals("intent")) {
                    // El botón «Tomar en Mensajeros» de Mapa Domis: solo abre Mensajeros Urbanos
                    if (u.toString().contains("package=" + LectorService.MU + ";")) abrirMU();
                    return true;
                }
                if ((esquema.equals("https") || esquema.equals("http")) && HOST.equals(u.getHost())) return false;
                abrir(new Intent(Intent.ACTION_VIEW, u));
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (url == null || !HOST.equals(Uri.parse(url).getHost())) return;
                // El portapapeles de la web no siempre funciona dentro de una app: lo pasamos por Android
                v.evaluateJavascript("(function(){if(!window.LectorDomis)return;var c={writeText:function(t){LectorDomis.copiar(String(t));return Promise.resolve();},"
                        + "readText:function(){return Promise.resolve(LectorDomis.leer());}};"
                        + "try{Object.defineProperty(navigator,'clipboard',{value:c,configurable:true});}catch(e){}})();", null);
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onGeolocationPermissionsShowPrompt(String origin, GeolocationPermissions.Callback cb) {
                boolean ok = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                        || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;
                boolean nuestro = origin != null && origin.contains(HOST);
                cb.invoke(origin, ok && nuestro, false);
            }

            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams params) {
                if (archivos != null) archivos.onReceiveValue(null);
                archivos = cb;
                Intent i = params.createIntent();
                if (params.getMode() == FileChooserParams.MODE_OPEN_MULTIPLE) i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                try {
                    startActivityForResult(i, REQ_ARCHIVOS);
                } catch (Exception e) {
                    archivos = null;
                    return false;
                }
                return true;
            }
        });
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == REQ_ARCHIVOS) {
            if (archivos == null) return;
            Uri[] uris = null;
            if (res == RESULT_OK && data != null) {
                List<Uri> l = new ArrayList<>();
                if (data.getClipData() != null) {
                    for (int k = 0; k < data.getClipData().getItemCount(); k++) l.add(data.getClipData().getItemAt(k).getUri());
                } else if (data.getData() != null) {
                    l.add(data.getData());
                }
                uris = l.toArray(new Uri[0]);
            }
            archivos.onReceiveValue(uris);
            archivos = null;
            return;
        }
        super.onActivityResult(req, res, data);
    }

    private class Puente {
        @JavascriptInterface
        public void copiar(String t) { handler.post(() -> MainActivity.this.copiar(t)); }

        @JavascriptInterface
        public String leer() {
            final String[] r = {""};
            CountDownLatch l = new CountDownLatch(1);
            handler.post(() -> {
                try {
                    ClipboardManager cm = getSystemService(ClipboardManager.class);
                    if (cm != null && cm.hasPrimaryClip() && cm.getPrimaryClip().getItemCount() > 0) {
                        CharSequence t = cm.getPrimaryClip().getItemAt(0).coerceToText(MainActivity.this);
                        if (t != null) r[0] = t.toString();
                    }
                } catch (Exception ignored) { }
                l.countDown();
            });
            try { l.await(2, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
            return r[0];
        }
    }

    private void pedirPermisos() {
        List<String> faltan = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            faltan.add(Manifest.permission.POST_NOTIFICATIONS);
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            faltan.add(Manifest.permission.ACCESS_FINE_LOCATION);
            faltan.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }
        if (!faltan.isEmpty()) requestPermissions(faltan.toArray(new String[0]), 1);
    }

    @Override
    public void onRequestPermissionsResult(int req, String[] perms, int[] res) {
        super.onRequestPermissionsResult(req, perms, res);
        if (web != null && web.getUrl() != null) web.reload(); // para que el mapa tome la ubicación
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else super.onBackPressed();
    }

    private int dp(int v) { return Math.round(v * getResources().getDisplayMetrics().density); }
}
