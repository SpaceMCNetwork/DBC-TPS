package me.dbctps;

import java.util.Locale;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.entity.Player;
import me.dbctps.Boosts.Boost;

public class DBCTpsExpansion extends PlaceholderExpansion {
    private final Boosts boosts;

    public DBCTpsExpansion(Boosts boosts) { this.boosts = boosts; }

    @Override public String getIdentifier() { return "dbctps"; }
    @Override public String getAuthor() { return "DBCTps"; }
    @Override public String getVersion() { return "1.1"; }
    @Override public boolean persist() { return true; }

    @Override
    public String onPlaceholderRequest(Player player, String id) {
        try {
            Boost global = boosts.globals.peek();
            if (id.equals("global_multiplier")) return global == null ? "1" : Boosts.number(global.mult);
            if (id.equals("global_time")) return global == null ? "-" : Boosts.time(global.remaining);
            if (id.equals("global_active")) return global == null ? "No" : "Si";
            if (id.equals("queue")) return String.valueOf(Math.max(0, boosts.globals.size() - 1));
            if (player == null) return "";
            if (id.equals("multiplier")) return Boosts.number(boosts.multiplier(player.getName()));
            double personal = 1;
            long next = 0; // tiempo del personal que vence primero
            for (Boost b : boosts.personals) {
                if (!b.player.equals(player.getName().toLowerCase(Locale.ROOT))) continue;
                personal += b.mult - 1;
                if (next == 0 || b.remaining < next) next = b.remaining;
            }
            if (id.equals("personal_multiplier")) return Boosts.number(personal);
            if (id.equals("personal_time")) return next == 0 ? "-" : Boosts.time(next);
            return null;
        } catch (java.util.ConcurrentModificationException e) {
            return ""; // consulta desde otro hilo mientras cambiaba la lista
        }
    }
}
