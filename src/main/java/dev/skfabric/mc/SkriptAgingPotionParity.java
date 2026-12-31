package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/** Age locking (checked every tick), last attacking player, potion effect values and settable chat message/format. */
public final class SkriptAgingPotionParity {
    private SkriptAgingPotionParity() {}

    private static final Map<UUID, Integer> LOCKED = new HashMap<>();

    private static void lock(Expr who, Ctx c, boolean on) {
        for (Entity e : Mc.entities(who, c)) if (e instanceof AgeableMob m) { if (on) LOCKED.put(m.getUUID(), m.getAge()); else LOCKED.remove(m.getUUID()); }
    }

    @SuppressWarnings("unchecked")
    private static MobEffectInstance makeEffect(Object type, Expr tier, Expr span, boolean infinite, boolean ambient, Ctx c) {
        if (!(type instanceof Holder<?> h)) return null;
        int amp = tier == null ? 0 : (int) Math.max(0, Types.toNum(tier.one(c)) - 1);
        int ticks = infinite ? -1 : span == null ? 600 : (int) Mc.ticksOf(span.one(c), 0);
        return new MobEffectInstance((Holder<MobEffect>) h, ticks, amp, ambient, true);
    }

    private static Expr ctxValue(String key) {
        return new Expr() {
            @Override public List<Object> all(Ctx c) { Object v = c.get(key); return v == null ? List.of() : List.of(v); }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) { c.set(key, m == Mode.DELETE || v.isEmpty() ? "" : Types.str(v.get(0))); }
        };
    }

    public static void register() {
        effect("lock age of %livingentities%", (c, a) -> lock(a[0], c, true));
        effect("prevent aging of %livingentities%", (c, a) -> lock(a[0], c, true));
        effect("prevent %livingentities% from aging", (c, a) -> lock(a[0], c, true));
        effect("unlock age of %livingentities%", (c, a) -> lock(a[0], c, false));
        effect("allow aging of %livingentities%", (c, a) -> lock(a[0], c, false));
        effect("allow %livingentities% to age", (c, a) -> lock(a[0], c, false));

        expr("[the] last player[s] (who|that) attacked %entities%", a -> c -> { List<Object> out = new ArrayList<>(); for (Entity e : Mc.entities(a[0], c)) if (e instanceof LivingEntity l && l.getLastHurtByPlayer() != null) out.add(l.getLastHurtByPlayer()); return out; });
        expr("[the] last player[s] to attack %entities%", a -> c -> { List<Object> out = new ArrayList<>(); for (Entity e : Mc.entities(a[0], c)) if (e instanceof LivingEntity l && l.getLastHurtByPlayer() != null) out.add(l.getLastHurtByPlayer()); return out; });

        expr("[a[n]] [ambient] potion effect of %statuseffect%[ [of tier] %-number%][ for %-timespan%]", a -> Expr.fn(c -> makeEffect(a[0].one(c), a[1], a[2], false, false, c)));
        expr("[a[n]] (infinite|permanent) [ambient] potion effect of %statuseffect%[ [of tier] %-number%]", a -> Expr.fn(c -> makeEffect(a[0].one(c), a[1], null, true, false, c)));
        for (String pp : new String[]{"[a[n]] (infinite|permanent) [:ambient] %potioneffecttype% [[of tier] %-number%] [potion [effect]]", "[a[n]] (infinite|permanent) [:ambient] %potioneffecttype% [[of tier] %-number%] [potion [effect]] "}) {
            Syntax.exprDetailed(pp, (a, src) -> Expr.fn(c -> makeEffect(a[0].one(c), a[1], null, true, src.toLowerCase(java.util.Locale.ROOT).contains("ambient"), c)));
        }
        expr("[a[n]] potion effect [of %-statuseffect%] (from|using|based on) %objects%", a -> Expr.fn(c -> {
            Object src = a[1].one(c); if (!(src instanceof MobEffectInstance i)) return null;
            if (a[0] == null || !(a[0].one(c) instanceof Holder<?> h)) return new MobEffectInstance(i);
            @SuppressWarnings("unchecked") Holder<MobEffect> t = (Holder<MobEffect>) h; return new MobEffectInstance(t, i.getDuration(), i.getAmplifier(), i.isAmbient(), i.isVisible()); }));

        expr("[the] [chat( |-)]message", a -> ctxValue("message"));
        expr("[the] (message|chat) format[ting]", a -> ctxValue("format"));
    }

    public static void registerHooks() {
        ServerTickEvents.END_SERVER_TICK.register(s -> {
            if (LOCKED.isEmpty()) return;
            var it = LOCKED.entrySet().iterator();
            while (it.hasNext()) {
                var en = it.next(); Entity found = null;
                for (ServerLevel w : s.getAllLevels()) { found = w.getEntity(en.getKey()); if (found != null) break; }
                if (found instanceof AgeableMob m) m.setAge(en.getValue()); else if (found == null) { /* unloaded: keep lock until it returns */ } else it.remove();
            }
        });
    }
}
