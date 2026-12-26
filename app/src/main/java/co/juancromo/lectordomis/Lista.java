package co.juancromo.lectordomis;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/** Guarda la última lista leída (solo en este celular) y avisa con una notificación. */
public final class Lista {

    private Lista() { }

    static final String CANAL = "lista_pedidos";
    static final int NOTIF_ID = 7;
    private static final long JUNTAR_MS = 45_000;   // al deslizar la lista, junta lo nuevo con lo anterior
    private static final long AVISO_MIN_MS = 15_000; // no vuelve a sonar/aparecer arriba antes de esto
    private static final int MAX_LINEAS = 500;

    static final Pattern DIRECCION = Pattern.compile(
            "(?i)(?:^|[^a-z0-9áéíóúñ])(avenida|av\\.?|calle|cll?e?\\.?|carrera|cra\\.?|crr?a?\\.?|kra?\\.?|transversal|trans\\.?|tv\\.?|diagonal|diag\\.?|dg\\.?|circular)\\s*\\d{1,3}");
    static final Pattern PLATA = Pattern.compile("\\$\\s*\\d");

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("lector", Context.MODE_PRIVATE);
    }

    static boolean activo(Context c) { return prefs(c).getBoolean("activo", true); }
    static void setActivo(Context c, boolean v) { prefs(c).edit().putBoolean("activo", v).apply(); }
    static String texto(Context c) { return prefs(c).getString("texto", ""); }
    static long hora(Context c) { return prefs(c).getLong("hora", 0); }
    static int direcciones(Context c) { return prefs(c).getInt("dirs", 0); }
    /** Lo último que leyó en Mensajeros, aunque no pareciera una lista (para revisar qué ve). */
    static String crudo(Context c) { return prefs(c).getString("crudo", ""); }

    static int contarDirecciones(List<String> lineas) {
        int n = 0;
        for (String l : lineas) if (DIRECCION.matcher(l).find()) n++;
        return n;
    }

    static boolean tienePlata(List<String> lineas) {
        for (String l : lineas) if (PLATA.matcher(l).find()) return true;
        return false;
    }

    /** Recibe lo que hay en pantalla en Mensajeros Urbanos. */
    static synchronized void recibir(Context c, List<String> nuevas) {
        SharedPreferences p = prefs(c);
        long ahora = System.currentTimeMillis();
        p.edit().putString("crudo", String.join("\n", nuevas)).putLong("hora_crudo", ahora).apply();

        // Solo cuenta como lista de pedidos si hay direcciones y precios
        if (contarDirecciones(nuevas) == 0 || !tienePlata(nuevas)) return;

        String previo = p.getString("texto", "");
        List<String> viejas = previo.isEmpty() ? new ArrayList<>() : Arrays.asList(previo.split("\n", -1));
        boolean reciente = ahora - p.getLong("hora", 0) < JUNTAR_MS;

        List<String> res;
        boolean listaNueva;
        if (reciente && !viejas.isEmpty() && Collections.indexOfSubList(viejas, nuevas) >= 0) {
            // Lo que se ve ya estaba en la lista (por ejemplo, volvió a subir): solo renueva la hora
            p.edit().putLong("hora", ahora).apply();
            return;
        } else if (reciente && solape(viejas, nuevas) > 0) {
            // Deslizó hacia abajo: agrega lo de abajo
            res = new ArrayList<>(viejas);
            res.addAll(nuevas.subList(solape(viejas, nuevas), nuevas.size()));
            listaNueva = false;
        } else if (reciente && solape(nuevas, viejas) > 0) {
            // Apareció algo arriba (pedido nuevo) o deslizó hacia arriba
            res = new ArrayList<>(nuevas);
            res.addAll(viejas.subList(solape(nuevas, viejas), viejas.size()));
            listaNueva = true;
        } else {
            res = new ArrayList<>(nuevas);
            listaNueva = !nuevas.equals(viejas);
        }
        if (res.size() > MAX_LINEAS) res = res.subList(0, MAX_LINEAS);

        String texto = String.join("\n", res);
        if (texto.equals(previo)) { p.edit().putLong("hora", ahora).apply(); return; }
        int dirs = contarDirecciones(res);
        p.edit().putString("texto", texto).putLong("hora", ahora).putInt("dirs", dirs).apply();
        avisar(c, dirs, listaNueva);
    }

    /** Cuántas líneas del final de "a" son iguales al comienzo de "b" (mínimo 3 y con una dirección). */
    static int solape(List<String> a, List<String> b) {
        int max = Math.min(a.size(), b.size());
        for (int k = max; k >= 3; k--) {
            if (a.subList(a.size() - k, a.size()).equals(b.subList(0, k))
                    && contarDirecciones(b.subList(0, k)) > 0) return k;
        }
        return 0;
    }

    static void crearCanal(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null || nm.getNotificationChannel(CANAL) != null) return;
        NotificationChannel ch = new NotificationChannel(CANAL, "Lista de pedidos leída", NotificationManager.IMPORTANCE_HIGH);
        ch.setDescription("Avisa cuando Lector Domis leyó la lista de Disponibles, para abrirla en el mapa.");
        ch.setSound(null, null);
        ch.enableVibration(false);
        nm.createNotificationChannel(ch);
    }

    static void avisar(Context c, int dirs, boolean listaNueva) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        if (nm == null) return;
        crearCanal(c);
        SharedPreferences p = prefs(c);
        long ahora = System.currentTimeMillis();
        boolean alertar = listaNueva && ahora - p.getLong("ultimo_aviso", 0) > AVISO_MIN_MS;
        if (alertar) p.edit().putLong("ultimo_aviso", ahora).apply();

        Intent abrir = new Intent(c, MainActivity.class)
                .setAction(MainActivity.ABRIR_LISTA)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 1, abrir,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        int pedidos = Math.max(1, (dirs + 1) / 2);
        Notification n = new Notification.Builder(c, CANAL)
                .setSmallIcon(R.drawable.ic_notif)
                .setContentTitle("Unos " + pedidos + (pedidos == 1 ? " pedido leído" : " pedidos leídos") + " en Mensajeros")
                .setContentText("Toca para verlos en el mapa")
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setOnlyAlertOnce(!alertar)
                .setCategory(Notification.CATEGORY_STATUS)
                .build();
        if (alertar) nm.cancel(NOTIF_ID);
        try { nm.notify(NOTIF_ID, n); } catch (SecurityException ignored) { }
    }
}
