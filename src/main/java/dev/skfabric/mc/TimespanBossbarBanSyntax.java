package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.bossevents.CustomBossEvent;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.IpBanListEntry;
import net.minecraft.server.players.NameAndId;
import net.minecraft.server.players.UserBanListEntry;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;

import java.util.*;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.effectDetailed;

/**
 * Display light overrides, block sounds, potion-effect state, boss bar properties, command execution,
 * bans, tab list text, input keys and text-component style getters. Compiled against 26.3; not run in game.
 */
public final class TimespanBossbarBanSyntax {
    private TimespanBossbarBanSyntax() {}

    private static void chain(String names, Function<Object, Object> get, BiConsumer<Object, Object> set) {
        for (String n : names.split("\\|")) {
            Props.Def old = Props.find(n);
            Props.defPriority(n, o -> { Object v = get.apply(o); return v != null || old == null || old.get() == null ? v : old.get().apply(o); },
                    set == null && old != null ? old.set() : (o, v) -> { if (set != null) set.accept(o, v); });
        }
    }
    private static boolean all(Expr e, Ctx c, Predicate<Object> p) { List<Object> l = e.all(c); if (l.isEmpty()) return false; for (Object o : l) if (!p.test(o)) return false; return true; }
    private static boolean none(Expr e, Ctx c, Predicate<Object> p) { List<Object> l = e.all(c); if (l.isEmpty()) return false; for (Object o : l) if (p.test(o)) return false; return true; }
    private static void pair(String pos, String neg, Predicate<Object> t) { cond(pos, (c, a) -> all(a[0], c, t)); cond(neg, (c, a) -> none(a[0], c, t)); }

    @SuppressWarnings("unchecked")
    private static Object disp(Display d, String field) {
        try { var f = Display.class.getDeclaredField(field); f.setAccessible(true); return d.getEntityData().get((net.minecraft.network.syncher.EntityDataAccessor<Object>) f.get(null)); }
        catch (ReflectiveOperationException e) { throw new SkriptException("Display field " + field + " is not available in this version"); }
    }
    @SuppressWarnings("unchecked")
    private static void setDisp(Display d, String field, Object v) {
        try { var f = Display.class.getDeclaredField(field); f.setAccessible(true); d.getEntityData().set((net.minecraft.network.syncher.EntityDataAccessor<Object>) f.get(null), v); }
        catch (ReflectiveOperationException e) { throw new SkriptException("Display field " + field + " is not available in this version"); }
    }

