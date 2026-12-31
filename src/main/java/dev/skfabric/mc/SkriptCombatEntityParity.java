package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.fish.Pufferfish;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/** Fishing hooks and damage sources. */
public final class SkriptCombatEntityParity {
    private SkriptCombatEntityParity() {}

    private static Object field(Object o, String n) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) { try { var f = k.getDeclaredField(n); f.setAccessible(true); return f.get(o); } catch (ReflectiveOperationException | RuntimeException e) { /* next */ } }
        return null;
    }

    private static DamageSource source(Object type, Entity direct, Entity causing, Vec3 at) {
        if (Mc.server == null) return null;
        String s = Types.str(type).trim().toLowerCase(java.util.Locale.ROOT).replace(' ', '_');
        Identifier id = Identifier.tryParse(s.contains(":") ? s : "minecraft:" + s); if (id == null) return null;
        var reg = Mc.server.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE);
        Holder<DamageType> h = reg.get(ResourceKey.create(Registries.DAMAGE_TYPE, id)).orElse(null);
        if (h == null) return null;
        return at != null ? new DamageSource(h, at) : new DamageSource(h, direct, causing);
    }

    public static void register() {
        // ---- fishing
        add("hooked entity|hook entity", o -> o instanceof FishingHook h ? h.getHookedIn() : null, null);
        add("fish hook state|fishing hook state|hook state|hooked state", o -> o instanceof FishingHook h && field(h, "currentState") != null ? field(h, "currentState").toString().toLowerCase(java.util.Locale.ROOT).replace('_', ' ') : null, null);
        add("puff state", o -> o instanceof Pufferfish p ? (Object) (double) p.getPuffState() : null, (o, v) -> { if (o instanceof Pufferfish p && v != null) p.setPuffState((int) Math.max(0, Math.min(2, Types.toNum(v)))); });
        add("current fishing hook|attached fishing hook|fishing hook|fishing hooks|current fish hook|attached fish hook|fish hook", o -> o instanceof ServerPlayer p ? p.fishing : null, null);
        effect("pull in hooked entit(y|ies) of %entities%", (c, a) -> {
            for (Entity e : Mc.entities(a[0], c)) if (e instanceof FishingHook h && h.getHookedIn() != null && h.getPlayerOwner() != null) {
                Entity target = h.getHookedIn(); Vec3 d = h.getPlayerOwner().position().subtract(target.position()).scale(0.1);
                target.setDeltaMovement(target.getDeltaMovement().add(d)); target.needsSync = true; }
        });

        // ---- damage sources
        expr("[a[n]] [new] damage source (of|from) %objects%[ caused by %-entity%][ directly (by|from) %-entity%][ at %-location%]", a -> Expr.fn(c -> {
            Mc.Loc l = a[3] == null ? null : Mc.locOf(a[3].one(c));
            return source(a[0].one(c), a[2] == null ? null : (Entity) a[2].one(c), a[1] == null ? null : (Entity) a[1].one(c), l == null ? null : new Vec3(l.x(), l.y(), l.z())); }));
        expr("[a[n]] custom damage source[ (with|using) [the|a[n]] [damage type [of]] %-objects%]", a -> Expr.fn(c -> source(a[0] == null ? "generic" : a[0].one(c), null, null, null)));
        add("causing entity", o -> o instanceof DamageSource d ? d.getEntity() : null, null);
        add("direct entity", o -> o instanceof DamageSource d ? d.getDirectEntity() : null, null);
        add("damage type", o -> o instanceof DamageSource d ? d.getMsgId() : null, null);
        add("damage location", o -> { if (!(o instanceof DamageSource d) || d.getSourcePosition() == null || Mc.server == null) return null; Vec3 p = d.getSourcePosition(); return new Mc.Loc(Mc.server.overworld(), p.x, p.y, p.z, 0f, 0f); }, null);
        add("food exhaustion", o -> o instanceof DamageSource d ? (Object) (double) d.getFoodExhaustion() : null, null);
        add("scales with difficulty|difficulty scaling", o -> o instanceof DamageSource d ? (Object) d.scalesWithDifficulty() : null, null);
        effect("[skbee|le] damage %entities% by %number% (with|using) %damagesource%", (c, a) -> {
            Object s = a[2].one(c); if (!(s instanceof DamageSource d)) return; float amt = (float) Types.toNum(a[1].one(c));
            for (Entity e : Mc.entities(a[0], c)) if (e.level() instanceof ServerLevel w) e.hurtServer(w, d, amt);
        });
        cond("%damagesources% (is|are) indirect", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof DamageSource d && !d.isDirect())) return false; return !l.isEmpty(); });
        cond("%damagesources% (is|are) scaled with difficulty", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof DamageSource d && d.scalesWithDifficulty())) return false; return !l.isEmpty(); });
        cond("%damagesources% (was|were) ([:in]directly caused|caused [:in]directly)", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof DamageSource d && d.isDirect())) return false; return !l.isEmpty(); });
        cond("%damagesources% ((does|do) scale|scales) damage with difficulty", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof DamageSource d && d.scalesWithDifficulty())) return false; return !l.isEmpty(); });
        cond("%damagesources% (do not|don't|does not|doesn't) scale damage with difficulty", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof DamageSource d && !d.scalesWithDifficulty())) return false; return !l.isEmpty(); });
        cond("%damagesources% (was not|wasn't|were not|weren't) ([:in]directly caused|caused [:in]directly)", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof DamageSource d && d.isDirect())) return false; return !l.isEmpty(); });
    }
}
