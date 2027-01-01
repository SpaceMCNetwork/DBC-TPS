package me.dbctps;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import org.bukkit.entity.Player;

/**
 * Lee y escribe el TP de Dragon Block C.
 * Los Method/Field de reflexion se resuelven una sola vez y se reutilizan.
 */
final class TPAccess {
    private static final String KEY = "jrmcTpint";

    private static Class<?> playerClass;
    private static Method getHandle;
    private static Class<?> handleClass;
    private static Method getEntityData;
    private static Field mapField;
    private static Method setInt;

    private TPAccess() {}

    /** Tag persistente del jugador, o null si no tiene datos de TP. */
    static Object tag(Player player) throws Exception {
        Class<?> pc = player.getClass();
        if (pc != playerClass) {
            getHandle = pc.getMethod("getHandle");
            playerClass = pc;
        }
        Object handle = getHandle.invoke(player);
        Class<?> hc = handle.getClass();
        if (hc != handleClass) {
            getEntityData = hc.getMethod("getEntityData");
            handleClass = hc;
        }
        Object forge = getEntityData.invoke(handle);
        Object tag = map(forge).get("PlayerPersisted");
        return tag != null && map(tag).containsKey(KEY) ? tag : null;
    }

    static int get(Object tag) throws Exception {
        return Integer.parseInt(String.valueOf(map(tag).get(KEY)));
    }

    static void set(Object tag, int value) throws Exception {
        Method m = setInt;
        if (m == null || !m.getDeclaringClass().isInstance(tag)) {
            try {
                m = tag.getClass().getMethod("func_74768_a", String.class, int.class); // nombre en Forge
            } catch (NoSuchMethodException e) {
                m = tag.getClass().getMethod("setInteger", String.class, int.class);
            }
            setInt = m;
        }
        m.invoke(tag, KEY, value);
    }

    private static Map<?, ?> map(Object compound) throws Exception {
        Field f = mapField;
        if (f == null || !f.getDeclaringClass().isInstance(compound)) {
            f = null;
            for (Field c : compound.getClass().getDeclaredFields()) {
                if (!Modifier.isStatic(c.getModifiers()) && Map.class.isAssignableFrom(c.getType())) {
                    c.setAccessible(true);
                    f = c;
                    break;
                }
            }
            if (f == null) throw new IllegalStateException("No es un NBTTagCompound");
            mapField = f;
        }
        return (Map<?, ?>) f.get(compound);
    }
}
