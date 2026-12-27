package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.advancements.AdvancementHolder;
import java.util.Collection;

import static dev.skfabric.engine.Syntax.event;

/**
 * Events fed by mixins (see dev.skfabric.mixin.*EventMixin). Every handler returns true when a script cancelled the event, so the
 * mixin can cancel the vanilla behaviour. All handlers are no-ops (and cheap) when no script listens for the event.
 */
public final class SkriptMixinEvents {
    private SkriptMixinEvents() {}

    public static void register() {
        event("player pickup xp orb", "player pickup (experience|xp) [orb]", null);
        event("entity struck by lightning", "entity (zap|struck by lightning)", null);
        event("player exhaustion", "player exhaustion", null);
        event("entity dye", "entity dye", null);
        event("entity enter love mode", "[entity] enter[s] love mode", null);
        event("entity enter love mode", "[entity] love mode [enter]", null);
        event("player spawn change", "player spawn change", null);
        event("player statistic increment", "player statistic increment", null);
        event("entity potion effect", "entity potion effect [modif[y|ication]]", null);
        event("player advancement done", "[player] advancement done", null);
        event("recipe discover", "recipe discover[y]", null);
        event("player item cooldown", "player item cooldown", null);
        event("player item cooldown", "player item group cooldown", null);
        event("player custom payload", "[player] custom (click|payload)", null);
        event("player recipe book click", "[player] recipe book click", null);
        event("block damage abort", "block damage abort", null);
        event("world border bounds change", "world[ ]border [bounds] chang(e|ing)", null);
        event("world border center change", "world[ ]border center chang(e|ing)", null);
        alias("unleash", "entity unleash");
        alias("leash", "player leash entity");
        alias("item pickup", "player attempt item pickup");
        alias("spawn", "pre [creature] spawn[ing] [of %entitydatas%]");
    }

    /** Registers an extra wording for an already-registered event, reusing that event's filter. */
    private static void alias(String existing, String pattern) {
        try {
            var f = Syntax.class.getDeclaredField("EVT"); f.setAccessible(true);
            for (Object e : (java.util.List<?>) f.get(null)) {
                var comps = e.getClass().getRecordComponents(); var name = comps[0].getAccessor(); name.setAccessible(true);
                if (!existing.equals(name.invoke(e))) continue;
                var flt = comps[2].getAccessor(); flt.setAccessible(true);
                event(existing, pattern, (Syntax.Flt) flt.invoke(e));
                return;
            }
        } catch (ReflectiveOperationException | RuntimeException ex) { /* alias is optional */ }
        event(existing, pattern, null);
    }

    private static boolean fire(String ev, java.util.function.Consumer<Ctx> fill) { return Bus.has(ev) && Bus.fire(ev, fill).cancelled; }

    public static boolean xpPickup(ExperienceOrb orb, Player player) {
        return player instanceof ServerPlayer p && fire("player pickup xp orb", c -> c.set("player", p).set("entity", orb).set("experience", (double) orb.getValue()).set("world", Mc.lvl(p)));
    }
    public static void lightning(Entity e, LightningBolt bolt) { fire("entity struck by lightning", c -> c.set("entity", e).set("lightning", bolt).set("world", Mc.lvl(e))); }
    public static boolean exhaustion(Player player, float amount) {
        return player instanceof ServerPlayer p && fire("player exhaustion", c -> c.set("player", p).set("exhaustion", (double) amount).set("world", Mc.lvl(p)));
    }
    public static boolean dye(Entity e, DyeColor color) { return fire("entity dye", c -> c.set("entity", e).set("color", color.getName()).set("world", Mc.lvl(e))); }
    public static void love(Entity e, Player cause) { fire("entity enter love mode", c -> { c.set("entity", e).set("world", Mc.lvl(e)); if (cause != null) c.set("player", cause); }); }
    public static boolean spawnChange(ServerPlayer p) { return fire("player spawn change", c -> c.set("player", p).set("world", Mc.lvl(p))); }
    public static void statistic(Player player, Stat<?> stat, int value) {
        if (player instanceof ServerPlayer p) fire("player statistic increment", c -> c.set("player", p).set("statistic", stat.getValue().toString()).set("value", (double) value).set("world", Mc.lvl(p)));
    }
    public static void advancement(ServerPlayer p, AdvancementHolder holder) {
        if (Bus.has("player advancement done") && p.getAdvancements().getOrStartProgress(holder).isDone())
            fire("player advancement done", c -> c.set("player", p).set("advancement", holder.id().toString()).set("world", Mc.lvl(p)));
    }
    public static void recipes(ServerPlayer p, Collection<?> recipes) {
        if (!recipes.isEmpty()) fire("recipe discover", c -> c.set("player", p).set("amount", (double) recipes.size()).set("world", Mc.lvl(p)));
    }
    public static void itemCooldown(ServerPlayer p, String group, int ticks) {
        fire("player item cooldown", c -> c.set("player", p).set("cooldown group", group).set("cooldown", new Types.Timespan(ticks)).set("world", Mc.lvl(p)));
    }
    public static void customPayload(Object listener, String channel) {
        if (listener instanceof net.minecraft.server.network.ServerGamePacketListenerImpl g)
            fire("player custom payload", c -> c.set("player", g.player).set("channel", channel).set("world", Mc.lvl(g.player)));
    }
    public static void recipeClick(ServerPlayer p) { fire("player recipe book click", c -> c.set("player", p).set("world", Mc.lvl(p))); }
    public static void blockDamageAbort(ServerPlayer p, net.minecraft.core.BlockPos pos) {
        fire("block damage abort", c -> c.set("player", p).set("block", new Mc.Blk(Mc.lvl(p), pos)).set("world", Mc.lvl(p)));
    }
    public static void border(net.minecraft.world.level.border.WorldBorder b, boolean center) {
        String ev = center ? "world border center change" : "world border bounds change";
        fire(ev, c -> c.set("world border", b).set("size", b.getSize()).set("center x", b.getCenterX()).set("center z", b.getCenterZ()));
    }
    public static boolean effect(LivingEntity e, MobEffectInstance inst) {
        return fire("entity potion effect", c -> c.set("entity", e).set("potion effect", inst).set("action", "added").set("world", Mc.lvl(e)));
    }
}
