package dev.skfabric.engine;

import java.util.*;
import java.util.function.Predicate;

/**
 * Pumpkin catalog batch 16 (pure engine, tested under JDK 21): region syntax, records 563-569.
 * <ul>
 *   <li>563 region contains location (4 patterns), 564 player can build at location (2), 565 member/owner (4 with negations),</li>
 *   <li>566 members/owners of region (3), 567 blocks of region, 568 regions at location, 569 region enter / leave events.</li>
 * </ul>
 * The catalog's directional region lookup is implemented by shifting each supplied location one block in the
 * requested cardinal/vertical direction and returning regions at that shifted position. Regions themselves live in
 * {@link Regions}. The extra {@code create/delete region} and {@code add/remove ... as member/owner} effects are SkFabric
 * additions (the catalog has no way to make a region) and do NOT count towards Pumpkin parity.
 */
public final class PumpkinBatch16 {
    private PumpkinBatch16() {}

    // ------------------------------------------------------------------ helpers
    private static Regions.Region region(Object o) {
        if (o instanceof Regions.Region r) return r;
        return o instanceof CharSequence cs ? Regions.get(cs.toString()) : null;
    }
    private static List<Regions.Region> regions(Expr e, Ctx c) {
        List<Regions.Region> out = new ArrayList<>();
        for (Object o : e.all(c)) { Regions.Region r = region(o); if (r != null) out.add(r); }
        return out;
    }
    private static List<Regions.Point> points(Expr e, Ctx c) {
        List<Regions.Point> out = new ArrayList<>();
        for (Object o : e.all(c)) out.add(Regions.locator.apply(o));      // null entries are kept: "not a position" fails the test
        return out;
    }
    private static List<String> keys(Expr e, Ctx c) {
        List<String> out = new ArrayList<>();
        for (Object o : e.all(c)) { String k = Regions.playerKey.apply(o); out.add(k); }
        return out;
    }
    private static Expr list(java.util.function.Function<Ctx, List<Object>> f) {
        return new Expr() { public boolean isList() { return true; } public List<Object> all(Ctx c) { return f.apply(c); } };
    }

    /** True when every region contains every location (an unknown region name or a non-position makes it false). */
    static boolean contains(Expr regionsE, Expr locsE, Ctx c) {
        List<Object> rs = regionsE.all(c); List<Regions.Point> ps = points(locsE, c);
        if (rs.isEmpty() || ps.isEmpty()) return false;
        for (Object ro : rs) {
            Regions.Region r = region(ro);
            if (r == null) return false;
            for (Regions.Point p : ps) if (p == null || !r.contains(p)) return false;
        }
        return true;
    }
    static boolean person(Expr playersE, Expr regionsE, Ctx c, boolean owner) {
        List<String> ks = keys(playersE, c); List<Object> rs = regionsE.all(c);
        if (ks.isEmpty() || rs.isEmpty()) return false;
        for (Object ro : rs) {
            Regions.Region r = region(ro);
            if (r == null) return false;
            for (String k : ks) if (k == null || !(owner ? r.isOwner(k) : r.isMember(k))) return false;
        }
        return true;
    }
    private static Predicate<Ctx> regionFilter(Expr spec) {
        if (spec == null) return null;
        return c -> {
            Regions.Region now = region(c.get("region"));
            if (now == null) return false;
            for (Object o : spec.all(c)) { Regions.Region want = region(o); if (want != null && want.name.equalsIgnoreCase(now.name)) return true; }
            return false;
        };
    }

