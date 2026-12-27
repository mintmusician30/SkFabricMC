package dev.skfabric.mc;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.WeakHashMap;

/** Detects beacon activation/deactivation by watching the private `levels` field after each tick (0 = inactive). Fields verified against the 26.3 jar. */
public final class BeaconTracker {
    private BeaconTracker() {}
    private static final Map<Object, Integer> LAST = new WeakHashMap<>();
    private static Field levels;

    public static void after(Object beacon) {
        if (!dev.skfabric.engine.Bus.has("beacon activate") && !dev.skfabric.engine.Bus.has("beacon deactivate") && !dev.skfabric.engine.Bus.has("beacon toggle")) return;
        try {
            if (levels == null) { levels = beacon.getClass().getDeclaredField("levels"); levels.setAccessible(true); }
            int now = levels.getInt(beacon);
            Integer was = LAST.put(beacon, now);
            if (was == null || (was > 0) == (now > 0)) return;
            String ev = now > 0 ? "beacon activate" : "beacon deactivate";
            McHooks.fire(ev, beacon, "levels", (double) now);
            McHooks.fire("beacon toggle", beacon, "levels", (double) now, "active", now > 0);
        } catch (ReflectiveOperationException e) { /* field moved: beacon activation events stay silent */ }
    }
}
