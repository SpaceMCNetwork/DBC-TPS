package me.dbctps;

import java.util.*;

/** Logica de multiplicadores. No depende de Bukkit. */
public class Boosts {
    public static class Boost {
        public final String player; // null si es global; en minusculas si es personal
        public final double mult;
        public final long total;
        public long remaining;
        public Boost(String player, double mult, long total, long remaining) {
            this.player = player; this.mult = mult; this.total = total; this.remaining = remaining;
        }
    }

    public final LinkedList<Boost> globals = new LinkedList<Boost>(); // el primero es el activo
    public final List<Boost> personals = new ArrayList<Boost>();

    /** x1.2 + x1.5 = x1.7: solo se suman las partes extra. */
    public double multiplier(String name) {
        double result = 1;
        if (!globals.isEmpty()) result += globals.getFirst().mult - 1;
        for (Boost b : personals) {
            if (b.player.equals(name.toLowerCase(Locale.ROOT))) result += b.mult - 1;
        }
        return result;
    }

    /** Descuenta tiempo. Los personales solo avanzan con el jugador conectado. */
    public boolean tick(long elapsed, Set<String> online) {
        boolean changed = false;
        if (!globals.isEmpty()) {
            globals.getFirst().remaining -= elapsed;
            if (globals.getFirst().remaining <= 0) {
                globals.removeFirst();
                changed = true;
            }
        }
        for (Iterator<Boost> it = personals.iterator(); it.hasNext();) {
            Boost b = it.next();
            if (!online.contains(b.player)) continue;
            b.remaining -= elapsed;
            if (b.remaining <= 0) {
                it.remove();
                changed = true;
            }
        }
        return changed;
    }

    /** Acepta 30s, 10m, 2h, 1d o combinaciones como 1h30m. Devuelve -1 si es invalido. */
    public static long parseDuration(String s) {
        if (!s.toLowerCase(Locale.ROOT).matches("(\\d{1,6}[smhd])+")) return -1;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+)([smhd])")
                .matcher(s.toLowerCase(Locale.ROOT));
        long total = 0;
        while (m.find()) {
            char u = m.group(2).charAt(0);
            long unit = u == 's' ? 1 : u == 'm' ? 60 : u == 'h' ? 3600 : 86400;
            total += Long.parseLong(m.group(1)) * unit * 1000;
        }
        return total > 0 ? total : -1;
    }

    public static String time(long ms) {
        long s = (ms + 999) / 1000;
        String base = String.format("%02d:%02d", s / 60 % 60, s % 60);
        return s >= 3600 ? (s / 3600) + ":" + base : base;
    }

    public static String number(double d) {
        return new java.math.BigDecimal(d).setScale(2, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros().toPlainString();
    }
}
