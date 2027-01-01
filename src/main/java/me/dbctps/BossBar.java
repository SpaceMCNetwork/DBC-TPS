package me.dbctps;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Bossbar para 1.7.10: se envia al cliente un Ender Dragon falso bajo el jugador.
 * No existe en el mundo del servidor. Usa los nombres de Forge en ejecucion.
 *
 * Optimizacion: la reflexion se resuelve una vez y el dragon se reutiliza por jugador
 * (mismo id de entidad), en lugar de construir un EntityDragon con todas sus partes
 * cada segundo.
 */
class BossBar {
    /** Estado del dragon falso de un jugador. */
    private static final class Shown {
        Object dragon;
        Object world; // mundo (handle) con el que se construyo el dragon
        int id;
    }

    private final Map<Player, Shown> shown = new HashMap<Player, Shown>();

    // Reflexion resuelta una sola vez
    private Class<?> playerClass;
    private Method playerGetHandle;
    private Field connectionField;
    private Method sendPacket;
    private Method worldGetHandle;
    private Constructor<?> dragonCtor;
    private Method setPos, setName, setInvisible, setHealth, getId;
    private Constructor<?> spawnCtor;
    private Constructor<?> destroyCtor;

    /** Envia (o reemplaza) la bossbar. health va de 1 a 200. */
    void show(Player player, String text, float health) throws Exception {
        init(player);
        Object handle = playerGetHandle.invoke(player);
        Object world = worldGetHandle.invoke(player.getWorld());
        Shown s = shown.get(player);
        if (s != null) {
            destroy(handle, s.id); // el cliente quita el anterior antes de recibir el nuevo
            if (s.world != world) { // cambio de mundo: dragon nuevo
                s = null;
                shown.remove(player);
            }
        }
        if (s == null) {
            s = new Shown();
            s.dragon = dragonCtor.newInstance(world);
            s.world = world;
            s.id = (Integer) getId.invoke(s.dragon);
            setInvisible.invoke(s.dragon, true);
            shown.put(player, s);
        }
        Location l = player.getLocation();
        setPos.invoke(s.dragon, l.getX(), l.getY() - 300, l.getZ());
        setName.invoke(s.dragon, text);
        setHealth.invoke(s.dragon, health);
        send(handle, spawnCtor.newInstance(s.dragon));
    }

    void hide(Player player) throws Exception {
        Shown s = shown.remove(player);
        if (s == null) return;
        init(player);
        destroy(playerGetHandle.invoke(player), s.id);
    }

    /** true si hay alguna bossbar mostrada (para no recorrer jugadores sin necesidad). */
    boolean any() {
        return !shown.isEmpty();
    }

    void forgetOffline(Collection<Player> online) {
        if (shown.isEmpty()) return;
        for (Iterator<Player> it = shown.keySet().iterator(); it.hasNext();) {
            if (!online.contains(it.next())) it.remove();
        }
    }

    private void destroy(Object handle, int id) throws Exception {
        Object ids = Array.newInstance(int.class, 1);
        Array.setInt(ids, 0, id);
        send(handle, destroyCtor.newInstance(ids));
    }

    private void send(Object handle, Object packet) throws Exception {
        sendPacket.invoke(connectionField.get(handle), packet);
    }

    private void init(Player player) throws Exception {
        if (player.getClass() == playerClass && dragonCtor != null) return;
        Class<?> pc = player.getClass();
        Method getHandle = pc.getMethod("getHandle");
        Object handle = getHandle.invoke(player);
        Object world = player.getWorld().getClass().getMethod("getHandle").invoke(player.getWorld());
        Class<?> worldClass = Class.forName("net.minecraft.world.World", true, world.getClass().getClassLoader());
        ClassLoader cl = worldClass.getClassLoader();
        Class<?> dragonClass = Class.forName("net.minecraft.entity.boss.EntityDragon", true, cl);
        Class<?> living = Class.forName("net.minecraft.entity.EntityLivingBase", true, cl);
        Class<?> packetClass = Class.forName("net.minecraft.network.Packet", true, cl);

        Field conn = handle.getClass().getField("field_71135_a"); // conexion del jugador
        Method send = conn.get(handle).getClass().getMethod("func_147359_a", packetClass);
        Constructor<?> spawn = Class.forName("net.minecraft.network.play.server.S0FPacketSpawnMob", true, cl)
                .getConstructor(living);
        Constructor<?> destroy = Class.forName("net.minecraft.network.play.server.S13PacketDestroyEntities", true,
                handle.getClass().getClassLoader()).getConstructor(int[].class);
        Constructor<?> ctor = dragonClass.getConstructor(worldClass);
        Method pos = dragonClass.getMethod("func_70107_b", double.class, double.class, double.class);
        Method name = dragonClass.getMethod("func_94058_c", String.class);
        Method invisible = dragonClass.getMethod("func_82142_c", boolean.class);
        Method health = dragonClass.getMethod("func_70606_j", float.class);
        Method id = dragonClass.getMethod("func_145782_y");

        // Se asigna todo al final: si algo falla arriba, no queda a medias
        worldGetHandle = player.getWorld().getClass().getMethod("getHandle");
        playerGetHandle = getHandle;
        connectionField = conn;
        sendPacket = send;
        spawnCtor = spawn;
        destroyCtor = destroy;
        setPos = pos;
        setName = name;
        setInvisible = invisible;
        setHealth = health;
        getId = id;
        dragonCtor = ctor;
        playerClass = pc;
    }
}
