package dev.skfabric.mc;

import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.Bus;
import dev.skfabric.engine.Types;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Creeper;

import java.util.List;
import java.util.Locale;

import static dev.skfabric.engine.Syntax.condDetailed;

/**
 * Pumpkin syntax. These are catalog entries;
 * only exact entries with a concrete implementation are registered here.
 */
public final class PumpkinConditionSyntax {
    private PumpkinConditionSyntax() {}

    public static void register() {
        // condition-159-00 / condition-159-01: event cancellation state.
        condDetailed("[the] event is cancel[l]ed", (c, a, source) -> c.cancelled);
        condDetailed("[the] event (is not|isn't) cancel[l]ed", (c, a, source) -> !c.cancelled);

        // condition-161-00 / condition-161-01: strictly ASCII letters and digits.
        condDetailed("%strings% (is|are) alphanumeric", (c, a, source) -> {
            List<Object> values = a[0].all(c);
            return !values.isEmpty() && values.stream().allMatch(v -> v != null
                    && String.valueOf(v).matches("[A-Za-z0-9]+"));
        });
        condDetailed("%strings% (isn't|is not|aren't|are not) alphanumeric", (c, a, source) -> {
            List<Object> values = a[0].all(c);
            return !values.isEmpty() && values.stream().allMatch(v -> v == null
                    || !String.valueOf(v).matches("[A-Za-z0-9]+"));
        });

        // condition-157-00 / 01: Creeper fuse has started (positive and negative).
        condDetailed("[creeper[s]] %livingentities% ((is|are)|1¦(isn't|is not|aren't|are not)) going to explode",
                (c, a, source) -> creeperState(c, a, source, false));
        // condition-157-01: an active fuse/ignition process is underway.
        condDetailed("[creeper[s]] %livingentities% ((is|are)|1¦(isn't|is not|aren't|are not)) in the (ignition|explosion) process",
                (c, a, source) -> creeperState(c, a, source, false));
        // condition-157-02: explicit vanilla ignited flag.
        condDetailed("creeper[s] %livingentities% ((is|are)|1¦(isn't|is not|aren't|are not)) ignited",
                (c, a, source) -> creeperState(c, a, source, true));

        // condition-158-02 / 03 / 04: loaded scripts and server worlds.
        condDetailed("%scripts/worlds% (is|are)[1:(n't| not)] loaded",
                (c, a, source) -> allLoaded(a[0].all(c), source, true));
        condDetailed("script[s] %scripts% (is|are)[1:(n't| not)] loaded",
                (c, a, source) -> allLoaded(a[0].all(c), source, true));
        condDetailed("world[s] %worlds% (is|are)[1:(n't| not)] loaded",
                (c, a, source) -> allLoaded(a[0].all(c), source, false));

        // condition-158-01: coordinates are chunk coordinates, not block coordinates.
        condDetailed("chunk [at] %number%, %number% (in|of) [world] %world% is[(1¦(n't| not))] loaded",
                (c, a, source) -> {
                    Object world = a[2].one(c);
                    if (!(world instanceof ServerLevel level)) return false;
                    int x = (int) Math.floor(dev.skfabric.mc.Mc.num(a[0], c, 0));
                    int z = (int) Math.floor(dev.skfabric.mc.Mc.num(a[1], c, 0));
                    boolean loaded = level.hasChunkAt(new BlockPos(x * 16, level.getMinY(), z * 16));
                    return source.toLowerCase(Locale.ROOT).contains("n't")
                            || source.toLowerCase(Locale.ROOT).contains(" not ") ? !loaded : loaded;
                });
    }


    private static boolean allLoaded(List<Object> values, String source, boolean allowScripts) {
        if (values.isEmpty() || Mc.server == null) return false;
        boolean negate = source.toLowerCase(Locale.ROOT).contains("n't")
                || source.toLowerCase(Locale.ROOT).contains(" not ");
        for (Object value : values) {
            boolean loaded = false;
            if (value instanceof ServerLevel level) {
                for (ServerLevel candidate : Mc.server.getAllLevels()) {
                    if (candidate == level) { loaded = true; break; }
                }
            } else if (allowScripts && value != null) {
                String name = Types.str(value).replace('\\', '/');
                loaded = Bus.META.containsKey(name);
            }
            if (loaded == negate) return false;
        }
        return true;
    }

    private static boolean creeperState(Ctx c, dev.skfabric.engine.Expr[] args, String source,
                                        boolean explicitIgnited) {
        List<Entity> entities = Mc.entities(args[0], c);
        if (entities.isEmpty()) return false;
        boolean expected = !(source.toLowerCase(Locale.ROOT).contains("isn't")
                || source.toLowerCase(Locale.ROOT).contains("is not")
                || source.toLowerCase(Locale.ROOT).contains("aren't")
                || source.toLowerCase(Locale.ROOT).contains("are not"));
        return entities.stream().allMatch(entity -> entity instanceof Creeper creeper
                && (explicitIgnited ? creeper.isIgnited() : creeper.getSwelling(1.0f) > 0) == expected);
    }
}
