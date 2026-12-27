package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.*;

import static dev.skfabric.engine.Syntax.expr;

/**
 * Real implementations for query-type dead stubs from the build-9 report (they read an event key nobody writes, but the answer is
 * available from live server state). Registered before CoreSyntax.registerFallbacks(), so these win over the old stubs.
 * COMPILED against the 26.3 jars; NOT run in a game.
 */
public final class DeadStubFixesMinecraft {
    private DeadStubFixesMinecraft() {}

    private static Object ipOf(Object o) {
        if (!(o instanceof ServerPlayer p) || p.connection == null) return null;
        Object a = Mc.tryInvoke(p.connection, "getRemoteAddress");
        String s = String.valueOf(a); s = s.startsWith("/") ? s.substring(1) : s;
        int i = s.lastIndexOf(':'); return i > 0 ? s.substring(0, i) : s;
    }
    private static String biomeName(Loc l) {
        var holder = l.level().getBiome(l.pos());
        return holder.unwrapKey().map(k -> k.identifier().getPath()).orElse(null);
    }
    private static Object solidBlock(Loc l, boolean lowest) {
        int x = (int) Math.floor(l.x()), z = (int) Math.floor(l.z());
        if (!lowest) { int y = l.level().getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1; return new Blk(l.level(), new BlockPos(x, y, z)); }
        for (int y = l.level().getMinY(); y < l.level().getMaxY(); y++) {
            BlockPos p = new BlockPos(x, y, z);
            if (!l.level().getBlockState(p).getCollisionShape(l.level(), p).isEmpty()) return new Blk(l.level(), p);
        }
        return null;
    }
    private static List<Object> each(Expr locs, Ctx c, java.util.function.Function<Loc, Object> f) {
        List<Object> out = new ArrayList<>();
        for (Object o : locs.all(c)) { Loc l = Mc.locOf(o); if (l == null) throw new SkriptException("Expected a location"); Object r = f.apply(l); if (r != null) out.add(r); }
        return out;
    }

    public static void register() {
        Types.resolver("attributetype|attributetypes", t -> Mc.holder(BuiltInRegistries.ATTRIBUTE, t));

        // 20/21: IP address of a player / of the event's player
        expr("%players%'[s] IP[s][( |-)address[es]]", a -> c -> { List<Object> out = new ArrayList<>(); for (Object p : a[0].all(c)) { Object ip = ipOf(p); if (ip != null) out.add(ip); } return out; });
        expr("IP[( |-)address]", a -> Expr.fn(c -> ipOf(c.get("player"))));

        // 32: biome at a location
        expr("%locations%'[s] biome", a -> c -> each(a[0], c, DeadStubFixesMinecraft::biomeName));

        // 37/38: highest / lowest solid block
        expr("[the] (highest|:lowest) [solid] block (at|of) %locations%", a -> c -> each(a[0], c, l -> solidBlock(l, false)));
        expr("%locations%'[s] (highest|:lowest) [solid] block", a -> c -> each(a[0], c, l -> solidBlock(l, false)));
        expr("[the] lowest [solid] block (at|of) %locations%", a -> c -> each(a[0], c, l -> solidBlock(l, true)));
        expr("%locations%'[s] lowest [solid] block", a -> c -> each(a[0], c, l -> solidBlock(l, true)));

        // 39: server command list
        expr("[the] [sent] [server] command[s] list", a -> c -> {
            List<Object> out = new ArrayList<>();
            if (Mc.server != null) for (var n : Mc.server.getCommands().getDispatcher().getRoot().getChildren()) out.add(n.getName());
            Collections.sort((List) out); return out;
        });

        // 47: current TPS estimate from the average tick time
        expr("[the] tps", a -> Expr.fn(c -> {
            if (Mc.server == null) return null;
            double mspt = Mc.server.getAverageTickTimeNanos() / 1_000_000.0;
            return Math.min(20.0, mspt <= 0 ? 20.0 : 1000.0 / mspt);
        }));

        // 62: the server white list (names)
        expr("[the] white[ ]list", a -> c -> Mc.server == null ? new ArrayList<>() : new ArrayList<Object>(Arrays.asList(Mc.server.getPlayerList().getWhiteListNames())));

        // 76: chunk at a location
        expr("%locations%'[s] chunk[s]", a -> c -> each(a[0], c, l -> l.level().getChunkAt(l.pos())));

        // 79: every block type (as items; air and block-less items are skipped)
        expr("every block[[ ]type]", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (var b : BuiltInRegistries.BLOCK) if (!b.defaultBlockState().isAir()) out.add(new ItemStack(b.asItem()));
            return out;
        });

        // 64: how fast a player breaks a block
        expr("%block%'[s] break speed[s] [for %players%]", a -> c -> {
            Object bo = a[0].one(c); if (!(bo instanceof Blk b)) throw new SkriptException("Expected a block");
            BlockState st = b.state();
            if (a[1] == null) return new ArrayList<Object>(List.of((double) st.getDestroySpeed(b.level(), b.pos())));
            List<Object> out = new ArrayList<>(); for (Object p : a[1].all(c)) if (p instanceof ServerPlayer sp) out.add((double) sp.getDestroySpeed(st)); return out;
        });

        // 56: the arrow ready to be shot / the bow being drawn by the event's player
        expr("[the] (readied|selected|drawn) (:arrow|bow)", a -> Expr.fn(c -> {
            Object o = c.get("player") != null ? c.get("player") : c.get("entity");
            if (!(o instanceof LivingEntity l) || !l.isUsingItem()) return null;
            ItemStack bow = l.getUseItem();
            return l instanceof net.minecraft.world.entity.player.Player p ? p.getProjectile(bow) : bow;
        }));

        // 10: an attribute value of entities
        expr("%entities%'[s] %attributetype% [(1:(total|final|modified))] attribute [value]", a -> c -> {
            Object type = a[1].one(c); List<Object> out = new ArrayList<>();
            if (!(type instanceof net.minecraft.core.Holder<?> h)) throw new SkriptException("Unknown attribute type");
            @SuppressWarnings("unchecked") var attr = (net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute>) h;
            for (Object e : a[0].all(c)) if (e instanceof LivingEntity l && l.getAttribute(attr) != null) out.add(l.getAttributeValue(attr));
            return out;
        });
    }
}