    // ------------------------------------------------------------------ registration
    public static void register() {
        // ---- 563: region contains location ----
        Syntax.cond("[the] region %regions% contain[s] [at] %locations%", (c, a) -> contains(a[0], a[1], c));
        Syntax.cond("[the] region %regions% (do|does)(n't| not) contain [at] %locations%", (c, a) -> !contains(a[0], a[1], c));
        Syntax.cond("%locations% (is|are) ([contained] in|part of) [the] region[s] %regions%", (c, a) -> contains(a[1], a[0], c));
        Syntax.cond("%locations% (is|are)(n't| not) (contained in|part of) [the] region[s] %regions%", (c, a) -> !contains(a[1], a[0], c));

        // ---- 564: build permission (free outside regions; owner/member inside) ----
        Syntax.cond("%players% (can|(is|are) allowed to) build [at] %locations%", (c, a) -> canBuild(a[0], a[1], c));
        Syntax.cond("%players% (can('t|not)|(is|are)(n't| not) allowed to) build [at] %locations%", (c, a) -> !canBuild(a[0], a[1], c));

        // ---- 565: member / owner ----
        Syntax.cond("%offlineplayers% (is|are) [a[n]] member of [[the] region] %regions%", (c, a) -> person(a[0], a[1], c, false));
        Syntax.cond("%offlineplayers% (is|are)(n't| not) [a[n]] member of [[the] region] %regions%", (c, a) -> !person(a[0], a[1], c, false));
        Syntax.cond("%offlineplayers% (is|are) [the|a[n]] owner of [[the] region] %regions%", (c, a) -> person(a[0], a[1], c, true));
        Syntax.cond("%offlineplayers% (is|are)(n't| not) [the|a[n]] owner of [[the] region] %regions%", (c, a) -> !person(a[0], a[1], c, true));

        // ---- 566: members / owners ----
        Syntax.expr("[(all|the)] members of [[the] region[s]] %regions%", a -> list(c -> people(a[0], c, false)));
        Syntax.expr("[[the] region[s]] %regions%'[s] members", a -> list(c -> people(a[0], c, false)));
        Syntax.expr("[(all|the)] owner[s] of [[the] region[s]] %regions%", a -> list(c -> people(a[0], c, true)));
        Syntax.expr("[[the] region[s]] %regions%'[s] owner[s]", a -> list(c -> people(a[0], c, true)));

        // ---- 567: blocks of a region ----
        Syntax.expr("[(all|the)] blocks (in|of) [[the] region[s]] %regions%", a -> list(c -> {
            List<Object> out = new ArrayList<>();
            for (Regions.Region r : regions(a[0], c)) out.addAll(Regions.blocks(r));
            return out;
        }));

        // ---- 568: regions at a location ----
        Syntax.expr("[the] region[s] at %locations%", a -> list(c -> {
            LinkedHashSet<Object> out = new LinkedHashSet<>();
            for (Regions.Point p : points(a[0], c)) if (p != null) out.addAll(Regions.at(p));
            return new ArrayList<>(out);
        }));
        // ---- 568: directional region lookup (catalogue: [the] region(s) %direction% %locations%) ----
        // Directional lookup resolves the adjacent block/location first, then returns regions containing it.
        Syntax.expr("[the] region(1¦s|) %direction% %locations%", a -> list(c -> {
            String d = Types.str(a[0].one(c)).toLowerCase(Locale.ROOT).trim();
            double[] v = switch (d) {
                case "north", "north of", "northward" -> new double[]{0, 0, -1};
                case "south", "south of", "southward" -> new double[]{0, 0, 1};
                case "east", "east of", "eastward" -> new double[]{1, 0, 0};
                case "west", "west of", "westward" -> new double[]{-1, 0, 0};
                case "above", "up", "upward", "upwards" -> new double[]{0, 1, 0};
                case "below", "down", "downward", "downwards" -> new double[]{0, -1, 0};
                default -> throw new SkriptException("Unsupported region direction: " + d);
            };
            LinkedHashSet<Object> out = new LinkedHashSet<>();
            for (Object loc : a[1].all(c)) {
                if (loc == null) continue;
                Object shifted = PumpkinBatch17.shift.apply(loc, v[0], v[1], v[2]);
                Regions.Point p = shifted == null ? null : Regions.locator.apply(shifted);
                if (p != null) out.addAll(Regions.at(p));
            }
            return new ArrayList<>(out);
        }));
        // SkFabric extra: look a region up by name (the catalog has no constructor for the %regions% type)
        Syntax.expr("[the] region (named|called) %string%", a -> Expr.fn(c -> Regions.get(Types.str(a[0].one(c)))));

        // ---- 569: region enter / leave (fired by the Minecraft layer's position tracker) ----
        Syntax.event("region enter", "enter[ing] [of] ([a[n]] region|[the] region %-regions%)", a -> regionFilter(a[0]));
        Syntax.event("region enter", "region enter[ing]", a -> null);
        Syntax.event("region leave", "(leav(e|ing)|exit[ing]) [of] ([a[n]] region|[the] region %-regions%)", a -> regionFilter(a[0]));
        Syntax.event("region leave", "region (leav(e|ing)|exit[ing])", a -> null);

        // ---- SkFabric extras: make and manage regions (NOT Pumpkin parity) ----
        Syntax.effect("create [a[n]] region %string% from %location% to %location%", (c, a) ->
                Regions.create(Types.str(a[0].one(c)), Regions.locator.apply(a[1].one(c)), Regions.locator.apply(a[2].one(c))));
        Syntax.effect("(delete|remove) [the] region %string%", (c, a) -> {
            String n = Types.str(a[0].one(c));
            if (!Regions.delete(n)) throw new SkriptException("No region named '" + n + "'");
        });
        Syntax.effectDetailed("add %offlineplayers% as (member|owner) of [the] region %string%", (c, a, s) -> {
            boolean owner = s.toLowerCase(Locale.ROOT).contains(" as owner of ");
            for (String k : keys(a[0], c)) if (k != null) Regions.addPerson(Types.str(a[1].one(c)), k, owner);
        });
        Syntax.effectDetailed("remove %offlineplayers% as (member|owner) of [the] region %string%", (c, a, s) -> {
            boolean owner = s.toLowerCase(Locale.ROOT).contains(" as owner of ");
            for (String k : keys(a[0], c)) if (k != null) Regions.removePerson(Types.str(a[1].one(c)), k, owner);
        });
    }

    private static boolean canBuild(Expr players, Expr locs, Ctx c) {
        List<String> ks = keys(players, c); List<Regions.Point> ps = points(locs, c);
        if (ks.isEmpty() || ps.isEmpty()) return false;
        for (String k : ks) for (Regions.Point p : ps) if (p == null || !Regions.canBuild(k, p)) return false;
        return true;
    }
    private static List<Object> people(Expr regionsE, Ctx c, boolean owners) {
        LinkedHashSet<String> ks = new LinkedHashSet<>();
        for (Regions.Region r : regions(regionsE, c)) ks.addAll(owners ? r.owners : r.members);
        List<Object> out = new ArrayList<>();
        for (String k : ks) out.add(Regions.playerOf.apply(k));
        return out;
    }
}
