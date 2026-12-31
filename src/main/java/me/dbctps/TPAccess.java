package me.dbctps;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import org.bukkit.entity.Player;

/** Lee y escribe el TP de Dragon Block C. */
final class TPAccess {
    private TPAccess() {}

    /** Tag persistente del jugador, o null si no tiene datos de TP. */
    static Object tag(Player player) throws Exception {
        Object handle = player.getClass().getMethod("getHandle").invoke(player);
        Object forge = handle.getClass().getMethod("getEntityData").invoke(handle);
        Object tag = map(forge).get("PlayerPersisted");
        return tag != null && map(tag).containsKey("jrmcTpint") ? tag : null;
    }

    static int get(Object tag) throws Exception {
        return Integer.parseInt(String.valueOf(map(tag).get("jrmcTpint")));
    }

    static void set(Object tag, int value) throws Exception {
        Method m;
        try {
            m = tag.getClass().getMethod("func_74768_a", String.class, int.class); // nombre en Forge
        } catch (NoSuchMethodException e) {
            m = tag.getClass().getMethod("setInteger", String.class, int.class);
        }
        m.invoke(tag, "jrmcTpint", value);
    }

    private static Map<?, ?> map(Object compound) throws Exception {
        for (Field f : compound.getClass().getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) && Map.class.isAssignableFrom(f.getType())) {
                f.setAccessible(true);
                return (Map<?, ?>) f.get(compound);
            }
        }
        throw new IllegalStateException("No es un NBTTagCompound");
    }
}