    public static void register() {
        // (timespan unit accessors already exist in the engine with Skript's remainder semantics; nothing to add here)

        // ---- display light override (packed block/sky brightness; -1 = none)
        for (String[] k : new String[][]{{"block", "block "}, {"sky", "sky "}, {"", ""}}) {
            final boolean sky = k[0].equals("sky"), either = k[0].isEmpty();
            for (String w : new String[]{"light override|light level override|brightness override", ""}) {
                if (w.isEmpty()) continue;
                StringBuilder names = new StringBuilder();
                for (String x : w.split("\\|")) names.append(names.length() == 0 ? "" : "|").append(k[1]).append(x).append("|").append(k[1]).append(x).append("s");
                chain(names.toString(), o -> {
                    if (!(o instanceof Display d)) return null; int p = (int) disp(d, "DATA_BRIGHTNESS_OVERRIDE_ID"); if (p == -1) return null;
                    return (double) (sky ? (p >> 20) & 15 : (p >> 4) & 15); },
                    (o, v) -> { if (!(o instanceof Display d)) return; int old = (int) disp(d, "DATA_BRIGHTNESS_OVERRIDE_ID"); int blk = old == -1 ? 0 : (old >> 4) & 15, sk = old == -1 ? 0 : (old >> 20) & 15;
                        if (v == null) { setDisp(d, "DATA_BRIGHTNESS_OVERRIDE_ID", -1); return; }
                        int n = Math.max(0, Math.min(15, (int) Types.toNum(v)));
                        if (either) { blk = n; sk = n; } else if (sky) sk = n; else blk = n;
                        setDisp(d, "DATA_BRIGHTNESS_OVERRIDE_ID", blk << 4 | sk << 20); });
            }
        }

        // ---- block sounds
        for (String[] s : new String[][]{{"break", "getBreakSound"}, {"fall", "getFallSound"}, {"hit", "getHitSound"}, {"place", "getPlaceSound"}, {"step", "getStepSound"}})
            chain(s[0] + " sound|" + s[0] + " sounds", o -> {
                if (!(o instanceof Mc.Blk b)) return null;
                var type = b.level().getBlockState(b.pos()).getSoundType();
                Object snd = Mc.tryInvoke(type, s[1]);
                return snd instanceof net.minecraft.sounds.SoundEvent e ? e.location().toString() : null; }, null);

        // ---- block / entity state conditions
        cond("%blocks% (is|are) sedated", (c, a) -> all(a[0], c, o -> o instanceof Mc.Blk b && b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.BeehiveBlockEntity h && h.isSedated()));
        cond("%blocks% (isn't|is not|aren't|are not) sedated", (c, a) -> none(a[0], c, o -> o instanceof Mc.Blk b && b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.BeehiveBlockEntity h && h.isSedated()));
        pair("%livingentities% (is|are) poisoned", "%livingentities% (isn't|is not|aren't|are not) poisoned", o -> o instanceof LivingEntity l && l.hasEffect(net.minecraft.world.effect.MobEffects.POISON));
        cond("%livingentities% (is|are) pathfinding [to[wards] %-livingentity/location%]", (c, a) -> all(a[0], c, o -> o instanceof Mob m && m.getNavigation().isInProgress()));
        cond("%livingentities% (isn't|is not|aren't|are not) pathfinding [to[wards] %-livingentity/location%]", (c, a) -> none(a[0], c, o -> o instanceof Mob m && m.getNavigation().isInProgress()));
        Predicate<Object> stared = o -> o instanceof net.minecraft.world.entity.monster.Enderman e && e.hasBeenStaredAt();
        pair("%livingentities% (has|have) been stared at", "%livingentities% (doesn't|does not|do not|don't) have been stared at", stared);
        pair("%potioneffecttypes% (is|are) instant", "%potioneffecttypes% (isn't|is not|aren't|are not) instant", o -> {
            Object eff = o instanceof net.minecraft.core.Holder<?> h ? h.value() : o; return eff instanceof net.minecraft.world.effect.MobEffect m && m.isInstantaneous(); });
        pair("%skriptpotioneffects% (has|have) ([a[n]] icon|icons)", "%skriptpotioneffects% (doesn't|does not|do not|don't) have ([a[n]] icon|icons)", o -> o instanceof MobEffectInstance m && m.showIcon());
        cond("%skriptpotioneffects% (has|have) particles", (c, a) -> all(a[0], c, o -> o instanceof MobEffectInstance m && m.isVisible()));
        cond("%skriptpotioneffects% (doesn't|does not|do not|don't) have particles", (c, a) -> none(a[0], c, o -> o instanceof MobEffectInstance m && m.isVisible()));
        chain("potion effects|active potion effects", o -> o instanceof LivingEntity l ? new ArrayList<Object>(l.getActiveEffects()) : null, null);

        // ---- boss bars
        Predicate<Object> darken = o -> o instanceof ServerBossEvent b && b.shouldDarkenScreen(), fog = o -> o instanceof ServerBossEvent b && b.shouldCreateWorldFog(), music = o -> o instanceof ServerBossEvent b && b.shouldPlayBossMusic();
        for (Object[] f : new Object[][]{{"darken the sky", darken}, {"create fog", fog}, {"play boss music", music}}) {
            @SuppressWarnings("unchecked") Predicate<Object> t = (Predicate<Object>) f[1];
            cond("%bossbars% (has|have) " + f[0] + " flag", (c, a) -> all(a[0], c, t));
            cond("%bossbars% (does not|do not) have " + f[0] + " flag", (c, a) -> none(a[0], c, t));
        }
        chain("progress", o -> o instanceof ServerBossEvent b ? (Object) (double) (b.getProgress() * 100f) : null, (o, v) -> { if (o instanceof ServerBossEvent b) { double p = Types.toNum(v); if (p > 1) p /= 100d; b.setProgress((float) Math.max(0, Math.min(1, p))); } });
        chain("title|titles", o -> o instanceof ServerBossEvent b ? b.getName().getString() : null, (o, v) -> { if (o instanceof ServerBossEvent b) b.setName(Mc.text(Types.str(v))); });
        chain("style|styles", o -> o instanceof ServerBossEvent b ? b.getOverlay().name().toLowerCase(Locale.ROOT) : null, (o, v) -> { if (o instanceof ServerBossEvent b) b.setOverlay(net.minecraft.world.BossEvent.BossBarOverlay.valueOf(Types.str(v).toUpperCase(Locale.ROOT).replace(' ', '_'))); });
        chain("viewers|viewer", o -> o instanceof ServerBossEvent b ? new ArrayList<Object>(b.getPlayers()) : null, null);
        chain("boss bar key|boss bar id|bossbar key|bossbar id", o -> o instanceof CustomBossEvent b ? b.customId().toString() : null, null);

        // ---- misc players / servers
        chain("current inputs|input keys|current input keys", o -> {
            if (!(o instanceof ServerPlayer p)) return null; var i = p.getLastClientInput(); List<Object> out = new ArrayList<>();
            if (i.forward()) out.add("forward"); if (i.backward()) out.add("backward"); if (i.left()) out.add("left"); if (i.right()) out.add("right"); if (i.jump()) out.add("jump"); if (i.shift()) out.add("shift"); if (i.sprint()) out.add("sprint");
            return out; }, null);
        chain("repairable tag|repairable component tag", o -> { var s = o instanceof net.minecraft.world.item.ItemStack i ? i : null; var r = s == null ? null : s.get(net.minecraft.core.component.DataComponents.REPAIRABLE); return r == null ? null : r.items().unwrapKey().map(k -> k.location().toString()).orElse(null); }, null);
        // text component style getters
        chain("bold", o -> o instanceof Component x ? (Object) Boolean.TRUE.equals(x.getStyle().isBold()) : null, null);
        chain("italic", o -> o instanceof Component x ? (Object) Boolean.TRUE.equals(x.getStyle().isItalic()) : null, null);
        chain("underlined|underline", o -> o instanceof Component x ? (Object) Boolean.TRUE.equals(x.getStyle().isUnderlined()) : null, null);
        chain("strikethrough", o -> o instanceof Component x ? (Object) Boolean.TRUE.equals(x.getStyle().isStrikethrough()) : null, null);
        chain("obfuscated|magic", o -> o instanceof Component x ? (Object) Boolean.TRUE.equals(x.getStyle().isObfuscated()) : null, null);
        chain("insertion", o -> o instanceof Component x ? x.getStyle().getInsertion() : null, null);
        chain("font", o -> o instanceof Component x && x.getStyle().getFont() != null ? x.getStyle().getFont().toString() : null, null);
        chain("color|colour", o -> o instanceof Component x && x.getStyle().getColor() != null ? x.getStyle().getColor().serialize() : null, null);

        // ---- tab list header/footer
        for (boolean footer : new boolean[]{false, true})
            chain(footer ? "tab list footer|player list footer|tablist footer|tab footer|tab list footer text|player list footer text" : "tab list header|player list header|tablist header|tab header|tab list header text|player list header text",
                    o -> { if (!(o instanceof ServerPlayer p)) return null; var t = TAB.get(p.getUUID()); return t == null ? "" : t[footer ? 1 : 0].getString(); },
                    (o, v) -> { if (!(o instanceof ServerPlayer p)) return; var t = TAB.computeIfAbsent(p.getUUID(), k -> new Component[]{Component.empty(), Component.empty()}); t[footer ? 1 : 0] = v instanceof Component cc ? cc : Mc.text(Types.str(v)); if (p.connection != null) p.connection.send(new net.minecraft.network.protocol.game.ClientboundTabListPacket(t[0], t[1])); });

        // ---- execute command / ban
        effect("execute [the] %commandsenders% command[s] %strings%", (c, a) -> { for (Object who : a[0].all(c)) for (Object cmd : a[1].all(c)) Mc.runCommand(who, Types.str(cmd)); });
        effect("execute [the] command[s] %strings% [by %-commandsenders%]", (c, a) -> { List<Object> who = a[1] == null ? List.of() : a[1].all(c); for (Object cmd : a[0].all(c)) if (who.isEmpty()) Mc.runCommand(null, Types.str(cmd)); else for (Object w : who) Mc.runCommand(w, Types.str(cmd)); });
        effectDetailed("ban [kick:and kick] %strings/offlineplayers% [(by reason of|because [of]|on account of|due to) %-string%] [for %-timespan%]", (c, a, src) -> ban(c, a, src, false));
        effectDetailed("ban [kick:and kick] %players% by IP [(by reason of|because [of]|on account of|due to) %-string%] [for %-timespan%]", (c, a, src) -> ban(c, a, src, true));
    }

