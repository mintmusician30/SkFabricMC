package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.server.level.ServerPlayer;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.Syntax.exprDetailed;

/** Fishing lure enchantment bonus, hooked-entity reeling, and brewing-stand fuel control. Compiled against 26.3; not run in game. */
public final class SkriptFishingBrewingSyntax {
    private SkriptFishingBrewingSyntax() {}

    private static final Set<UUID> LURE = ConcurrentHashMap.newKeySet();
    private static final Map<FishingHook, Boolean> APPLIED = Collections.synchronizedMap(new WeakHashMap<>());

    private static boolean changeLuck(FishingHook hook, int delta) {
        for (Class<?> k = hook.getClass(); k != null; k = k.getSuperclass()) {
            try {
                var f = k.getDeclaredField("luck"); f.setAccessible(true);
                f.setInt(hook, f.getInt(hook) + delta); return true;
            } catch (ReflectiveOperationException | RuntimeException ignored) { }
        }
        return false;
    }
    private static void apply(ServerPlayer p) {
        FishingHook h = p.fishing;
        if (h != null && !APPLIED.containsKey(h) && changeLuck(h, 1)) APPLIED.put(h, Boolean.TRUE);
    }
    private static void removeHookBonus(FishingHook h) {
        if (h != null && APPLIED.remove(h) != null) changeLuck(h, -1);
    }
    private static boolean active(Ctx c) {
        Object hook = c.get("hook");
        if (hook instanceof FishingHook h && APPLIED.containsKey(h)) return true;
        Object pl = c.get("player");
        if (pl instanceof ServerPlayer p) return LURE.contains(p.getUUID()) || (p.fishing != null && APPLIED.containsKey(p.fishing));
        return false;
    }
    private static FishingHook hook(Ctx c) {
        Object h = c.get("hook"); if (h instanceof FishingHook f) return f;
        Object p = c.get("player");
        if (p instanceof ServerPlayer sp && sp.fishing != null) return sp.fishing;
        Object e = c.get("entity");
        return e instanceof ServerPlayer sp2 ? sp2.fishing : null;
    }
    private static Double numField(Ctx c, String name) {
        FishingHook h = hook(c); if (h == null) return null;
        for (Class<?> k = h.getClass(); k != null; k = k.getSuperclass()) {
            try { var f = k.getDeclaredField(name); f.setAccessible(true); Object v = f.get(h); return v instanceof Number n ? n.doubleValue() : null; }
            catch (ReflectiveOperationException | RuntimeException ignored) { }
        }
        return null;
    }
    private static ServerPlayer player(Ctx c, Expr e) {
        if (e != null) { Object o = e.one(c); if (o instanceof ServerPlayer p) return p; }
        Object o = c.get("player"); if (o instanceof ServerPlayer p) return p;
        o = c.get("entity"); return o instanceof ServerPlayer p ? p : null;
    }

    public static void register() {
        effect("apply [the] lure enchantment bonus", (c, a) -> {
            ServerPlayer p = player(c, null);
            if (p == null) throw new SkriptException("No player for the lure enchantment bonus");
            LURE.add(p.getUUID()); apply(p);
        });
        effect("remove [the] lure enchantment bonus", (c, a) -> {
            ServerPlayer p = player(c, null);
            if (p != null) { LURE.remove(p.getUUID()); removeHookBonus(p.fishing); }
            else for (FishingHook h : new ArrayList<>(APPLIED.keySet())) removeHookBonus(h);
        });
        cond("lure enchantment bonus is (applied|active)", (c, a) -> active(c));
        cond("lure enchantment bonus is(n't| not) (applied|active)", (c, a) -> !active(c));

        for (String verb : new String[]{"reel|pull"}) {
            effect("(" + verb + ") in [the] hook[ed] entity", (c, a) -> {
                ServerPlayer p = player(c, null);
                if (p == null || p.fishing == null || p.fishing.getHookedIn() == null || p.fishing.getPlayerOwner() == null) return;
                var target = p.fishing.getHookedIn();
                var d = p.fishing.getPlayerOwner().position().subtract(target.position()).scale(0.1);
                target.setDeltaMovement(target.getDeltaMovement().add(d));
                target.needsSync = true;
            });
        }

        // Brewing stand fuel control (used inside `on brew consume fuel`)
        effect("make [the] brewing stand consume [its|the] fuel", (c, a) -> { c.set("brew-consume", Boolean.TRUE); c.cancelled = false; });
        effect("prevent [the] brewing stand from consuming [its|the] fuel", (c, a) -> { c.set("brew-consume", Boolean.FALSE); c.cancelled = true; });
        cond("[the] brewing stand will consume [the] fuel", (c, a) -> !c.cancelled && !Boolean.FALSE.equals(c.get("brew-consume")));
        cond("[the] brewing stand (will not|won't) consume [the] fuel", (c, a) -> c.cancelled || Boolean.FALSE.equals(c.get("brew-consume")));

        // Real fishing state expressions.
        expr("[the] hook[ed] entity", a -> Expr.fn(c -> {
            FishingHook h = hook(c);
            return h == null ? null : h.getHookedIn();
        }));
        expr("[the] (current|attached) fish[ing] hook[s] of %players%", a -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>();
            for (ServerPlayer p : Mc.players(a[0], c)) if (p.fishing != null) out.add(p.fishing);
            return out;
        }));
        expr("%players%'[s] (current|attached) fish[ing] hook[s]", a -> Expr.fn(c -> {
            List<Object> out = new ArrayList<>();
            for (ServerPlayer p : Mc.players(a[0], c)) if (p.fishing != null) out.add(p.fishing);
            return out;
        }));
        expr("fish[ing] bit(e|ing) [wait] time", a -> Expr.fn(c -> numField(c, "timeUntilLured")));
        exprDetailed("(min:min[imum]|max[imum]) fish[ing] wait[ing] time", (a, src) -> Expr.fn(c -> {
            Double l = numField(c, "timeUntilLured"), hk = numField(c, "timeUntilHooked");
            if (l == null && hk == null) return null;
            if (l == null) return hk; if (hk == null) return l;
            return src.toLowerCase(Locale.ROOT).contains("min") ? Math.min(l, hk) : Math.max(l, hk);
        }));
        expr("(min:min[imum]|max[imum]) fish[ing] approach[ing] angle", a -> Expr.fn(c -> numField(c, "fishAngle")));

        // Event-context expressions for breeding.
        expr("[the] [bred] (offspring|child)", a -> Expr.fn(c -> {
            Object o = c.get("child"); if (o == null) o = c.get("offspring"); if (o == null) o = c.get("entity"); return o;
        }));
        expr("[the] breeder", a -> Expr.fn(c -> {
            Object o = c.get("breeder"); if (o == null) o = c.get("player"); return o;
        }));

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (LURE.isEmpty()) return;
            for (UUID u : new ArrayList<>(LURE)) {
                ServerPlayer p = server.getPlayerList().getPlayer(u);
                if (p == null) { LURE.remove(u); continue; }
                apply(p);
            }
        });
    }
}
