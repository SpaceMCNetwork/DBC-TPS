package me.dbctps;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import me.dbctps.Boosts.Boost;

public class DBCTps extends JavaPlugin {
    private static final long CHECK_TICKS = 5L;   // cada cuanto se revisa el TP
    private static final int RUNS_PER_SECOND = (int) (20L / CHECK_TICKS);
    private static final int RUNS_PER_SAVE = RUNS_PER_SECOND * 30;

    private final Boosts boosts = new Boosts();
    private final BossBar bar = new BossBar();
    private final Map<Player, State> states = new HashMap<Player, State>();
    private final List<Player> buf = new ArrayList<Player>();
    private long lastTime;
    private int run;
    private boolean tpError, barError, loadOk;
    private String tpMessage, barFormat;

    /** Estado por jugador: un solo mapa en vez de uno para el TP y otro para el resto decimal. */
    private static final class State {
        final String lower;   // nombre en minusculas, calculado una vez
        boolean has;          // hay un TP anterior con el que comparar
        int last;
        double carry;         // parte decimal del bonus aun no entregada
        int seen;             // ultima pasada en la que el jugador estaba conectado
        State(String lower) { this.lower = lower; }
    }

    private static final Method GET_ONLINE;
    static {
        Method m = null;
        try {
            m = Bukkit.class.getMethod("getOnlinePlayers");
        } catch (Exception ignored) {
        }
        GET_ONLINE = m;
    }

