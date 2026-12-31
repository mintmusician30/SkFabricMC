package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;

/**
 * Gap-list syntax, part 2: game effects (level events). Each pattern evaluates to a {@link GameFx}; `play|show|draw <effect> at <location>`
 * sends it to nearby players with the ids from the 26.3 LevelEvent class.
 */
public final class GapListSyntaxPart2 {
    private GapListSyntaxPart2() {}

    /** A level event id plus its data value. */
    public record GameFx(int id, int data) { @Override public String toString() { return "game effect " + id; } }

    private static int stateId(Object o) {
        if (o instanceof BlockState s) return Block.getId(s);
        if (o instanceof ItemStack i && i.getItem() instanceof BlockItem bi) return Block.getId(bi.getBlock().defaultBlockState());
        throw new SkriptException("Expected a block or block item, got " + Types.str(o));
    }
    private static int dir(Object o) {
        if (o == null) return 1;
        return switch (Types.str(o).toLowerCase(Locale.ROOT)) {
            case "down" -> 0; case "up" -> 1; case "north" -> 2; case "south" -> 3; case "west" -> 4; case "east" -> 5;
            default -> throw new SkriptException("Unknown direction '" + Types.str(o) + "'");
        };
    }
    private static void fx(String pattern, int id, java.util.function.BiFunction<Expr[], Ctx, Integer> data) {
        expr(pattern, a -> Expr.fn(c -> new GameFx(id, data.apply(a, c))));
    }
    private static void fx(String pattern, int id, int data) { fx(pattern, id, (a, c) -> data); }
    private static int num(Expr[] a, int i, Ctx c, int def) { return a.length > i && a[i] != null ? (int) Types.toNum(a[i].one(c)) : def; }

