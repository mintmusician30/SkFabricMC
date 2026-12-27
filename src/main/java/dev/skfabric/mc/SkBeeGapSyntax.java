package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundHurtAnimationPacket;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.scores.PlayerTeam;

import java.util.*;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import static dev.skfabric.engine.Syntax.condDetailed;
import static dev.skfabric.engine.Syntax.effectDetailed;
import static dev.skfabric.engine.Syntax.exprDetailed;

/**
 * SkBee wordings (exact pattern text from the SkBee sources) that this project did not accept: boss bars, bounds, damage sources, item components,
 * food, teams, signs, tick manager, animations, titles, nearest entity, dispatch command. Tagged patterns are decided from the matched text.
 * Compiled against 26.3; not run in game.
 */
public final class SkBeeGapSyntax {
    private SkBeeGapSyntax() {}

    private static final Pattern NEG = Pattern.compile("isn't|is not|aren't|are not|doesn't|does not|do not|don't|can't|cannot|can not|won't|will not|\\bnot\\b|\\bneg\\b");
    private static boolean low(String s, String w) { return s.toLowerCase(Locale.ROOT).contains(w); }
    private static ItemStack stack(Object o) { if (o instanceof ItemStack s) return s; try { ItemStack s = Mc.stackOf(o); return s == null || s.isEmpty() ? null : s; } catch (RuntimeException e) { return null; } }
    private static Identifier barId(String raw) { Identifier id = Mc.id(raw.contains(":") ? raw : "skfabric:" + raw); if (id == null) throw new SkriptException("'" + raw + "' is not a valid boss bar id"); return id; }
    private static void cd(String pattern, BiPredicate<Object, String> state) {
        condDetailed(pattern, (c, a, src) -> { String s = src.toLowerCase(Locale.ROOT); boolean neg = NEG.matcher(s).find();
            List<Object> l = a[0].all(c); if (l.isEmpty()) return false; for (Object o : l) if (state.test(o, s) == neg) return false; return true; });
    }
    private static BossEvent.BossBarColor nearest(Object o) {
        if (o instanceof String s) { try { return BossEvent.BossBarColor.valueOf(s.toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { return BossEvent.BossBarColor.WHITE; } }
        if (!(o instanceof Integer rgb)) return BossEvent.BossBarColor.WHITE;
        int[][] ref = {{0xF4, 0x73, 0xC5}, {0x3F, 0x76, 0xE4}, {0xD6, 0x23, 0x23}, {0x5E, 0xC1, 0x33}, {0xF0, 0xD8, 0x2E}, {0x9B, 0x4F, 0xD3}, {0xFF, 0xFF, 0xFF}};
        BossEvent.BossBarColor[] cs = {BossEvent.BossBarColor.PINK, BossEvent.BossBarColor.BLUE, BossEvent.BossBarColor.RED, BossEvent.BossBarColor.GREEN, BossEvent.BossBarColor.YELLOW, BossEvent.BossBarColor.PURPLE, BossEvent.BossBarColor.WHITE};
        int best = 6; long bd = Long.MAX_VALUE; for (int i = 0; i < ref.length; i++) { long dr = ((rgb >> 16) & 255) - ref[i][0], dg = ((rgb >> 8) & 255) - ref[i][1], db = (rgb & 255) - ref[i][2]; long d = dr * dr + dg * dg + db * db; if (d < bd) { bd = d; best = i; } }
        return cs[best];
    }
    private static net.minecraft.server.bossevents.CustomBossEvent newBar(Ctx c, String id, Component title) {
        if (Mc.server == null) throw new SkriptException("The server is not running");
        Identifier key = id == null ? Mc.id("skfabric:bar_" + UUID.randomUUID().toString().replace("-", "")) : barId(id);
        var events = Mc.server.getCustomBossEvents();
        var old = events.get(key); if (old != null) events.remove(old);
        return events.create(net.minecraft.util.RandomSource.create(), key, title);
    }
    private static ServerLevel levelNamed(String world) {
        if (Mc.server == null) return null;
        for (ServerLevel l : Mc.server.getAllLevels()) { String full = l.dimension().identifier().toString(); if (full.equals(world) || l.dimension().identifier().getPath().equals(world)) return l; }
        return null;
    }
    private static Mc.Loc loc(Regions.Region r, double x, double y, double z) { ServerLevel l = levelNamed(r.world); return new Mc.Loc(l, x, y, z, 0, 0); }
    private static SignBlockEntity sign(Object o) { return o instanceof Mc.Blk b && b.level().getBlockEntity(b.pos()) instanceof SignBlockEntity s ? s : null; }

    private static final Map<Integer, String> PAT = new HashMap<>();
    static {
        PAT.put(14, "%damagesources% (is|are) (indirect|1:scaled with difficulty)");
        PAT.put(15, "%damagesources% (isn't|is not|aren't|are not) (indirect|1:scaled with difficulty)");
        PAT.put(16, "[the] (1:causing entity|2:direct entity|3:damage type|4:damage location|5:food exhaustion|6:source location) of %damagesources%");
        PAT.put(17, "%damagesources%'[s] (1:causing entity|2:direct entity|3:damage type|4:damage location|5:food exhaustion|6:source location)");
        PAT.put(48, "[the] food (nutrition|:saturation) of %itemstacks/itemtypes/slots%");
        PAT.put(49, "%itemstacks/itemtypes/slots%'[s] food (nutrition|:saturation)");
        PAT.put(172, "[the] team (prefix|1:suffix) of %team%");
        PAT.put(173, "%team%'[s] team (prefix|1:suffix)");
        PAT.put(197, "[the] [front|:back] sign line %number% of %blocks%");
        PAT.put(198, "%blocks%'[s] [front|:back] sign line %number%");
    }
    private static String P(int i) { return PAT.get(i); }

    public static void register() {
        // ---- boss bars
        exprDetailed("boss[ ]bar (named|with id|from id) %string%", (a, src) -> c -> { var ev = Mc.server == null ? null : Mc.server.getCustomBossEvents().get(barId(Types.str(a[0].one(c)))); return ev == null ? List.of() : List.of((Object) ev); });
        exprDetailed("[new] boss[ ]bar [(named|with id) %-string%] with title %string% [with (color|colour) %-color%] [with style %-bossbarstyle%] [with progress %-number%]", (a, src) -> c -> { var bar = newBar(c, a[0] == null ? null : Types.str(a[0].one(c)), Mc.text(Types.str(a[1].one(c))));
            if (a[2] != null) bar.setColor(nearest(a[2].one(c)));
            if (a[3] != null) { String st = Types.str(a[3].one(c)).toUpperCase(Locale.ROOT).replace(' ', '_'); try { bar.setOverlay(BossEvent.BossBarOverlay.valueOf(st)); } catch (IllegalArgumentException e) { throw new SkriptException("Unknown boss bar style '" + Types.str(a[3].one(c)) + "' (progress, notched_6, notched_10, notched_12, notched_20)"); } }
            if (a[4] != null) bar.setProgress((float) Math.max(0, Math.min(1, Types.toNum(a[4].one(c))))); return List.of((Object) bar); });
        exprDetailed("create [a] new boss[ ]bar", (a, src) -> c -> List.of((Object) newBar(c, null, Component.empty())));

        // ---- bounds (regions)
        for (int pass = 0; pass < 2; pass++) { final boolean neg = pass == 1;
            condDetailed(neg ? "%locations% (isn't|is not|aren't|are not) [with]in [bound[s]] %bounds%" : "%locations% (is|are) [with]in [bound[s]] %bounds%", (c, a, src) -> { List<Object> ls = a[0].all(c), rs = a[1].all(c); if (ls.isEmpty() || rs.isEmpty()) return false;
                for (Object lo : ls) { Regions.Point p = Regions.locator.apply(lo); boolean in = false; if (p != null) for (Object ro : rs) { Regions.Region r = ro instanceof Regions.Region x ? x : Regions.get(Types.str(ro)); if (r != null && r.contains(p)) { in = true; break; } } if (in == neg) return false; }
                return true; }); }
        exprDetailed("[the] bound (0:center|(1:greater|2:lesser) corner) of %bounds%", (a, src) -> c -> { String s = src.toLowerCase(Locale.ROOT); List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { Regions.Region r = o instanceof Regions.Region x ? x : Regions.get(Types.str(o)); if (r == null) continue;
                if (s.contains("center")) out.add(loc(r, (r.minX + r.maxX + 1) / 2.0, (r.minY + r.maxY + 1) / 2.0, (r.minZ + r.maxZ + 1) / 2.0));
                else if (s.contains("greater")) out.add(loc(r, r.maxX, r.maxY, r.maxZ)); else out.add(loc(r, r.minX, r.minY, r.minZ)); }
            return out; });

        // ---- damage sources
        for (int i : new int[]{14, 15}) cd(P(i), (o, s) -> o instanceof DamageSource d && (s.contains("scaled") ? d.scalesWithDifficulty() : d.getEntity() != d.getDirectEntity()));
        for (int i : new int[]{16, 17}) exprDetailed(P(i), (a, src) -> c -> { String s = src.toLowerCase(Locale.ROOT); List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) if (o instanceof DamageSource d) {
                Object v = s.contains("causing") ? d.getEntity() : s.contains("direct") ? d.getDirectEntity() : s.contains("damage type") ? d.type().msgId()
                        : s.contains("food") ? (Object) (double) d.type().exhaustion() : s.contains("source location") ? vec(d.sourcePositionRaw()) : vec(d.getSourcePosition());
                if (v != null) out.add(v); }
            return out; });

        // ---- item components / food
        effectDetailed("(clear|remove|unset|:reset) %datacomponenttypes% (item|data) component[s] of %itemstacks/itemtypes/slots%", (c, a, src) -> { boolean reset = src.toLowerCase(Locale.ROOT).contains("reset");
            for (Object t : a[0].all(c)) { Identifier id = Mc.id(Types.str(t)); var type = id == null ? null : BuiltInRegistries.DATA_COMPONENT_TYPE.getValue(id); if (type == null) throw new SkriptException("Unknown item component '" + Types.str(t) + "'");
                for (Object o : a[1].all(c)) { ItemStack s = Mc.liveStack(o, "Changing an item component"); resetComponent(s, type, reset); } } });
        for (int i : new int[]{48, 49}) exprDetailed(P(i), (a, src) -> c -> { boolean sat = src.toLowerCase(Locale.ROOT).contains("saturation"); List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { ItemStack s = stack(o); var f = s == null ? null : s.get(DataComponents.FOOD); if (f != null) out.add(sat ? (double) f.saturation() : (double) f.nutrition()); } return out; });

        // ---- teams
        for (int i : new int[]{172, 173}) exprDetailed(P(i), (a, src) -> c -> { boolean suffix = src.toLowerCase(Locale.ROOT).contains("suffix"); List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) if (o instanceof PlayerTeam t) out.add((suffix ? t.getPlayerSuffix() : t.getPlayerPrefix()).getString()); return out; });

        // ---- signs
        for (int i : new int[]{197, 198}) exprDetailed(P(i), (a, src) -> c -> { boolean back = src.toLowerCase(Locale.ROOT).contains("back"); int line = (int) Types.toNum(a[0 + (i == 197 ? 0 : 1)].one(c)); List<Object> out = new ArrayList<>();
            Expr blocks = i == 197 ? a[1] : a[0]; if (i == 197) line = (int) Types.toNum(a[0].one(c));
            for (Object o : blocks.all(c)) { SignBlockEntity s = sign(o); if (s != null && line >= 1 && line <= 4) out.add(s.getText(back ? SignTextSlot.BACK : SignTextSlot.FRONT).getMessages(false).get(line - 1).getString()); } return out; });
        effectDetailed("open [:virtual] sign [gui] [(front|back:back)] [(for|of)] [%direction%] %location% to %players%", (c, a, src) -> openSign(c, a[1], a[2], src.toLowerCase(Locale.ROOT).contains("back"), a, src.toLowerCase(Locale.ROOT).contains("virtual")));
        effectDetailed("open [%direction%] %location%'[s] [:virtual] sign [gui] [(front|back:back)] to %players%", (c, a, src) -> openSign(c, a[1], a[0], src.toLowerCase(Locale.ROOT).contains("back"), a, src.toLowerCase(Locale.ROOT).contains("virtual")));
        // Equivalent patterns keep the direction's trailing space inside its optional group so "north" is not split.
        effectDetailed("open [:virtual] sign [gui] [(front|back:back)] [(for|of)] [%direction% ]%location% to %players%", (c, a, src) -> openSign(c, a[1], a[2], src.toLowerCase(Locale.ROOT).contains("back"), a, src.toLowerCase(Locale.ROOT).contains("virtual")));
        effectDetailed("open [%direction% ]%location%'[s] [:virtual] sign [gui] [(front|back:back)] to %players%", (c, a, src) -> openSign(c, a[1], a[0], src.toLowerCase(Locale.ROOT).contains("back"), a, src.toLowerCase(Locale.ROOT).contains("virtual")));

        // ---- server tick manager
        condDetailed("(server|game) (is|neg:(isn't|is not)) [currently] (:sprinting|stepping)", (c, a, src) -> { String s = src.toLowerCase(Locale.ROOT); boolean neg = NEG.matcher(s).find(); if (Mc.server == null) return false; var m = Mc.server.tickRateManager(); boolean v = s.contains("sprinting") ? m.isSprinting() : m.isSteppingForward(); return v != neg; });
        condDetailed("(server|game) (is|neg:(isn't|is not)) [currently] (frozen|normal:running normally)", (c, a, src) -> { String s = src.toLowerCase(Locale.ROOT); boolean neg = NEG.matcher(s).find(); if (Mc.server == null) return false; var m = Mc.server.tickRateManager(); boolean v = s.contains("running normally") ? m.runsNormally() : m.isFrozen(); return v != neg; });

        // ---- misc effects / expressions
        effectDetailed("play hurt animation on %entities% [with yaw %-number%]", (c, a, src) -> { for (Object o : a[0].all(c)) if (o instanceof LivingEntity l && l.level() instanceof ServerLevel lv) { var pkt = a[1] == null ? new ClientboundHurtAnimationPacket(l) : new ClientboundHurtAnimationPacket(l.getId(), (float) Types.toNum(a[1].one(c))); for (ServerPlayer p : lv.players()) p.connection.send(pkt); } });
        effectDetailed("play (:open|close) animation on %blocks%", (c, a, src) -> { boolean open = src.toLowerCase(Locale.ROOT).contains("open"); for (Object o : a[0].all(c)) if (o instanceof Mc.Blk b) { var st = b.level().getBlockState(b.pos()); b.level().blockEvent(b.pos(), st.getBlock(), 1, open ? 1 : 0); } });
        effectDetailed("dispatch %commandsender% command %string% [with permission %-string%]", (c, a, src) -> { for (Object w : a[0].all(c)) Mc.runCommand(w, Types.str(a[1].one(c))); });
        effectDetailed("send title [component] %textcomp/string% [with subtitle [component] %-textcomp/string%] [to %audiences%] [for %-timespan%] [with fade[(-| )]in %-timespan%] [(and|with) fade[(-| )]out %-timespan%]", (c, a, src) -> { Component title = SkriptTextComponentParity.toComponent(a[0].one(c)); Component sub = a[1] == null ? null : SkriptTextComponentParity.toComponent(a[1].one(c));
            int stay = a[3] == null ? 70 : (int) Mc.ticksOf(a[3].one(c), 0), in = a[4] == null ? 10 : (int) Mc.ticksOf(a[4].one(c), 0), out = a[5] == null ? 20 : (int) Mc.ticksOf(a[5].one(c), 0);
            List<ServerPlayer> ps = a[2] == null ? (c.get("player") instanceof ServerPlayer p ? List.of(p) : List.<ServerPlayer>of()) : Mc.players(a[2], c);
            for (ServerPlayer p : ps) { if (p.connection == null) continue; p.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out)); if (sub != null) p.connection.send(new ClientboundSetSubtitleTextPacket(sub)); p.connection.send(new ClientboundSetTitleTextPacket(title)); } });
        exprDetailed("[num:%number%] nearest %entitydata% [in radius %-number%] (at|of|around) %location/entity% [excluding %-entities%]", (a, src) -> c -> { int n = a[0] == null ? 1 : (int) Math.max(1, Types.toNum(a[0].one(c))); double r = a[2] == null ? 64 : Types.toNum(a[2].one(c));
            Object at = a[3].one(c); Mc.Loc l = at instanceof Entity e ? new Mc.Loc((ServerLevel) e.level(), e.getX(), e.getY(), e.getZ(), 0, 0) : Mc.locOf(at); List<Object> out = new ArrayList<>();
            if (l == null || !(l.level() instanceof ServerLevel lv)) return out; Set<Entity> skip = new HashSet<>(); if (a[4] != null) for (Object o : a[4].all(c)) if (o instanceof Entity e) skip.add(e); if (at instanceof Entity me) skip.add(me);
            List<Entity> found = new ArrayList<>(); List<Object> specs = a[1].all(c);
            for (Entity e : lv.getEntities((Entity) null, new net.minecraft.world.phys.AABB(l.x() - r, l.y() - r, l.z() - r, l.x() + r, l.y() + r, l.z() + r), x -> true)) if (!skip.contains(e) && e.distanceToSqr(l.x(), l.y(), l.z()) <= r * r && Mc.entityMatches(e, specs)) found.add(e);
            found.sort(Comparator.comparingDouble(e -> e.distanceToSqr(l.x(), l.y(), l.z()))); for (int i = 0; i < Math.min(n, found.size()); i++) out.add(found.get(i)); return out; });
    }
    private static Object vec(net.minecraft.world.phys.Vec3 v) { return v == null ? null : new Types.Vector(v.x, v.y, v.z); }
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void resetComponent(ItemStack s, net.minecraft.core.component.DataComponentType type, boolean reset) {
        if (reset) { Object proto = s.getPrototype().get(type); if (proto != null) s.set(type, proto); else s.remove(type); } else s.remove(type);
    }
    private static void openSign(Ctx c, Expr loc, Expr players, boolean back, Expr[] a, boolean virtual) {
        Object l = loc.one(c); BlockPos pos; ServerLevel lv;
        if (l instanceof Mc.Blk b) { pos = b.pos(); lv = (ServerLevel) b.level(); } else { Mc.Loc x = Mc.locOf(l); if (x == null) throw new SkriptException("Expected a location or block"); pos = BlockPos.containing(x.x(), x.y(), x.z()); lv = (ServerLevel) x.level(); }
        SignTextSlot slot = back ? SignTextSlot.BACK : SignTextSlot.FRONT;
        if (virtual) {
            // Paper's openVirtualSign is a client-side sign screen at a block position; the server sends the
            // open packet without needing a real sign block, and the normal sign-update packet hook fires
            // `unchecked sign change` / `sign change` when the client submits the text.
            var pkt = new net.minecraft.network.protocol.game.ClientboundOpenSignEditorPacket(pos, slot);
            for (ServerPlayer p : Mc.players(players, c)) p.connection.send(pkt);
            return;
        }
        SignBlockEntity s = lv.getBlockEntity(pos) instanceof SignBlockEntity sb ? sb : null;
        if (s == null) throw new SkriptException("There is no sign at that location");
        for (ServerPlayer p : Mc.players(players, c)) s.setAllowedPlayerEditor(p.getUUID());
        for (ServerPlayer p : Mc.players(players, c)) p.openTextEdit(s, slot);
    }
}
