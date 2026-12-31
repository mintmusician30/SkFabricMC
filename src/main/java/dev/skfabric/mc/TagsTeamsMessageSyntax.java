package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.scores.PlayerTeam;

import java.util.*;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.effectDetailed;
import static dev.skfabric.engine.Syntax.expr;

/** Minecraft tags (as id strings), warning-suppression directives, subtitles, component messages, team state, damage causes. Compiled against 26.3; not run in game. */
public final class TagsTeamsMessageSyntax {
    private TagsTeamsMessageSyntax() {}

    private static boolean all(Expr e, Ctx c, Predicate<Object> p) { List<Object> l = e.all(c); if (l.isEmpty()) return false; for (Object o : l) if (!p.test(o)) return false; return true; }
    private static boolean none(Expr e, Ctx c, Predicate<Object> p) { List<Object> l = e.all(c); if (l.isEmpty()) return false; for (Object o : l) if (p.test(o)) return false; return true; }

    private static Identifier tagId(Object o) { String s = Types.str(o).trim(); if (s.startsWith("#")) s = s.substring(1); return Mc.id(s); }

    /** True when the object (item, block or entity type) is in the named tag. */
    private static boolean tagged(Object o, Object tag) {
        Identifier id = tagId(tag); if (id == null) return false;
        ItemStack st = o instanceof ItemStack i ? i : null;
        if (st == null && !(o instanceof Entity) && !(o instanceof Mc.Blk)) { try { st = Mc.stackOf(o); } catch (RuntimeException e) { /* not an item */ } }
        if (o instanceof Mc.Blk b) return b.level().getBlockState(b.pos()).is(TagKey.create(Registries.BLOCK, id));
        if (o instanceof Entity e) return BuiltInRegistries.ENTITY_TYPE.wrapAsHolder(e.getType()).is(TagKey.create(Registries.ENTITY_TYPE, id));
        if (st != null && !st.isEmpty()) return st.is(TagKey.create(Registries.ITEM, id));
        return false;
    }
    private static <T> void tagsOf(Registry<T> reg, ResourceKey<? extends Registry<T>> key, T value, List<Object> out) {
        reg.wrapAsHolder(value).tags().forEach(t -> out.add(t.location().toString()));
    }

