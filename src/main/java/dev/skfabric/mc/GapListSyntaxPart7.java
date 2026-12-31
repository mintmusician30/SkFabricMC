package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.ScoreHolder;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.*;
import java.util.function.Function;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.expr;

/** Gap-list syntax, part 7: scoreboards, teams, objectives and scores. */
public final class GapListSyntaxPart7 {
    private GapListSyntaxPart7() {}

    private static Scoreboard board(Expr e, Ctx c) {
        if (e == null) return Mc.server.getScoreboard();
        Object o = e.one(c);
        if (o instanceof Scoreboard s) return s;
        throw new SkriptException("Expected a scoreboard, got " + Types.str(o));
    }
    private static List<PlayerTeam> teams(Expr e, Ctx c) { List<PlayerTeam> o = new ArrayList<>(); for (Object x : e.all(c)) if (x instanceof PlayerTeam t) o.add(t); return o; }
    private static String entry(Object o) { return o instanceof Entity e ? e.getScoreboardName() : Types.str(o); }
    private static ScoreHolder holder(Object o) { return o instanceof Entity e ? e : ScoreHolder.forNameOnly(Types.str(o)); }

    private static void teamProp(String name, Function<PlayerTeam, Object> get, java.util.function.BiConsumer<PlayerTeam, Object> set) {
        for (String pat : new String[]{"[the] team " + name + " of %teams%", "%teams%'[s] team " + name})
            expr(pat, a -> new Expr() {
                @Override public List<Object> all(Ctx c) { List<Object> o = new ArrayList<>(); for (PlayerTeam t : teams(a[0], c)) o.add(get.apply(t)); return o; }
                @Override public boolean changeable() { return set != null; }
                @Override public void change(Ctx c, Mode m, List<Object> v) { for (PlayerTeam t : teams(a[0], c)) set.accept(t, m == Mode.DELETE || v.isEmpty() ? null : v.get(0)); }
            });
    }
    private static void teamEntries(String pat, boolean asStrings) {
        expr(pat, a -> new Expr() {
            @Override public List<Object> all(Ctx c) { List<Object> o = new ArrayList<>(); for (PlayerTeam t : teams(a[0], c)) o.addAll(t.getPlayers()); return o; }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) {
                Scoreboard sb = Mc.server.getScoreboard();
                for (PlayerTeam t : teams(a[0], c)) {
                    if (m == Mode.SET || m == Mode.DELETE) for (String s : new ArrayList<>(t.getPlayers())) sb.removePlayerFromTeam(s, t);
                    for (Object o : v) { if (m == Mode.REMOVE) sb.removePlayerFromTeam(entry(o), t); else if (m != Mode.DELETE) sb.addPlayerToTeam(entry(o), t); }
                }
            }
        });
    }
    private static Objective objective(Expr e, Ctx c) { Object o = e.one(c); if (o instanceof Objective x) return x; throw new SkriptException("Expected an objective, got " + Types.str(o)); }

    public static void register() {
        // ---- scoreboards
        expr("[the] (vanilla|main|server|default) scoreboard", a -> Expr.fn(c -> Mc.server.getScoreboard()));
        expr("[a[n]] (new|custom) scoreboard", a -> Expr.fn(c -> new Scoreboard()));
        expr("[the] scoreboard of %players%", a -> c -> { List<Object> o = new ArrayList<>(); for (Object p : a[0].all(c)) o.add(Mc.server.getScoreboard()); return o; });
        expr("%players%'[s] scoreboard", a -> c -> { List<Object> o = new ArrayList<>(); for (Object p : a[0].all(c)) o.add(Mc.server.getScoreboard()); return o; });

        // ---- teams
        expr("all teams [(of|from) %-scoreboard%]", a -> c -> new ArrayList<Object>(board(a[0], c).getPlayerTeams()));
        expr("team (named|with id) %string% [(of|from) %-scoreboard%]", a -> Expr.fn(c -> board(a[1], c).getPlayerTeam(Types.str(a[0].one(c)))));
        expr("team of %entity% [(of|from) %-scoreboard%]", a -> Expr.fn(c -> board(a[1], c).getPlayersTeam(entry(a[0].one(c)))));
        cond("team[s] [named|with id] %strings% [(of|for) %-scoreboard%] (is|are) registered", (c, a) -> { var ids = a[0].all(c); Scoreboard b = board(a[1], c); return !ids.isEmpty() && ids.stream().allMatch(i -> b.getPlayerTeam(Types.str(i)) != null); });
        cond("team[s] [named|with id] %strings% [(of|for) %-scoreboard%] (isn't|is not|are not|aren't) registered", (c, a) -> { var ids = a[0].all(c); Scoreboard b = board(a[1], c); return ids.stream().noneMatch(i -> b.getPlayerTeam(Types.str(i)) != null); });
        teamProp("prefix", t -> t.getPlayerPrefix().getString(), (t, v) -> t.setPlayerPrefix(Mc.text(v == null ? "" : Types.str(v))));
        teamProp("suffix", t -> t.getPlayerSuffix().getString(), (t, v) -> t.setPlayerSuffix(Mc.text(v == null ? "" : Types.str(v))));
        teamProp("[:display] name", t -> t.getDisplayName().getString(), (t, v) -> t.setDisplayName(Mc.text(v == null ? t.getName() : Types.str(v))));
        for (String[] s : new String[][]{{"allow friendly fire", "f"}, {"can see friendly invisibles", "i"}}) {
            final boolean fire = s[1].equals("f");
            for (String pat : new String[]{"[the] " + s[0] + " team state of %teams%", "%teams%'[s] " + s[0] + " team state"})
                expr(pat, a -> new Expr() {
                    @Override public List<Object> all(Ctx c) { List<Object> o = new ArrayList<>(); for (PlayerTeam t : teams(a[0], c)) o.add(fire ? t.isAllowFriendlyFire() : t.canSeeFriendlyInvisibles()); return o; }
                    @Override public boolean changeable() { return true; }
                    @Override public void change(Ctx c, Mode m, List<Object> v) { boolean b = m != Mode.DELETE && !v.isEmpty() && Types.truthy(v.get(0)); for (PlayerTeam t : teams(a[0], c)) { if (fire) t.setAllowFriendlyFire(b); else t.setSeeFriendlyInvisibles(b); } }
                });
        }
        teamEntries("[all] team entries [as strings] of %team%", true);
        teamEntries("[all] team entries of %team% [as strings]", true);
        teamEntries("%team%'[s] team entries [as strings]", true);
        teamEntries("%teams%'[s] string team entries", true);
        teamEntries("string team entries of %teams%", true);

        // ---- objectives and scores
        expr("objective (with id|from [id]) %string% [(from|of) %-scoreboard%]", a -> Expr.fn(c -> board(a[1], c).getObjective(Types.str(a[0].one(c)))));
        expr("objective (name|id) of %objective%", a -> Expr.fn(c -> objective(a[0], c).getName()));
        expr("objective [component] display name of %objective%", a -> new Expr() {
            @Override public List<Object> all(Ctx c) { return List.of(objective(a[0], c).getDisplayName().getString()); }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) { Objective o = objective(a[0], c); o.setDisplayName(Mc.text(v.isEmpty() ? o.getName() : Types.str(v.get(0)))); }
        });
        expr("[objective] display[ ]slot of %objective%", a -> c -> {
            Objective o = objective(a[0], c); List<Object> out = new ArrayList<>();
            for (DisplaySlot s : DisplaySlot.values()) if (Mc.server.getScoreboard().getDisplayObjective(s) == o) out.add(s.getSerializedName());
            return out;
        });
        expr("objective[s] (from|by) [display[ ]]slot[s] %objects% [(of|from) %-scoreboards%]", a -> c -> {
            List<Object> out = new ArrayList<>(); Scoreboard sb = a[1] == null ? Mc.server.getScoreboard() : board(a[1], c);
            for (Object n : a[0].all(c)) {
                String want = Types.str(n).toLowerCase(Locale.ROOT).replace(' ', '_').replace("belowname", "below_name").replace("playerlist", "list");
                for (DisplaySlot s : DisplaySlot.values()) if (s.getSerializedName().equals(want)) { Objective o = sb.getDisplayObjective(s); if (o != null) out.add(o); }
            }
            return out;
        });
        expr("score of %entities/strings% for %objective%", a -> new Expr() {
            @Override public List<Object> all(Ctx c) {
                Objective o = objective(a[1], c); List<Object> out = new ArrayList<>();
                for (Object h : a[0].all(c)) out.add((double) Mc.server.getScoreboard().getOrCreatePlayerScore(holder(h), o).get());
                return out;
            }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) {
                Objective o = objective(a[1], c); int n = v.isEmpty() ? 0 : (int) Types.toNum(v.get(0));
                for (Object h : a[0].all(c)) {
                    var acc = Mc.server.getScoreboard().getOrCreatePlayerScore(holder(h), o);
                    switch (m) { case SET -> acc.set(n); case ADD -> acc.set(acc.get() + n); case REMOVE -> acc.set(acc.get() - n); case DELETE -> acc.reset(); }
                }
            }
        });
        cond("[the] scores of %objects% are modifiable", (c, a) -> modifiable(a[0], c, true));
        cond("[the] scores of %objects% (aren't|are not) modifiable", (c, a) -> modifiable(a[0], c, false));
    }

    private static boolean modifiable(Expr e, Ctx c, boolean want) {
        var l = e.all(c); if (l.isEmpty()) return false;
        for (Object o : l) {
            ObjectiveCriteria cr = o instanceof Objective x ? x.getCriteria() : o instanceof ObjectiveCriteria y ? y : null;
            if (cr == null) throw new SkriptException("Expected an objective or criteria, got " + Types.str(o));
            if (cr.isReadOnly() == want) return false;
        }
        return true;
    }
}