    static final Map<UUID, Component[]> TAB = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<UUID, Component> TAB_NAMES = new java.util.concurrent.ConcurrentHashMap<>();

    public static Component tabName(ServerPlayer p) {
        Component c = TAB_NAMES.get(p.getUUID());
        if (c != null) return c;
        Component base = p.getTabListDisplayName();
        return base != null ? base : Mc.text(Mc.name(p));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setTabName(ServerPlayer p, Component name) {
        if (p == null) return;
        if (name == null) TAB_NAMES.remove(p.getUUID()); else TAB_NAMES.put(p.getUUID(), name);
        try {
            var type = net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.class;
            var pkt = new net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME, p);
            var f = type.getDeclaredField("entries"); f.setAccessible(true);
            var old = (List<net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Entry>) f.get(pkt);
            if (old != null && !old.isEmpty()) {
                var e = old.get(0);
                var ne = new net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Entry(e.profileId(), e.profile(), e.listed(), e.latency(), e.gameMode(), name, e.showHat(), e.listOrder(), e.chatSession());
                f.set(pkt, List.of(ne));
            }
            for (ServerPlayer viewer : Mc.online()) if (viewer.connection != null) viewer.connection.send(pkt);
        } catch (Throwable t) {
            try {
                var pkt = new net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket(net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket.Action.UPDATE_DISPLAY_NAME, p);
                for (ServerPlayer viewer : Mc.online()) if (viewer.connection != null) viewer.connection.send(pkt);
            } catch (Throwable ignored) { }
        }
    }