    public static void register() {
        // ---- tags
        cond("%itemtypes/entities/entitydatas% (is|are) tagged (as|with) %minecrafttags%", (c, a) -> { List<Object> tags = a[1].all(c); return all(a[0], c, o -> { for (Object t : tags) if (tagged(o, t)) return true; return false; }); });
        cond("%itemtypes/entities/entitydatas% (isn't|is not|aren't|are not) tagged (as|with) %minecrafttags%", (c, a) -> { List<Object> tags = a[1].all(c); return none(a[0], c, o -> { for (Object t : tags) if (tagged(o, t)) return true; return false; }); });
        expr("(minecraft|datapack|paper|custom) (item|block|entity) tags of %itemtype/entity/entitydata%", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) {
                if (o instanceof Entity e) tagsOf(BuiltInRegistries.ENTITY_TYPE, Registries.ENTITY_TYPE, e.getType(), out);
                else if (o instanceof Mc.Blk b) b.level().getBlockState(b.pos()).typeHolder().tags().forEach(t -> out.add(t.location().toString()));
                else { ItemStack s; try { s = Mc.stackOf(o); } catch (RuntimeException e) { continue; } if (s != null && !s.isEmpty()) tagsOf(BuiltInRegistries.ITEM, Registries.ITEM, s.getItem(), out); }
            }
            return out; });
        expr("[the] tag (contents|values) of %minecrafttag%", a -> c -> {
            List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { Identifier id = tagId(o); if (id == null) continue;
                BuiltInRegistries.ITEM.getTagOrEmpty(TagKey.create(Registries.ITEM, id)).forEach(h -> out.add(BuiltInRegistries.ITEM.getKey(h.value()).toString()));
                BuiltInRegistries.BLOCK.getTagOrEmpty(TagKey.create(Registries.BLOCK, id)).forEach(h -> out.add(BuiltInRegistries.BLOCK.getKey(h.value()).toString()));
                BuiltInRegistries.ENTITY_TYPE.getTagOrEmpty(TagKey.create(Registries.ENTITY_TYPE, id)).forEach(h -> out.add(BuiltInRegistries.ENTITY_TYPE.getKey(h.value()).toString())); }
            return new ArrayList<>(new LinkedHashSet<>(out)); });

        // ---- parser-warning directives: this engine reports no such warnings, so they are accepted and do nothing
        for (String p : new String[]{"(start|:stop) suppressing [local variable] type hints", "[stop:un]suppress [local variable] type hints", "[start|:stop] [local[ly]] suppressing [the] %strings% warning[s]", "[local[ly]] [stop:un]suppress [the] %strings% warning[s]"})
            effect(p, (c, a) -> { });

        // ---- subtitle / component messages
        effect("send subtitle %object% [to %audiences%] [for %-timespan%] [with fade[(-| )]in %-timespan%] [[and] [with] fade[(-| )]out %-timespan%]", (c, a) -> {
            Component text = SkriptTextComponentParity.toComponent(a[0].one(c));
            int stay = a[2] == null ? 70 : (int) Mc.ticksOf(a[2].one(c), 0), in = a[3] == null ? 10 : (int) Mc.ticksOf(a[3].one(c), 0), out = a[4] == null ? 20 : (int) Mc.ticksOf(a[4].one(c), 0);
            List<ServerPlayer> ps = a[1] == null ? (c.get("player") instanceof ServerPlayer p ? List.of(p) : List.<ServerPlayer>of()) : Mc.players(a[1], c);
            for (ServerPlayer p : ps) { p.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out)); p.connection.send(new ClientboundSetSubtitleTextPacket(text)); }
        });
        effectDetailed("send [(text|1:action[[ ]bar])] component[s] %objects% [to %audiences%]", (c, a, src) -> {
            boolean bar = src.toLowerCase(Locale.ROOT).contains("action");
            List<ServerPlayer> ps = a[1] == null ? (c.get("player") instanceof ServerPlayer p ? List.of(p) : List.<ServerPlayer>of()) : Mc.players(a[1], c);
            for (Object o : a[0].all(c)) { Component comp = SkriptTextComponentParity.toComponent(o); for (ServerPlayer p : ps) if (p.connection != null) p.sendSystemMessage(comp, bar); }
        });
        for (String p : new String[]{"[a[n]] [new] translate component[s] (from|of) %objects% [(with|using) arg[ument]s %objects%]", "[a[n]] [new] translate component[s] (from|of) %objects%"})
            expr(p, a -> c -> { List<Object> out = new ArrayList<>(); List<Object> args = a.length > 1 && a[1] != null ? a[1].all(c) : List.of();
                Object[] ca = args.stream().map(x -> x instanceof Component ? x : (Object) Types.str(x)).toArray();
                for (Object k : a[0].all(c)) out.add(Component.translatable(Types.str(k), ca)); return out; });
        expr("%itemstack/itemtype/slot%'[s] line %integer% of component [item] lore", a -> c -> { List<Object> out = new ArrayList<>(); int n = (int) Types.toNum(a[1].one(c));
            for (Object o : a[0].all(c)) { ItemStack s; try { s = Mc.stackOf(o); } catch (RuntimeException e) { continue; } var l = s == null ? null : s.get(DataComponents.LORE); if (l != null && n >= 1 && n <= l.lines().size()) out.add(l.lines().get(n - 1).getString()); } return out; });

        // ---- teams
        for (String pat : new String[]{"string team entries of %teams%", "[the] string team entries of %teams%"})
            expr(pat, a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof PlayerTeam t) out.addAll(t.getPlayers()); return out; });
        for (String pat : new String[]{"entity team entries of %teams%", "[the] entity team entries of %teams%"})
            expr(pat, a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof PlayerTeam t && Mc.server != null) for (String n : t.getPlayers()) { var p = Mc.server.getPlayerList().getPlayerByName(n); if (p != null) out.add(p); } return out; });
        Props.defPriority("allow friendly fire team state", o -> o instanceof PlayerTeam t ? (Object) t.isAllowFriendlyFire() : null, (o, v) -> { if (o instanceof PlayerTeam t) t.setAllowFriendlyFire(Types.truthy(v)); });
        Props.defPriority("can see friendly invisibles team state", o -> o instanceof PlayerTeam t ? (Object) t.canSeeFriendlyInvisibles() : null, (o, v) -> { if (o instanceof PlayerTeam t) t.setSeeFriendlyInvisibles(Types.truthy(v)); });

        // ---- misc
        expr("server pause when empty time", a -> c -> { if (Mc.server == null) return List.of(); Object v = Mc.tryInvoke(Mc.server, "pauseWhenEmptySeconds"); return v instanceof Number n ? List.of((Object) new Types.Timespan(n.longValue() * 20L)) : List.of(); });
        for (String p : new String[]{"boss[ ]bar of %entity%", "[the] boss[ ]bar of %entities%"})
            expr(p, a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { Object b = Mc.getField(o, o.getClass(), "bossEvent"); if (b instanceof ServerBossEvent sb) out.add(sb); } return out; });
        cond("%nbtcompounds% (has|have) [nbt] tag %string%", (c, a) -> { String k = Types.str(a[1].one(c)); return all(a[0], c, o -> o instanceof CompoundTag t && t.contains(k)); });
        cond("%nbtcompounds% (doesn't|does not|do not|don't) have [nbt] tag %string%", (c, a) -> { String k = Types.str(a[1].one(c)); return none(a[0], c, o -> o instanceof CompoundTag t && t.contains(k)); });
        effect("damage %livingentities% by %number% [heart[s]] with [fake] [damage] cause %damagecauses%", (c, a) -> {
            float amt = (float) (Types.toNum(a[1].one(c)) * 2); String cause = Types.str(a[2].one(c)).toLowerCase(Locale.ROOT).trim().replace(' ', '_');
            for (Object o : a[0].all(c)) if (o instanceof LivingEntity l && l.level() instanceof ServerLevel lv) {
                Identifier id = Mc.id(cause.contains(":") ? cause : "minecraft:" + cause);
                var h = lv.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).get(ResourceKey.create(Registries.DAMAGE_TYPE, id)).orElseThrow(() -> new SkriptException("Unknown damage cause '" + cause + "'"));
                l.hurtServer(lv, new DamageSource(h), amt);
            } });
    }
}
