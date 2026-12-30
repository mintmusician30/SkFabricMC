package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundClearTitlesPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import static dev.skfabric.engine.Syntax.effect;

/** Skript effect wordings that SkFabric lacked: cure, apply/afflict, adult/baby, clear titles, kick reasons. */
public final class SkriptEffectParity {
    private SkriptEffectParity() {}

    @SuppressWarnings("unchecked")
    private static void give(Expr who, Ctx c, Holder<MobEffect> eff, int amp, int ticks) {
        for (Entity e : Mc.entities(who, c)) if (e instanceof LivingEntity l) l.addEffect(new MobEffectInstance(eff, ticks, Math.max(0, amp)));
    }
    @SuppressWarnings("unchecked")
    private static void apply(Expr eff, Expr who, Expr span, Ctx c) {
        int dur = span == null ? 600 : (int) Mc.ticksOf(span.one(c), 0);
        for (Object o : eff.all(c)) {
            if (o instanceof MobEffectInstance inst) { for (Entity e : Mc.entities(who, c)) if (e instanceof LivingEntity l) l.addEffect(new MobEffectInstance(inst)); }
            else if (o instanceof Holder<?> h && h.value() instanceof MobEffect) give(who, c, (Holder<MobEffect>) h, 0, dur);
            else throw new SkriptException("Expected a potion effect, got " + Types.str(o));
        }
    }
    private static void age(Expr who, Ctx c, boolean baby) {
        for (Entity e : Mc.entities(who, c)) if (e instanceof AgeableMob m) m.setAge(baby ? -24000 : 0);
    }

    public static void register() {
        effect("(cure|unpoison) %livingentities%[ (from|of) poison]", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) if (e instanceof LivingEntity l) l.removeEffect(MobEffects.POISON); });
        effect("(affect|afflict) %livingentities% with %statuseffect%[ for %-timespan%]", (c, a) -> apply(a[1], a[0], a[2], c));
        effect("(apply|grant) %statuseffect% to %livingentities%[ for %-timespan%]", (c, a) -> apply(a[0], a[1], a[2], c));
        for (String ap : new String[]{"(apply|grant) %statuseffect% [of tier] %number% to %livingentities% for %timespan%", "(apply|grant) %statuseffect% [of tier] %number% to %livingentities%"})
            effect(ap, (c, a) -> {
                int amp = Math.max(0, (int) Mc.num(a[1], c, 1) - 1);
                int dur = a.length > 3 && a[3] != null ? (int) Mc.ticksOf(a[3].one(c), 0) : 600;
                for (Object s : a[0].all(c)) if (s instanceof Holder<?> h && h.value() instanceof MobEffect) {
                    for (Entity e : Mc.entities(a[2], c)) if (e instanceof LivingEntity l) l.addEffect(new MobEffectInstance((Holder<MobEffect>) h, dur, amp));
                }
            });

        effect("make %livingentities% [a[n]] adult", (c, a) -> age(a[0], c, false));
        effect("make %livingentities% [a[n]] (baby|child)", (c, a) -> age(a[0], c, true));
        effect("force %livingentities% to be[come] a[n] adult", (c, a) -> age(a[0], c, false));
        effect("force %livingentities% to be[come] a[n] (baby|child)", (c, a) -> age(a[0], c, true));

        effect("(clear|delete) [the] title[s] of %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(new ClientboundClearTitlesPacket(false)); });
        effect("reset [the] title[s] of %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(new ClientboundClearTitlesPacket(true)); });
        effect("(clear|delete) [the] %players%'[s] title[s]", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(new ClientboundClearTitlesPacket(false)); });
        effect("reset [the] %players%'[s] title[s]", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(new ClientboundClearTitlesPacket(true)); });

        effect("kick %players% (by reason of|because [of]|on account of|due to) %string%", (c, a) -> {
            Component r = Mc.text(Mc.str(a[1], c));
            for (ServerPlayer p : Mc.players(a[0], c)) p.connection.disconnect(r);
        });
    }
}