    private static void ban(Ctx c, Expr[] a, String src, boolean ip) {
        if (Mc.server == null) throw new SkriptException("The server is not running");
        String reason = a[1] == null ? null : Types.str(a[1].one(c));
        Date now = new Date(), until = a[2] == null || !(a[2].one(c) instanceof Types.Timespan t) ? null : new Date(now.getTime() + t.ticks() * 50L);
        boolean kick = src.toLowerCase(Locale.ROOT).contains("and kick");
        for (Object o : a[0].all(c)) {
            if (ip) {
                if (!(o instanceof ServerPlayer p)) continue;
                String addr = p.connection.getRemoteAddress() instanceof java.net.InetSocketAddress s ? s.getAddress().getHostAddress() : null;
                if (addr != null) Mc.server.getPlayerList().getIpBans().add(new IpBanListEntry(addr, now, "SkFabric", until, reason));
                if (kick) p.connection.disconnect(Mc.text(reason == null ? "Banned by an operator" : reason));
            } else {
                NameAndId id = o instanceof ServerPlayer p ? new NameAndId(p.getGameProfile())
                        : o instanceof McTypes.Off f ? new NameAndId(f.id(), f.name() == null ? f.id().toString() : f.name())
                        : Mc.server.services().nameToIdCache().get(Types.str(o)).orElseThrow(() -> new SkriptException("Unknown player '" + Types.str(o) + "'"));
                Mc.server.getPlayerList().getBans().add(new UserBanListEntry(id, now, "SkFabric", until, reason));
                if (kick) { ServerPlayer p = Mc.server.getPlayerList().getPlayer(id.id()); if (p != null) p.connection.disconnect(Mc.text(reason == null ? "Banned by an operator" : reason)); }
            }
        }
    }
}