    public static void register() {
        // ---- potion break, block break
        fx("%color% instant [splash] potion break effect", 2007, (a, c) -> (int) Types.toNum(a[0].one(c)));
        fx("%color% [splash] potion break effect", 2002, (a, c) -> (int) Types.toNum(a[0].one(c)));
        fx("%itemtype/blockdata% (break|destroy) effect with sound", 2001, (a, c) -> stateId(a[0].one(c)));
        fx("%itemtype/blockdata% (break|destroy) effect", 2014, (a, c) -> stateId(a[0].one(c)));
        fx("[finish] brush[ing] %itemtype/blockdata% effect", 3008, (a, c) -> stateId(a[0].one(c)));

        // ---- smoke, sparks
        fx("[dispenser] black smoke effect [(in|with|using) [the] direction %direction%]", 2000, (a, c) -> dir(a[0] == null ? null : a[0].one(c)));
        fx("[dispenser] white smoke effect [(in|with|using) [the] direction %direction%]", 2010, (a, c) -> dir(a[0] == null ? null : a[0].one(c)));
        fx("(electric|lightning[ rod]|copper) spark effect", 3002, -1);
        for (String ax : new String[]{"x", "y", "z"}) {
            final int ord = ax.charAt(0) - 'x';
            fx("(electric|lightning[ rod]|copper) spark effect (in|using|along) the " + ax + "(-| )axis", 3002, ord);
        }

        // ---- growth and placement particles (count defaults to vanilla's 15)
        for (String p : new String[]{"[fake] bone meal effect", "villager plant grow[th] effect"})
            fx(p + " [(with|using) %-number% particles]", 1505, (a, c) -> num(a, 0, c, 15));
        fx("bee [plant] grow[th] effect [(with|using) %-number% particles]", 2011, (a, c) -> num(a, 0, c, 15));
        fx("place turtle egg effect [(with|using) %-number% particles]", 2012, (a, c) -> num(a, 0, c, 15));
        fx("[mace] smash attack effect [(with|using) %-number% particles]", 2013, (a, c) -> num(a, 0, c, 15));
        fx("sculk (charge|spread) effect [(with|using) data %integer%]", 3006, (a, c) -> num(a, 0, c, 0));
        fx("compost[er] [fill[ing]] fail[ure|ed] sound [effect]", 1500, 0);
        fx("compost[er] [fill[ing]] (success|succeed|succeeded) sound [effect]", 1500, 1);

        // ---- trial spawners and vaults (data 1 = ominous)
        for (int om = 0; om <= 1; om++) {
            String pre = om == 1 ? "ominous [trial] " : "[trial] ";
            final int d = om;
            fx(om == 1 ? "ominous trial spawner spawn[ing] [mob] effect with sound" : "trial spawner spawn[ing] [mob] effect with sound", 3012, d);
            fx(om == 1 ? "ominous trial spawner spawn[ing] [mob] effect" : "trial spawner spawn[ing] [mob] effect", 3011, d);
            fx(om == 1 ? "ominous trial spawner spawn[ing] item effect" : "trial spawner spawn[ing] item effect", 3021, d);
            fx(pre + "vault activate effect", 3015, d);
            fx(pre + "vault deactivate effect", 3016, d);
        }
        fx("ominous trial spawner detect[ing|s] [%-number%] player[s] effect", 3019, (a, c) -> num(a, 0, c, 1));
        fx("trial spawner detect[ing|s] [%-number%] player[s] effect", 3013, (a, c) -> num(a, 0, c, 1));
        fx("trial spawner become[ing] not ominous effect", 3020, 0);
        fx("trial spawner become[ing] ominous effect", 3020, 1);

        // ---- play
        effect("(play|show|draw) %objects% (at|on) %locations%", (c, a) -> {
            List<Object> fxs = a[0].all(c);
            List<Object> rest = new ArrayList<>();
            for (Object f : fxs) {
                if (f instanceof GameFx) { rest.add(f); continue; }
                if (f instanceof net.minecraft.core.particles.ParticleOptions po) {
                    for (Object lo : a[1].all(c)) { Loc l = Mc.locOf(lo); if (l != null) l.level().sendParticles(po, l.x(), l.y(), l.z(), 1, 0, 0, 0, 0); }
                    continue;
                }
                String s = Types.str(f); if (s == null) continue;
                String t = s.trim(); int count = 1; String pname = t;
                String[] parts = t.split("\\s+", 2);
                if (parts.length == 2 && parts[0].matches("\\d+")) { count = Integer.parseInt(parts[0]); pname = parts[1]; }
                var opt = McTypes.particle(pname);
                for (Object lo : a[1].all(c)) { Loc l = Mc.locOf(lo); if (l == null) continue; l.level().sendParticles(opt, l.x(), l.y(), l.z(), count, 0, 0, 0, 0); }
            }
            for (Object lo : a[1].all(c)) {
                Loc l = Mc.locOf(lo);
                if (l == null) continue;
                for (Object f : rest) { GameFx g = (GameFx) f; l.level().levelEvent(null, g.id(), BlockPos.containing(l.x(), l.y(), l.z()), g.data()); }
            }
        });
        effect("[:force] (play|show|draw) %objects% [%-directions% %locations%] [as %-player%]", (c, a) -> {
            List<Object> fxs = playFx(a[0], c); Loc l = playLoc(a[1], c); if (l == null) throw new SkriptException("No location to play the game effect at");
            ServerPlayer only = a[2] == null ? null : (a[2].one(c) instanceof ServerPlayer p ? p : null);
            for (Object f : fxs) play(f, l, only, -1, c);
        });
        effect("[:force] (play|show|draw) %objects% [%-directions% %locations%] (for|to) %-players% [as %-player%]", (c, a) -> {
            List<Object> fxs = playFx(a[0], c); Loc l = playLoc(a[1], c); if (l == null) throw new SkriptException("No location to play the game effect at");
            List<ServerPlayer> ps = a[2] != null ? Mc.players(a[2], c) : a[3] != null ? Mc.players(a[3], c) : null;
            for (Object f : fxs) play(f, l, ps, -1, c);
        });
        effect("(play|show|draw) %objects% [%-directions% %locations%] (in|with) [a[n]] [view] (radius|range) [of] %number%", (c, a) -> {
            List<Object> fxs = playFx(a[0], c); Loc l = playLoc(a[1], c); if (l == null) throw new SkriptException("No location to play the game effect at");
            Expr re = a.length > 3 && a[3] != null ? a[3] : (a.length > 2 ? a[2] : null); double radius = re == null ? 16 : Types.toNum(re.one(c));
            for (Object f : fxs) play(f, l, null, radius, c);
        });
        effect("(play|show|draw) %objects% on %entities%", (c, a) -> {
            List<Object> fxs = playFx(a[0], c);
            for (Object e : a[1].all(c)) if (e instanceof net.minecraft.world.entity.Entity ent) {
                Loc l = Mc.loc(ent); if (l == null) continue;
                for (Object f : fxs) play(f, l, null, -1, c);
            }
        });
    }
    private static List<Object> playFx(Expr e, Ctx c) {
        List<Object> out = new ArrayList<>();
        for (Object f : e.all(c)) {
            if (f instanceof GameFx || f instanceof net.minecraft.core.particles.ParticleOptions) { out.add(f); continue; }
            String name = Types.str(f);
            if (name != null) { try { out.add(McTypes.particle(name.trim())); continue; } catch (SkriptException ignored) { } }
            throw new SkriptException("Can't play " + name + " as a game effect here");
        }
        return out;
    }
    private static Loc playLoc(Expr e, Ctx c) {
        if (e != null) { Object o = e.one(c); Loc l = Mc.locOf(o); if (l != null) return l; }
        Loc l = Mc.locOf(c.get("location")); if (l != null) return l;
        l = Mc.locOf(c.get("player")); if (l != null) return l;
        var online = Mc.online(); return online.isEmpty() ? null : Mc.loc(online.get(0));
    }
    private static void play(Object f, Loc l, Object audience, double radius, Ctx c) {
        if (!(f instanceof GameFx g)) {
            if (f instanceof net.minecraft.core.particles.ParticleOptions po)
                l.level().sendParticles(po, l.x(), l.y(), l.z(), 1, 0, 0, 0, 0);
            return;
        }
        BlockPos pos = BlockPos.containing(l.x(), l.y(), l.z());
        if (audience instanceof ServerPlayer p) { p.connection.send(new net.minecraft.network.protocol.game.ClientboundLevelEventPacket(g.id(), pos, g.data(), false)); return; }
        if (audience instanceof List<?> ls) {
            for (Object o : ls) if (o instanceof ServerPlayer p) p.connection.send(new net.minecraft.network.protocol.game.ClientboundLevelEventPacket(g.id(), pos, g.data(), false));
            return;
        }
        if (radius > 0) {
            for (ServerPlayer p : Mc.online()) if (p.level() == l.level() && p.distanceToSqr(l.x(), l.y(), l.z()) <= radius * radius)
                p.connection.send(new net.minecraft.network.protocol.game.ClientboundLevelEventPacket(g.id(), pos, g.data(), false));
            return;
        }
        l.level().levelEvent(null, g.id(), pos, g.data());
    }
}
