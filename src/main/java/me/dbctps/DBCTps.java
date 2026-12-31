package me.dbctps;

import java.io.File;
import java.util.*;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import me.dbctps.Boosts.Boost;

public class DBCTps extends JavaPlugin {
    private final Boosts boosts = new Boosts();
    private final BossBar bar = new BossBar();
    private final Map<Player, Integer> lastTp = new HashMap<Player, Integer>();
    private final Map<Player, Double> carry = new HashMap<Player, Double>();
    private long lastTime;
    private int ticks;
    private boolean tpError, barError;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        load();
        if (Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null) {
            try {
                new DBCTpsExpansion(boosts).register();
                getLogger().info("Placeholders %dbctps_...% registrados.");
            } catch (Throwable t) {
                getLogger().warning("No se pudieron registrar los placeholders: " + t);
            }
        }
        lastTime = System.currentTimeMillis();
        Bukkit.getScheduler().runTaskTimer(this, new Runnable() {
            public void run() { update(); }
        }, 1L, 2L);
    }

    @Override
    public void onDisable() {
        save();
        for (Player p : online()) hideBar(p);
    }

    // Cada 2 ticks: aplica el bonus. Cada segundo: tiempos y bossbar. Cada 30s: guarda.
    private void update() {
        List<Player> players = online();
        lastTp.keySet().retainAll(players);
        carry.keySet().retainAll(players);
        for (Player p : players) applyBonus(p);

        if (++ticks % 10 != 0) return;
        long now = System.currentTimeMillis();
        Set<String> names = new HashSet<String>();
        for (Player p : players) names.add(p.getName().toLowerCase(Locale.ROOT));
        Boost before = boosts.globals.peek();
        boolean changed = boosts.tick(now - lastTime, names);
        lastTime = now;
        Boost active = boosts.globals.peek();
        if (before != active) announce(active);
        if (changed || ticks % 300 == 0) save();
        bar.forgetOffline(players);
        for (Player p : players) updateBar(p, active);
    }

    // DBC no tiene evento de TP en Bukkit: se detecta cuanto subio desde la ultima revision
    private void applyBonus(Player p) {
        try {
            Object tag = TPAccess.tag(p);
            if (tag == null) {
                lastTp.remove(p);
                return;
            }
            int current = TPAccess.get(tag);
            Integer previous = lastTp.get(p);
            double mult = boosts.multiplier(p.getName());
            if (previous != null && current > previous && mult > 1) {
                Double rest = carry.get(p);
                double bonus = (current - previous) * (mult - 1) + (rest == null ? 0 : rest);
                long whole = (long) Math.floor(bonus + 1e-9);
                carry.put(p, bonus - whole);
                if (whole > 0) {
                    current = (int) Math.min((long) current + whole, Integer.MAX_VALUE);
                    TPAccess.set(tag, current);
                }
            }
            lastTp.put(p, current);
            if (previous != null && current > previous) notifyGain(p, current - previous, mult);
        } catch (Exception e) {
            if (!tpError) {
                tpError = true;
                e.printStackTrace();
            }
        }
    }

    private void notifyGain(Player p, int amount, double mult) {
        String text = getConfig().getString("tp-message", "&aHas conseguido %number% TPS. (x%multiplicador%)");
        if (text.length() == 0) return; // vacio = sin mensaje
        String shown = Boosts.number(mult);
        if (shown.indexOf('.') < 0) shown += ".0"; // 1 -> 1.0
        p.sendMessage(color(text)
                .replace("%number%", String.valueOf(amount).replaceAll("(\\d)(?=(\\d{3})+$)", "$1.")) // 2000 -> 2.000
                .replace("%multiplicador%", shown));
    }

    private void give(CommandSender s, String name, String amountText) {
        Player target = Bukkit.getPlayerExact(name);
        if (target == null) {
            s.sendMessage("§cEse jugador no esta conectado.");
            return;
        }
        int amount;
        try {
            amount = Integer.parseInt(amountText);
        } catch (NumberFormatException e) {
            amount = 0;
        }
        if (amount <= 0) {
            s.sendMessage("§cLa cantidad debe ser un numero entero mayor que 0.");
            return;
        }
        try {
            applyBonus(target); // procesa lo pendiente y fija el TP actual
            Object tag = TPAccess.tag(target);
            if (tag == null) {
                s.sendMessage("§cEse jugador no tiene datos de TP todavia.");
                return;
            }
            int before = TPAccess.get(tag);
            TPAccess.set(tag, (int) Math.min((long) before + amount, Integer.MAX_VALUE));
            applyBonus(target); // aplica el multiplicador y envia el mensaje
            int received = TPAccess.get(tag) - before;
            s.sendMessage("§a" + target.getName() + " recibio " + received + " TPS.");
            getLogger().info(s.getName() + " dio " + amount + " TPS a " + target.getName()
                    + " (recibio " + received + ")");
        } catch (Exception e) {
            s.sendMessage("§cError al dar TPS. Revisa la consola.");
            e.printStackTrace();
        }
    }

    private void updateBar(Player p, Boost active) {
        if (active == null) {
            hideBar(p);
            return;
        }
        String text = color(getConfig().getString("bossbar",
                "&6&lX%multiplier% TPS BOOST GLOBAL &7| &fTiempo restante&7: &e%time_remaining%"))
                .replace("%multiplier%", Boosts.number(active.mult))
                .replace("%time_remaining%", Boosts.time(active.remaining));
        try {
            bar.show(p, text, (float) active.remaining / active.total);
        } catch (Exception e) {
            if (!barError) {
                barError = true;
                getLogger().warning("No se pudo mostrar la bossbar:");
                e.printStackTrace();
            }
        }
    }

    private void hideBar(Player p) {
        try {
            bar.hide(p);
        } catch (Exception ignored) {
        }
    }

    private void announce(Boost b) {
        Bukkit.broadcastMessage(b == null ? "§eEl boost global de TP termino."
                : "§6Boost global de TP x" + Boosts.number(b.mult) + " activado por " + Boosts.time(b.total));
    }

    @Override
    public boolean onCommand(CommandSender s, Command command, String label, String[] a) {
        String sub = a.length == 0 ? "info" : a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("info")) {
            info(s, a.length > 1 ? a[1] : s.getName(), a.length > 1);
        } else if (!s.hasPermission("dbctps.admin")) {
            s.sendMessage("§cNo tienes permiso.");
        } else if (sub.equals("give") && a.length == 3) {
            give(s, a[1], a[2]);
        } else if (sub.equals("global") && a.length == 3) {
            add(s, null, a[1], a[2]);
        } else if (sub.equals("personal") && a.length == 4) {
            add(s, a[1], a[2], a[3]);
        } else if (sub.equals("stop") && a.length == 1) {
            if (boosts.globals.isEmpty()) {
                s.sendMessage("§cNo hay boost global activo.");
            } else {
                boosts.globals.removeFirst();
                announce(boosts.globals.peek());
                save();
            }
        } else if (sub.equals("clearqueue")) {
            while (boosts.globals.size() > 1) boosts.globals.removeLast();
            save();
            s.sendMessage("§aCola vaciada. El boost activo sigue.");
        } else if (sub.equals("clear") && a.length == 2) {
            for (Iterator<Boost> it = boosts.personals.iterator(); it.hasNext();) {
                if (it.next().player.equalsIgnoreCase(a[1])) it.remove();
            }
            save();
            s.sendMessage("§aBoosts personales de " + a[1] + " eliminados.");
        } else {
            s.sendMessage("§e/dbctps info [jugador]");
            s.sendMessage("§e/dbctps give <jugador> <cantidad>");
            s.sendMessage("§e/dbctps global <multiplicador> <tiempo>");
            s.sendMessage("§e/dbctps personal <jugador> <multiplicador> <tiempo>");
            s.sendMessage("§e/dbctps stop | clearqueue | clear <jugador>");
        }
        return true;
    }

    private void add(CommandSender s, String player, String multText, String timeText) {
        double mult;
        try {
            mult = Double.parseDouble(multText.toLowerCase(Locale.ROOT).replace("x", ""));
        } catch (NumberFormatException e) {
            mult = 0;
        }
        long time = Boosts.parseDuration(timeText);
        if (!(mult > 1 && mult <= 100) || time < 0) {
            s.sendMessage("§cMultiplicador mayor que 1 (hasta 100) y tiempo como 30s, 10m, 2h o 1h30m.");
            return;
        }
        if (player == null) {
            boosts.globals.add(new Boost(null, mult, time, time));
            if (boosts.globals.size() == 1) announce(boosts.globals.getFirst());
            else s.sendMessage("§aAgregado a la cola, posicion " + (boosts.globals.size() - 1));
        } else {
            boosts.personals.add(new Boost(player.toLowerCase(Locale.ROOT), mult, time, time));
            s.sendMessage("§aBoost x" + Boosts.number(mult) + " dado a " + player);
            Player target = Bukkit.getPlayerExact(player);
            if (target != null) target.sendMessage("§aRecibiste un boost de TP x"
                    + Boosts.number(mult) + " por " + Boosts.time(time));
        }
        save();
    }

    private void info(CommandSender s, String name, boolean other) {
        if (other && !name.equalsIgnoreCase(s.getName()) && !s.hasPermission("dbctps.admin")) {
            s.sendMessage("§cNo tienes permiso.");
            return;
        }
        s.sendMessage("§6Multiplicador de " + name + ": §ex" + Boosts.number(boosts.multiplier(name)));
        for (int i = 0; i < boosts.globals.size(); i++) {
            Boost b = boosts.globals.get(i);
            s.sendMessage((i == 0 ? "§7Global activo: " : "§7En cola " + i + ": ")
                    + "§fx" + Boosts.number(b.mult) + " (" + Boosts.time(b.remaining) + ")");
        }
        for (Boost b : boosts.personals) {
            if (b.player.equalsIgnoreCase(name)) {
                s.sendMessage("§7Personal: §fx" + Boosts.number(b.mult) + " (" + Boosts.time(b.remaining) + ")");
            }
        }
    }

    private void load() {
        YamlConfiguration data = YamlConfiguration.loadConfiguration(new File(getDataFolder(), "data.yml"));
        for (Map<?, ?> m : data.getMapList("boosts")) {
            String player = (String) m.get("player");
            Boost b = new Boost(player, ((Number) m.get("mult")).doubleValue(),
                    ((Number) m.get("total")).longValue(), ((Number) m.get("remaining")).longValue());
            if (player == null) boosts.globals.add(b);
            else boosts.personals.add(b);
        }
    }

    private void save() {
        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
        List<Boost> all = new ArrayList<Boost>(boosts.globals);
        all.addAll(boosts.personals);
        for (Boost b : all) {
            Map<String, Object> m = new LinkedHashMap<String, Object>();
            if (b.player != null) m.put("player", b.player);
            m.put("mult", b.mult);
            m.put("total", b.total);
            m.put("remaining", b.remaining);
            list.add(m);
        }
        YamlConfiguration data = new YamlConfiguration();
        data.set("boosts", list);
        try {
            data.save(new File(getDataFolder(), "data.yml"));
        } catch (java.io.IOException e) {
            getLogger().severe("No se pudo guardar data.yml: " + e.getMessage());
        }
    }

    // getOnlinePlayers devuelve array o coleccion segun la version del servidor
    private static List<Player> online() {
        List<Player> list = new ArrayList<Player>();
        try {
            Object o = Bukkit.class.getMethod("getOnlinePlayers").invoke(null);
            if (o instanceof Player[]) Collections.addAll(list, (Player[]) o);
            else for (Object p : (Collection<?>) o) list.add((Player) p);
        } catch (Exception e) {
            e.printStackTrace();
        }
        return list;
    }

    private static String color(String s) {
        return s.replaceAll("&([0-9a-fk-or])", "§$1");
    }
}