    @Override
    public void onEnable() {
        saveDefaultConfig();
        tpMessage = color(getConfig().getString("tp-message", "&aHas conseguido %number% TPS. (x%multiplicador%)"));
        barFormat = color(getConfig().getString("bossbar",
                "&6&lX%multiplier% TPS BOOST GLOBAL &7| &fTiempo restante&7: &e%time_remaining%"));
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
        }, 1L, CHECK_TICKS);
    }

    @Override
    public void onDisable() {
        if (loadOk) save();
        for (Player p : online()) hideBar(p);
    }

    // Cada pasada: aplica el bonus. Cada segundo: tiempos y bossbar. Cada 30s: guarda.
    private void update() {
        List<Player> players = online();
        int gen = ++run;
        for (int i = 0, n = players.size(); i < n; i++) {
            Player p = players.get(i);
            applyBonus(p, state(p, gen));
        }
        // Si hay mas estados que jugadores, alguien se desconecto
        if (states.size() != players.size()) {
            for (Iterator<State> it = states.values().iterator(); it.hasNext();) {
                if (it.next().seen != gen) it.remove();
            }
        }

        if (gen % RUNS_PER_SECOND != 0) return;
        long now = System.currentTimeMillis();
        Set<String> names = Collections.emptySet();
        if (!boosts.personals.isEmpty()) {
            names = new HashSet<String>();
            for (State s : states.values()) names.add(s.lower);
        }
        Boost before = boosts.globals.peek();
        boolean changed = boosts.tick(now - lastTime, names);
        lastTime = now;
        Boost active = boosts.globals.peek();
        if (before != active) announce(active);
        boolean hasBoosts = !boosts.globals.isEmpty() || !boosts.personals.isEmpty();
        if (changed || (gen % RUNS_PER_SAVE == 0 && hasBoosts)) save();
        bar.forgetOffline(states.keySet());
        updateBars(players, active);
    }

    private State state(Player p, int gen) {
        State s = states.get(p);
        if (s == null) {
            s = new State(p.getName().toLowerCase(Locale.ROOT));
            states.put(p, s);
        }
        s.seen = gen;
        return s;
    }

    // DBC no tiene evento de TP en Bukkit: se detecta cuanto subio desde la ultima revision
    private void applyBonus(Player p, State s) {
        try {
            Object tag = TPAccess.tag(p);
            if (tag == null) {
                s.has = false;
                return;
            }
            int current = TPAccess.get(tag);
            if (!s.has || current <= s.last) { // camino comun: no subio
                s.last = current;
                s.has = true;
                return;
            }
            int previous = s.last;
            double mult = boosts.multiplierLower(s.lower);
            if (mult > 1) {
                double bonus = (current - previous) * (mult - 1) + s.carry;
                long whole = (long) Math.floor(bonus + 1e-9);
                s.carry = bonus - whole;
                if (whole > 0) {
                    current = (int) Math.min((long) current + whole, Integer.MAX_VALUE);
                    TPAccess.set(tag, current);
                }
            }
            s.last = current;
            notifyGain(p, current - previous, mult);
        } catch (Exception e) {
            if (!tpError) {
                tpError = true;
                getLogger().log(Level.WARNING, "Error leyendo o escribiendo el TP (se avisa una sola vez):", e);
            }
        }
    }

    private void notifyGain(Player p, int amount, double mult) {
        if (tpMessage.length() == 0) return; // vacio = sin mensaje
        String shown = Boosts.number(mult);
        if (shown.indexOf('.') < 0) shown += ".0"; // 1 -> 1.0
        p.sendMessage(tpMessage
                .replace("%number%", dots(amount)) // 2000 -> 2.000
                .replace("%multiplicador%", shown));
    }

    /** Miles con punto, sin regex: 2000 -> 2.000 */
    static String dots(int n) {
        String s = Integer.toString(n);
        int len = s.length();
        if (len <= 3) return s;
        StringBuilder sb = new StringBuilder(len + len / 3);
        int first = len % 3;
        if (first > 0) sb.append(s, 0, first);
        for (int i = first; i < len; i += 3) {
            if (sb.length() > 0) sb.append('.');
            sb.append(s, i, i + 3);
        }
        return sb.toString();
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
            State st = state(target, run);
            applyBonus(target, st); // procesa lo pendiente y fija el TP actual
            Object tag = TPAccess.tag(target);
            if (tag == null) {
                s.sendMessage("§cEse jugador no tiene datos de TP todavia.");
                return;
            }
            int before = TPAccess.get(tag);
            TPAccess.set(tag, (int) Math.min((long) before + amount, Integer.MAX_VALUE));
            applyBonus(target, st); // aplica el multiplicador y envia el mensaje
            int received = TPAccess.get(tag) - before;
            s.sendMessage("§a" + target.getName() + " recibio " + received + " TPS.");
            getLogger().info(s.getName() + " dio " + amount + " TPS a " + target.getName()
                    + " (recibio " + received + ")");
        } catch (Exception e) {
            s.sendMessage("§cError al dar TPS. Revisa la consola.");
            getLogger().log(Level.WARNING, "Error al dar TPS:", e);
        }
    }

    // El texto y la vida de la bossbar son iguales para todos: se calculan una vez por segundo
    private void updateBars(List<Player> players, Boost active) {
        if (active == null) {
            if (bar.any()) for (int i = 0, n = players.size(); i < n; i++) hideBar(players.get(i));
            return;
        }
        String text = barFormat
                .replace("%multiplier%", Boosts.number(active.mult))
                .replace("%time_remaining%", Boosts.time(active.remaining));
        if (text.length() > 64) text = text.substring(0, 64);
        float health = Math.max(1F, Math.min(1F, (float) active.remaining / active.total) * 200F);
        for (int i = 0, n = players.size(); i < n; i++) {
            try {
                bar.show(players.get(i), text, health);
            } catch (Exception e) {
                if (!barError) {
                    barError = true;
                    getLogger().log(Level.WARNING, "No se pudo mostrar la bossbar (se avisa una sola vez):", e);
                }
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

    // Carga tolerante: una entrada mala se omite en vez de impedir que el plugin arranque,
    // y antes de tocar data.yml se deja una copia en data.yml.bak.
    private void load() {
        File file = new File(getDataFolder(), "data.yml");
        if (!file.exists()) {
            loadOk = true;
            return;
        }
        try {
            Files.copy(file.toPath(), new File(getDataFolder(), "data.yml.bak").toPath(),
                    StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            getLogger().warning("No se pudo crear data.yml.bak: " + e.getMessage());
        }
        try {
            YamlConfiguration data = YamlConfiguration.loadConfiguration(file);
            for (Map<?, ?> m : data.getMapList("boosts")) {
                try {
                    Object po = m.get("player");
                    String player = po == null ? null : String.valueOf(po).toLowerCase(Locale.ROOT);
                    double mult = ((Number) m.get("mult")).doubleValue();
                    long total = ((Number) m.get("total")).longValue();
                    long remaining = ((Number) m.get("remaining")).longValue();
                    if (!(mult > 1) || total <= 0 || remaining <= 0) {
                        throw new IllegalArgumentException("valores fuera de rango");
                    }
                    Boost b = new Boost(player, mult, total, remaining);
                    if (player == null) boosts.globals.add(b);
                    else boosts.personals.add(b);
                } catch (Exception e) {
                    getLogger().warning("Entrada invalida en data.yml, se omite: " + m);
                }
            }
            loadOk = true;
        } catch (Throwable t) {
            loadOk = false;
            getLogger().log(Level.SEVERE, "No se pudo leer data.yml. No se guardara nada para no "
                    + "sobrescribirlo (hay copia en data.yml.bak).", t);
        }
    }

    private void save() {
        if (!loadOk) return;
        List<Map<String, Object>> list = new ArrayList<Map<String, Object>>();
        for (Boost b : boosts.globals) list.add(entry(b));
        for (Boost b : boosts.personals) list.add(entry(b));
        YamlConfiguration data = new YamlConfiguration();
        data.set("boosts", list);
        File dest = new File(getDataFolder(), "data.yml");
        File tmp = new File(getDataFolder(), "data.yml.tmp");
        try {
            data.save(tmp); // se escribe aparte y se renombra: un corte a mitad no deja data.yml a medias
            try {
                Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp.toPath(), dest.toPath(), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            getLogger().severe("No se pudo guardar data.yml: " + e.getMessage());
        }
    }

    private static Map<String, Object> entry(Boost b) {
        Map<String, Object> m = new LinkedHashMap<String, Object>();
        if (b.player != null) m.put("player", b.player);
        m.put("mult", b.mult);
        m.put("total", b.total);
        m.put("remaining", b.remaining);
        return m;
    }

    // getOnlinePlayers devuelve array o coleccion segun la version del servidor.
    // Se reutiliza la misma lista en cada pasada.
    private List<Player> online() {
        buf.clear();
        if (GET_ONLINE == null) return buf;
        try {
            Object o = GET_ONLINE.invoke(null);
            if (o instanceof Player[]) {
                Player[] arr = (Player[]) o;
                for (int i = 0; i < arr.length; i++) buf.add(arr[i]);
            } else {
                for (Object p : (Collection<?>) o) buf.add((Player) p);
            }
        } catch (Exception e) {
            getLogger().log(Level.WARNING, "No se pudo obtener los jugadores conectados:", e);
        }
        return buf;
    }

    private static String color(String s) {
        return s.replaceAll("&([0-9a-fk-orA-FK-OR])", "§$1");
    }
}
