package me.dbctps;

import java.lang.reflect.Array;
import java.lang.reflect.Field;
import java.util.HashMap;
import java.util.Map;
import org.bukkit.Location;
import org.bukkit.entity.Player;

/**
 * Bossbar para 1.7.10: se envia al cliente un Ender Dragon falso bajo el jugador.
 * No existe en el mundo del servidor. Usa los nombres de Forge en ejecucion.
 */
class BossBar {
    private final Map<Player, Integer> shown = new HashMap<Player, Integer>();

    void show(Player player, String text, float fraction) throws Exception {
        hide(player);
        Object world = player.getWorld().getClass().getMethod("getHandle").invoke(player.getWorld());
        Class<?> worldClass = Class.forName("net.minecraft.world.World", true, world.getClass().getClassLoader());
        ClassLoader cl = worldClass.getClassLoader();
        Class<?> dragonClass = Class.forName("net.minecraft.entity.boss.EntityDragon", true, cl);
        Object dragon = dragonClass.getConstructor(worldClass).newInstance(world);
        Location l = player.getLocation();
        dragonClass.getMethod("func_70107_b", double.class, double.class, double.class)
                .invoke(dragon, l.getX(), l.getY() - 300, l.getZ());
        dragonClass.getMethod("func_94058_c", String.class)
                .invoke(dragon, text.length() > 64 ? text.substring(0, 64) : text);
        dragonClass.getMethod("func_82142_c", boolean.class).invoke(dragon, true);
        dragonClass.getMethod("func_70606_j", float.class)
                .invoke(dragon, Math.max(1F, Math.min(1F, fraction) * 200F));
        Class<?> living = Class.forName("net.minecraft.entity.EntityLivingBase", true, cl);
        send(player, Class.forName("net.minecraft.network.play.server.S0FPacketSpawnMob", true, cl)
                .getConstructor(living).newInstance(dragon));
        shown.put(player, (Integer) dragonClass.getMethod("func_145782_y").invoke(dragon));
    }

    void hide(Player player) throws Exception {
        Integer id = shown.remove(player);
        if (id == null) return;
        Object handle = player.getClass().getMethod("getHandle").invoke(player);
        Object ids = Array.newInstance(int.class, 1);
        Array.setInt(ids, 0, id);
        send(player, Class.forName("net.minecraft.network.play.server.S13PacketDestroyEntities", true,
                handle.getClass().getClassLoader()).getConstructor(int[].class).newInstance(ids));
    }

    void forgetOffline(java.util.Collection<Player> online) {
        shown.keySet().retainAll(online);
    }

    private void send(Player player, Object packet) throws Exception {
        Object handle = player.getClass().getMethod("getHandle").invoke(player);
        Field f = handle.getClass().getField("field_71135_a"); // conexion del jugador
        Object connection = f.get(handle);
        Class<?> packetClass = Class.forName("net.minecraft.network.Packet", true,
                packet.getClass().getClassLoader());
        connection.getClass().getMethod("func_147359_a", packetClass).invoke(connection, packet);
    }
}
