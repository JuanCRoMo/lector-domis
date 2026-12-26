package co.juancromo.lectordomis;

import android.accessibilityservice.AccessibilityService;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

/**
 * Lector de SOLO LECTURA de la pantalla de Mensajeros Urbanos (app del conductor).
 * El sistema solo le manda eventos de ese paquete (xml/lector_accesibilidad.xml).
 * Nunca llama performAction ni hace gestos: no toca, no acepta, no rechaza nada.
 */
public class LectorService extends AccessibilityService {

    public static final String MU = "co.mensajerosurbanos.app.mensajero";

    private static final long ESPERA_MS = 700;   // espera a que la pantalla deje de cambiar
    private static final long MAX_ESPERA_MS = 2500;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable leer = this::leerPantalla;
    private boolean pendiente = false;
    private long primerEvento = 0;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e == null || e.getPackageName() == null || !MU.contentEquals(e.getPackageName())) return;
        if (!Lista.activo(this)) return;
        long ahora = SystemClock.uptimeMillis();
        if (!pendiente) { pendiente = true; primerEvento = ahora; }
        handler.removeCallbacks(leer);
        long falta = Math.max(0, MAX_ESPERA_MS - (ahora - primerEvento));
        handler.postDelayed(leer, Math.min(ESPERA_MS, falta));
    }

    private void leerPantalla() {
        pendiente = false;
        AccessibilityNodeInfo raiz;
        try {
            raiz = getRootInActiveWindow();
        } catch (Exception ex) {
            return;
        }
        if (raiz == null || raiz.getPackageName() == null || !MU.contentEquals(raiz.getPackageName())) return;
        List<String> lineas = new ArrayList<>();
        recorrer(raiz, lineas, 0);
        Lista.recibir(this, lineas);
    }

    /** Recorre el árbol en el orden de la pantalla y guarda el texto visible, una línea por texto. */
    private static void recorrer(AccessibilityNodeInfo n, List<String> out, int nivel) {
        if (n == null || nivel > 60) return;
        if (n.isVisibleToUser()) {
            CharSequence t = n.getText();
            if (t == null || t.toString().trim().isEmpty()) t = n.getContentDescription();
            if (t != null) {
                for (String parte : t.toString().split("\\r?\\n")) {
                    String s = parte.replaceAll("\\s+", " ").trim();
                    if (!s.isEmpty() && (out.isEmpty() || !out.get(out.size() - 1).equals(s))) out.add(s);
                }
            }
        }
        int hijos = n.getChildCount();
        for (int i = 0; i < hijos; i++) {
            AccessibilityNodeInfo h = null;
            try { h = n.getChild(i); } catch (Exception ignored) { }
            recorrer(h, out, nivel + 1);
        }
    }

    @Override
    public void onInterrupt() { }
}
