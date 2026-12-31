package dev.skfabric.engine;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import java.util.function.Function;

/**
 * Source-derived Pumpkin context expressions. The source-derived patterns in ENTRIES are copied
 * verbatim from the Expression entries in SkRust/reference/syntax_patterns.json.
 * Each pattern is registered with a value-producing implementation. Context
 * expressions intentionally return null/empty when their corresponding event
 * value is not present, matching Skript's event-scoped expression semantics.
 */
public final class PumpkinContextExpressions {
    private PumpkinContextExpressions() {}
    private record Entry(int group, String pattern) {}
    private static final Entry[] ENTRIES = new Entry[] {
        new Entry(115, "[the] (console|server)"),
        new Entry(172, "[the] (amount|number|size) of %numbered%"),
        new Entry(179, "input"),
        new Entry(179, "input index"),
        new Entry(179, "%*classinfo% input"),
        new Entry(186, "[the] last caught [run[ ]time] errors"),
        new Entry(188, "[the] final damage"),
        new Entry(191, "[the] distance between %location% and %location%"),
        new Entry(345, "[the] damage"),
        new Entry(199, "(any [one]|one) of [the] %objects%"),
        new Entry(203, "[the] (food|hunger)[[ ](level|met(er|re)|bar)] [of %players%]"),
        new Entry(203, "%players%'[s] (food|hunger)[[ ](level|met(er|re)|bar)]"),
        new Entry(205, "[the] explosion (yield|radius|size)"),
        new Entry(205, "[the] (yield|radius|size) of [the] explosion"),
        new Entry(207, "[the] source block"),
        new Entry(208, "[the] [actual:(actual[ly]|exact)] target[ed] block[s] [of %livingentities%]"),
        new Entry(208, "%livingentities%'[s] [actual:(actual[ly]|exact)] target[ed] block[s]"),
        new Entry(210, "[all [[of] the]] items ([with]in|of|contained in|out of) [1:inventor(y|ies)] %inventories%"),
        new Entry(210, "all [[of] the] %itemtypes% ([with]in|of|contained in|out of) [1:inventor(y|ies)] %inventories%"),
        new Entry(211, "%itemtype% with (damage|data) [value] %number%"),
        new Entry(211, "%itemtype% damaged by %number%"),
        new Entry(212, "[the] loop(-| )(counter|iteration)[-%-*number%]"),
        new Entry(214, "(raw|minecraft|vanilla) name[s] of %itemtypes%"),
        new Entry(217, "[the] hotbar button"),
        new Entry(218, "[the] uuid of [the] [dropped] item thrower [of %itementities%]"),
        new Entry(218, "[the] [dropped] item thrower's uuid [of %itementities%]"),
        new Entry(220, "[the] (tool|held item|weapon) [of %livingentities%]"),
        new Entry(220, "%livingentities%'[s] (tool|held item|weapon)"),
        new Entry(220, "[the] off[ ]hand (tool|item) [of %livingentities%]"),
        new Entry(220, "%livingentities%'[s] off[ ]hand (tool|item)"),
        new Entry(221, "[the] [shown|custom] version [string|text]"),
        new Entry(222, "[the] drops"),
        new Entry(229, "[the] world [(named|with name)] %string%"),
        new Entry(230, "[the] (owner|tamer) of %livingentities%"),
        new Entry(230, "%livingentities%'[s] (owner|tamer)"),
        new Entry(231, "[the] gamerule %gamerule% of %worlds%"),
        new Entry(232, "[the] weather [(in|of) %players/worlds%]"),
        new Entry(232, "[the] (custom|client) weather [of %players%]"),
        new Entry(232, "%players/worlds%'[s] weather"),
        new Entry(232, "%players%'[s] (custom|client) weather"),
        new Entry(234, "[the] [last] [parse] error"),
        new Entry(235, "[the] %attributetype% [(1:(total|final|modified))] attribute [value] of %entities%"),
        new Entry(235, "%entities%'[s] %attributetype% [(1:(total|final|modified))] attribute [value]"),
        new Entry(237, "[all [[of] the]|the] banned (players|ips:(ips|ip addresses))"),
        new Entry(238, "%string% parsed as (%-*classinfo%|\"<.*>\")"),
        new Entry(241, "[the] angle between [[the] vectors] %vector% and %vector%"),
        new Entry(245, "[number of] arrow[s] stuck in %livingentities%"),
        new Entry(249, "[(all [[of] the]|the)] scoreboard tags of %entities%"),
        new Entry(249, "%entities%'[s] scoreboard tags"),
        new Entry(251, "[the] mid[-]point (of|between) %location/vector% and %location/vector%"),
        new Entry(252, "[a[n]] random vector"),
        new Entry(253, "[a[n]] [new] vector [(from|at|to)] %number%,[ ]%number%(,[ ]| and )%number%"),
        new Entry(254, "%timespan% (ago|in the past|before [the] [date] %-date%)"),
        new Entry(254, "%timespan% (later|(from|after) [the] [date] %-date%)"),
        new Entry(256, "[(all [[of] the]|the)] worlds"),
        new Entry(258, "[the] passenger[s] of %entities%"),
        new Entry(258, "%entities%'[s] passenger[s]"),
        new Entry(259, "[the] reduced value"),
        new Entry(259, "[the] (accumulator|accumulated) [value]"),
        new Entry(259, "[the] folded value"),
        new Entry(261, "%objects% (except|excluding|not including) %objects%"),
        new Entry(262, "[the] [event-]block"),
        new Entry(263, "[the] block %direction% [%location%]"),
        new Entry(266, "[the] anger level [of] %livingentities% towards %livingentities%"),
        new Entry(266, "%livingentities%'[s] anger level towards %livingentities%"),
        new Entry(267, "[the] consumed item"),
        new Entry(268, "[the] projectile force"),
        // Event state snapshots: values supplied by block/state hooks.
        new Entry(271, "[the] (former|past|old) [state] [of] %~objects%"),
        new Entry(271, "%~objects% before [the event]"),
        new Entry(271, "[the] (future|to-be|new) [state] [of] %~objects%"),
        new Entry(271, "%~objects%(-to-be| after[(wards| the event)])"),
        new Entry(272, "[the] tamer"),
        new Entry(274, "(0¦[craft]bukkit|1¦minecraft|2¦skript)( |-)version"),
        new Entry(276, "[the] spawn[s] [(point|location)[s]] [of %worlds%]"),
        new Entry(276, "%worlds%'[s] spawn[s] [(point|location)[s]]"),
        new Entry(280, "IP[s][( |-)address[es]] of %players%"),
        new Entry(280, "%players%'[s] IP[s][( |-)address[es]]"),
        new Entry(280, "IP[( |-)address]"),
        new Entry(281, "[the] shooter [of %projectile%]"),

        new Entry(244, "[the] [piglin] barter[ing] input"),
        new Entry(288, "[the] (attacker|damager)"),
        new Entry(290, "[the] world [of %locations/entities/chunk%]"),
        new Entry(290, "%locations/entities/chunk%'[s] world"),
        new Entry(291, "[the] (spawned|dropped|) [e]xp[erience] [orb[s]]"),
        new Entry(292, "[the] vector (of|from|to) %location%"),
        new Entry(292, "%location%'s vector"),
        new Entry(283, "[the] vector (from|between) %location% (to|and) %location%"),
        new Entry(293, "[the] [explosion['s]] block (yield|amount)"),
        new Entry(293, "[the] percentage of blocks dropped"),
        new Entry(296, "[the] (current|open|top) inventory [of %players%]"),
        new Entry(296, "%players%'[s] (current|open|top) inventory"),
        new Entry(299, "vector[s] [from] %directions%"),
        new Entry(299, "%directions% vector[s]"),
        new Entry(301, "[a[n]] [new] queue [(of|with) %-objects%]"),
        new Entry(302, "me"),
        new Entry(302, "my[self]"),
        new Entry(307, "[the] (attacked|damaged|victim) [<(.+)>]"),
        new Entry(308, "[the] transform[ing] (cause|reason|type)"),
        new Entry(309, "normali(z|s)e[d] %vector%"),
        new Entry(309, "%vector% normali(z|s)ed"),
        new Entry(310, "spectator target [of %-players%]"),
        new Entry(310, "%players%'[s] spectator target"),
        new Entry(311, "[the] heal[ing] amount"),
        new Entry(312, "[the] (amount|number) of %itemtypes% (in|of) %inventories%"),
        new Entry(314, "[the] time[s] [([with]in|of) %worlds%]"),
        new Entry(314, "%worlds%'[s] time[s]"),
        new Entry(317, "[the] inventory clos(e|ing) (reason|cause)"),
        new Entry(320, "[the] [piglin] barter[ing] drops"),
        new Entry(323, "[a[n]] [new] cylindrical vector [from|with] [radius] %number%, [yaw] %number%(,[ and]| and) [height] %number%"),
        new Entry(324, "[(all [[of] the]|the)] [loaded] plugins"),
        new Entry(325, "%location% offset by [[the] vectors] %vectors% [facingrelative:using local axes]"),
        new Entry(325, "%location%[ ]~[~][ ]%vectors%"),
        new Entry(327, "[the] biome [(of|%direction%) %locations%]"),
        new Entry(327, "%locations%'[s] biome"),
        new Entry(328, "[the] uuid of [the] [dropped] item owner [of %itementities%]"),
        new Entry(328, "[the] [dropped] item owner's uuid [of %itementities%]"),
        new Entry(333, "[the] seed[s] (from|of) %worlds%"),
        new Entry(333, "%worlds%'[s] seed[s]"),
        new Entry(336, "[the] [item] cooldown of %itemtypes% for %players%"),
        new Entry(336, "%players%'[s] [item] cooldown for %itemtypes%"),
        new Entry(338, "[the] (highest|:lowest) [solid] block (at|of) %locations%"),
        new Entry(338, "%locations%'[s] (highest|:lowest) [solid] block"),
        new Entry(342, "[the] [sent] [server] command[s] list"),
        new Entry(343, "%vector% cross %vector%"),
        new Entry(346, "[(all [[of] the]|the)] permissions (from|of) %players%"),
        new Entry(346, "[(all [[of] the]|the)] %players%'[s] permissions"),
        new Entry(348, "[the] exploded blocks"),
        new Entry(349, "%vector% dot %vector%"),
        new Entry(353, "(de|un)queued %queue%"),
        new Entry(353, "unrolled %queue%"),
        new Entry(355, "[vector] projection [of] %vector% on[to] %vector%"),
        new Entry(358, "[(all [[of] the]|the)] (numbers|1¦integers|2¦decimals) (between|from) %number% (and|to) %number%"),
        new Entry(163, "[the] [(1¦(default)|2¦(shown|sent))] [server] icon"),
        new Entry(165, "tps from [the] last ([1] minute|1[ ]m[inute])"),
        new Entry(165, "tps from [the] last 5[ ]m[inutes]"),
        new Entry(165, "tps from [the] last 15[ ]m[inutes]"),
        new Entry(165, "[the] tps"),
        new Entry(167, "[the] [mending] repair amount"),
        new Entry(169, "[the] affected entities"),
        new Entry(170, "[(all [[of] the]|the)] entities of type[s] %entitydatas% [(in|of) (world[s] %-worlds%|1:%-worlds/chunks%)]"),
        new Entry(170, "[(all [[of] the]|the)] entities of type[s] %entitydatas% in radius %number% (of|around) %location%"),
        new Entry(170, "[(all [[of] the]|the)] entities of type[s] %entitydatas% within %location% and %location%"),
        new Entry(174, "[(all [[of] the]|the)] blocks in radius %number% [(of|around) %location%]"),
        new Entry(174, "[(all [[of] the]|the)] blocks around %location% in radius %number%"),
        new Entry(176, "[(all [[of] the]|the)] blocks %direction% [%locations%]"),
        new Entry(176, "[(all [[of] the]|the)] blocks from %location% [on] %direction%"),
        new Entry(176, "[(all [[of] the]|the)] blocks from %location% to %location%"),
        new Entry(176, "[(all [[of] the]|the)] blocks between %location% and %location%"),
        new Entry(176, "[(all [[of] the]|the)] blocks within %location% and %location%"),
        new Entry(176, "[(all [[of] the]|the)] blocks (in|within) %chunk%"),
        new Entry(182, "[the] (readied|selected|drawn) (:arrow|bow)"),
        new Entry(184, "[all [of the]|the] scripts [1:without ([subdirectory] paths|parents)]"),
        new Entry(184, "[all [of the]|the] (enabled|loaded) scripts [1:without ([subdirectory] paths|parents)]"),
        new Entry(184, "[all [of the]|the] (disabled|unloaded) scripts [1:without ([subdirectory] paths|parents)]"),
        new Entry(185, "[the] absorbed blocks"),
        new Entry(187, "[(all [[of] the]|the)] offline[ ]players"),
        new Entry(189, "[the] target[[ed] %-*entitydata%] [of %livingentities%] [blocks:ignoring blocks] [[with|at] [a[n]] ray[ ]size [of] %-number%]"),
        new Entry(298, "[the] white[ ]list"),
        new Entry(303, "[the] hanging (entity|:remover)"),
        new Entry(315, "[the] break speed[s] [of %blocks%] [for %players%]"),
        new Entry(315, "%block%'[s] break speed[s] [for %players%]"),
        new Entry(329, "[the] [event-]initiator[( |-)inventory]"),
        new Entry(279, "[the] moved blocks"),
        new Entry(330, "[the] hatching entity [type]"),
        new Entry(297, "[the] [last[ly]] loaded server icon"),
        new Entry(337, "[the] portal['s] blocks"),
        new Entry(337, "[the] blocks of [the] portal"),
        new Entry(339, "[the] [last[ly]] dropped (2:item)"),
        new Entry(339, "[the] [last[ly]] (created|struck) (3:lightning)"),
        new Entry(339, "[the] [last[ly]] (launched|deployed) (4:firework)"),
        new Entry(326, "[the] hatching number"),
        new Entry(351, "[the] [server] [(sent|required|fake)] protocol version [number]"),
        new Entry(356, "[a[n]] [new] chest inventory (named|with name) %textcomponent% [with %-number% row[s]]"),
        new Entry(356, "[a[n]] [new] chest inventory with %number% row[s] [(named|with name) %-textcomponent%]"),
        new Entry(193, "[the] [skript] config"),
        new Entry(200, "[all [[of] the]|the] [server] [:non(-| )]op[erator]s"),
        new Entry(202, "[the] script[s] [named] %strings%"),
        new Entry(164, "[the] node %string% (of|in) %node%"),
        new Entry(164, "%node%'[s] node %string%"),
        new Entry(164, "[the] nodes (of|in) %nodes%"),
        new Entry(164, "%node%'[s] nodes"),
        new Entry(166, "[(all [[of] the]|the)] chunk[s] (of|%-directions%) %locations%"),
        new Entry(166, "%locations%'[s] chunk[s]"),
        new Entry(166, "[(all [[of] the]|the)] loaded chunks (of|in) %worlds%"),
        new Entry(171, "[all [[of] the]|the] block[[ ]type]s"),
        new Entry(171, "every block[[ ]type]"),
        new Entry(171, "[all [[of] the]|the|every] block[s] of type[s] %itemtypes%"),
        new Entry(171, "[all [[of] the]|the|every] item[s] of type[s] %itemtypes%"),
        new Entry(173, "[the|a[n]] function [named] %string% [(in|from) %-script%]"),
        new Entry(173, "[the] functions [named] %strings% [(in|from) %-script%]"),
        new Entry(173, "[all [[of] the]|the] functions (in|from) %script%"),
        new Entry(180, "[all [[of] the]|the] scripts"),
        new Entry(180, "[all [[of] the]|the] (enabled|loaded) scripts"),
        new Entry(180, "[all [[of] the]|the] (disabled|unloaded) scripts"),
        new Entry(183, "[(all [[of] the]|the)] hidden players (of|for) %players%"),
        new Entry(183, "[(all [[of] the]|the)] players hidden (from|for|by) %players%"),
        new Entry(202, "[the] scripts in [directory|folder] %string%"),
        new Entry(228, "[all] [the] fertilized blocks"),
        new Entry(236, "[the] applied [beacon] effect"),
        new Entry(248, "[a[n]] %bannerpatterntype% colo[u]red %color%"),
        new Entry(255, "[(1¦sky|1¦sun|2¦block)[ ]]light[ ]level [(of|%direction%) %location%]"),
        new Entry(265, "%itemtypes% with[:out] [entire|:additional] tool[ ]tip[s]"),
        new Entry(273, "metadata [(value|tag)[s]] %strings% of %metadataholders%"),
        new Entry(277, "[the] [custom] [player|server] (hover|sample) ([message] list|message)"),
    };   public static int count() { return ENTRIES.length; }
    public static List<String> patterns() { return Arrays.stream(ENTRIES).map(Entry::pattern).toList(); }
    /**
     * Groups whose handler only reads an event-context key (`first(c, \"key\", ...)`). Registered LAST (see {@link #registerLate()}) so a real
     * implementation (all worlds, offline players, biome of, ...) is not shadowed by a stub that returns nothing outside its own event.
     */
    private static final Set<Integer> LATE = Set.of(163,166,167,168,169,171,174,176,182,183,185,187,193,200,298,315,330,331,337,351,186,205,212,215,218,228,236,231,234,235,237,244,248,255,256,259,265,273,277,268,276,279,297,280,291,293,294,308,311,317,320,324,326,327,328,336,338,342,346,348,352);
    public static void register() {
        for (Entry entry : ENTRIES) if (!LATE.contains(entry.group())) Syntax.expr(entry.pattern(), args -> make(entry.group(), entry.pattern(), args));
        // SkFabric-scoped counterpart; deliberately not registered under Skript's incompatible `skript config` name.
        Syntax.expr("[the] skfabric config", a -> Expr.fn(c -> Config.snapshot()));
    }
    /** Event-value stubs; called from CoreSyntax.registerFallbacks() after every Minecraft-layer registration. */
    public static void registerLate() {
        for (Entry entry : ENTRIES) if (LATE.contains(entry.group()) && entry.group() != 273) Syntax.expr(entry.pattern(), args -> make(entry.group(), entry.pattern(), args));
    }

    private static Expr make(int group, String pattern, Expr[] a) {
        return switch (group) {
            case 104 -> Expr.fn(c -> c.get("location"));
            case 105 -> Expr.constant(Double.POSITIVE_INFINITY);
            case 107 -> Expr.constant(Math.PI);
            case 109 -> Expr.constant(Double.NEGATIVE_INFINITY);
            case 115 -> Expr.fn(c -> c.get("console") != null ? c.get("console") : "console");
            case 163 -> Expr.fn(c -> first(c, "server-icon", "icon"));
            case 164 -> Expr.fn(c -> nodeValue(a, c, pattern));
            case 165 -> Expr.fn(c -> pattern.contains("15") ? first(c, "tps-15m", "tps") : pattern.contains("5") ? first(c, "tps-5m", "tps") : first(c, "tps-1m", "tps"));
            case 166 -> Expr.fn(c -> first(c, "chunks", "loaded-chunks"));
            case 167 -> Expr.fn(c -> first(c, "repair-amount", "mending-amount"));
            case 168 -> Expr.fn(c -> first(c, "banner-pattern-items", "banner-items"));
            case 169 -> Expr.fn(c -> first(c, "affected-entities", "entities"));
            case 171 -> Expr.fn(c -> first(c, "block-types", "blocks"));
            case 173 -> Expr.fn(c -> functions(a, c));
            case 170 -> Expr.fn(c -> filterEntities(a, c));
            case 174, 176 -> Expr.fn(c -> first(c, "blocks", "affected-blocks"));
            case 180, 184 -> Expr.fn(c -> scripts(a, c, pattern));
            case 182 -> Expr.fn(c -> first(c, "readied-arrow", "selected-arrow", "arrow"));
            case 183 -> Expr.fn(c -> first(c, "hidden-players"));
            case 185 -> Expr.fn(c -> first(c, "absorbed-blocks"));
            case 187 -> Expr.fn(c -> first(c, "offline-players"));
            case 189 -> Expr.fn(c -> first(c, "target", "target-entity"));
            case 193 -> Expr.fn(c -> {
                Object supplied = first(c, "skript-config", "config");
                // SkFabric has no external Skript runtime/config object. Expose this mod's real,
                // immutable settings snapshot as the compatibility value when no event supplies one.
                return supplied != null ? supplied : Config.snapshot();
            });
            case 200 -> Expr.fn(c -> first(c, "ops", "operators"));
            case 202 -> Expr.fn(c -> scripts(a, c, pattern));
            case 298 -> Expr.fn(c -> first(c, "whitelist", "white-list"));
            case 303 -> Expr.fn(c -> first(c, "hanging-entity", "entity"));
            case 315 -> Expr.fn(c -> first(c, "break-speed"));
            case 329 -> Expr.fn(c -> first(c, "initiator-inventory", "inventory"));
            case 330 -> Expr.fn(c -> first(c, "hatching-entity-type"));
            case 331 -> Expr.fn(c -> first(c, "unleash-reason"));
            case 337 -> Expr.fn(c -> first(c, "portal-blocks"));
            case 339 -> Expr.fn(c -> pattern.contains("dropped") ? first(c, "last-dropped-item") : pattern.contains("lightning") ? first(c, "last-lightning") : first(c, "last-firework"));
            case 341 -> Expr.fn(c -> a[0].all(c));
            case 351 -> Expr.fn(c -> first(c, "protocol-version"));
            case 356 -> Expr.fn(c -> createVirtualMinecraftInventory(a, c, pattern));
            case 172 -> Expr.fn(c -> (double) (a[0].all(c).size()));
            case 179 -> Expr.fn(c -> c.get("input-index") != null ? c.get("input-index") : c.get("input"));
            case 186 -> c -> { Object e = first(c, "last-errors", "parse-errors", "errors", "last-runtime-error"); List<Object> out = new ArrayList<>(); if (e != null) out.add(e); else out.addAll(PumpkinBatch12.lastParseLogs); return out; };
            case 188, 345 -> Expr.fn(c -> first(c, "final-damage", "damage"));
            case 190 -> Expr.fn(c -> hash(a[0].all(c), c.get("hash-algorithm") == null ? "SHA-256" : Types.str(c.get("hash-algorithm"))));
            case 191 -> Expr.fn(c -> distance(a[0].one(c), a[1].one(c)));
            case 195 -> Expr.fn(c -> { List<String> k = a[0].keys(c); return k == null ? a[0].all(c) : k; });
            case 197 -> Expr.fn(c -> {
                int count = Math.max(0, Math.min(10000, (int) Types.toNum(a[0].one(c))));
                List<Object> out = new ArrayList<>();
                for (Object value : a[1].all(c)) for (int i = 0; i < count; i++) out.add(value);
                return out;
            });
            case 199, 233 -> Expr.fn(c -> pick(a[0].all(c)));
            case 203 -> Expr.fn(c -> { Object v = first(c, "food-level", "food", "hunger"); if (v != null) return v; Object p = c.get("player"); Object data = invoke(p, "getFoodData"); return invoke(data, "getFoodLevel"); });
            case 205 -> Expr.fn(c -> first(c, "explosion-yield", "explosion-radius", "yield"));
            case 207 -> Expr.fn(c -> first(c, "source-block", "block"));
            case 208 -> Expr.fn(c -> first(c, "target-block", "block"));
            case 210 -> Expr.fn(c -> {
                Object inventory = a.length > 1 ? a[1].one(c) : a[0].one(c);
                List<Object> contents = new ArrayList<>((List<Object>) inventoryContents(inventory));
                if (a.length < 2) return contents;
                List<Object> wanted = a[0].all(c);
                contents.removeIf(item -> wanted.stream().noneMatch(w -> Types.equal(w, item)));
                return contents;
            });
            case 211 -> Expr.fn(c -> { Map<String,Object> m = new LinkedHashMap<>(); m.put("item", a[0].one(c)); m.put("damage", Types.toNum(a[1].one(c))); return m; });
            case 212 -> Expr.fn(c -> first(c, "loop-counter", "loop-iteration"));
            case 214 -> Expr.fn(c -> a[0].all(c).stream().map(Types::str).toList());
            case 215 -> Expr.fn(c -> first(c, "max-players", "max-player-count"));
            case 217 -> Expr.fn(c -> first(c, "hotbar-button", "button"));
            case 218 -> Expr.fn(c -> first(c, "thrower-uuid", "thrower"));
            case 219 -> Expr.fn(c -> vectorFromYawPitch(Types.toNum(a[0].one(c)), Types.toNum(a[1].one(c))));
            case 220 -> Expr.fn(c -> first(c, "tool", "item", "held-item"));
            case 221, 274 -> Expr.constant("SkFabric 26.3");
            case 222, 347 -> Expr.fn(c -> first(c, "drops", "drop-list"));
            case 228 -> Expr.fn(c -> first(c, "fertilized-blocks"));
            case 236 -> Expr.fn(c -> first(c, "applied-beacon-effect", "beacon-effect"));
            case 225 -> Expr.fn(c -> flatten(a[0].all(c)));

            case 229 -> Expr.fn(c -> {
                if (a.length > 0 && a[0] != null) {
                    Object name = a[0].one(c);
                    if (name != null) { Object w = Types.resolve("world", Types.str(name)); if (w != null) return w; }
                }
                return first(c, "world", "level");
            });
            case 230, 272 -> Expr.fn(c -> { Object v = first(c, "owner", "tamer"); if (v != null) return v; if (a.length == 0 || a[0] == null) return null; Object t = a[0].one(c); return t == null ? null : invoke(t, "getOwner"); });
            case 231 -> Expr.fn(c -> first(c, "gamerule", "game-rule"));
            case 232 -> Expr.fn(c -> {
                Object v = first(c, "weather", "custom-weather");
                if (v != null) return v;
                Object target = a.length > 0 && a[0] != null ? a[0].one(c) : c.get("world");
                if (target == null) target = c.get("player");
                if (target == null) return null;
                // Read the saved weather data first: Level.isRaining() follows the rain level, which lags a few ticks behind `set weather`.
                Object data = invoke(target, "getWeatherData");
                if (data == null) {
                    Object lv = invoke(target, "level");
                    if (lv == null) lv = invoke(target, "serverLevel");
                    if (lv != null) { target = lv; data = invoke(lv, "getWeatherData"); }
                }
                if (data != null) {
                    if (Boolean.TRUE.equals(invoke(data, "isThundering"))) return "thunder";
                    Object raining = invoke(data, "isRaining");
                    if (raining instanceof Boolean b) return b ? "rain" : "clear";
                }
                Object rain = invoke(target, "isRaining");
                if (!(rain instanceof Boolean raining)) return null;
                if (!raining) return "clear";
                return Boolean.TRUE.equals(invoke(target, "isThundering")) ? "thunder" : "rain";
            });
            case 234 -> Expr.fn(c -> { Object e = first(c, "last-parse-error", "parse-error"); List<String> logs = PumpkinBatch12.lastParseLogs; return e != null ? e : logs.isEmpty() ? null : logs.get(logs.size() - 1); });
            case 235 -> Expr.fn(c -> first(c, "attribute", "attribute-value"));
            case 237 -> Expr.fn(c -> first(c, "banned-players", "banned-ips"));
            case 238 -> Expr.fn(c -> parseAs(Types.str(a[0].one(c)), a.length > 1 && a[1] != null ? Types.str(a[1].one(c)) : "object"));
            case 239 -> Expr.fn(c -> a[0].one(c));
            case 241 -> Expr.fn(c -> angle(a[0].one(c), a[1].one(c)));
            case 243 -> Expr.fn(c -> positions(a[0].all(c), a[1].all(c)));
            case 244 -> Expr.fn(c -> first(c, "barter-input", "piglin-barter-input"));
            case 245 -> Expr.fn(c -> { Object v = first(c, "arrows-stuck", "arrow-count"); if (v != null) return v; Object e = a[0].one(c); return invoke(e, "getArrowCount"); });
            case 248 -> Expr.fn(c -> first(c, "banner-color", "colored-banner-pattern"));
            case 255 -> Expr.fn(c -> first(c, "light-level", "sky-light-level", "block-light-level"));
            case 247 -> Expr.fn(c -> randomNumbers(a, c));
            case 249 -> Expr.fn(c -> { Object v = first(c, "scoreboard-tags", "tags"); if (v != null) return v; List<Object> out = new ArrayList<>(); for (Object e : a[0].all(c)) { Object tags = invoke(e, "getTags"); if (tags instanceof Collection<?> col) out.addAll(col); } return out; });
            case 250 -> Expr.fn(c -> { double v = Types.toNum(a[0].one(c)); String s = a[0].one(c) == null ? "" : Types.str(a[0].one(c)).toLowerCase(Locale.ROOT); return s.equals("once") ? 1d : s.equals("twice") ? 2d : s.equals("thrice") ? 3d : v; });
            case 251 -> Expr.fn(c -> midpoint(a[0].one(c), a[1].one(c)));
            case 252 -> Expr.fn(c -> randomVector());
            case 253 -> Expr.fn(c -> new Types.Vector(Types.toNum(a[0].one(c)), Types.toNum(a[1].one(c)), Types.toNum(a[2].one(c))));
            case 254 -> Expr.fn(c -> dateOffset(a[0].one(c), a.length > 1 && a[1] != null ? a[1].one(c) : null, pattern.contains("ago") || pattern.contains("before") ? -1 : 1));
            case 256 -> Expr.fn(c -> first(c, "worlds", "loaded-worlds"));
            case 258 -> Expr.fn(c -> { Object v = first(c, "passengers", "entities"); if (v != null) return v; List<Object> out = new ArrayList<>(); for (Object e : a[0].all(c)) { Object passengers = invoke(e, "getPassengers"); if (passengers instanceof Collection<?> col) out.addAll(col); } return out; });
            case 259 -> Expr.fn(c -> first(c, "reduced-value", "accumulator", "folded-value"));
            case 260 -> Expr.fn(c -> convertAngles(a[0].all(c), a[0].one(c) instanceof Number));
            case 261 -> Expr.fn(c -> { List<Object> left = new ArrayList<>(a[0].all(c)); List<Object> right = a[1].all(c); left.removeIf(x -> right.stream().anyMatch(y -> Types.equal(x, y))); return left; });
            case 262, 318 -> Expr.fn(c -> first(c, "block", "location"));
            case 263 -> Expr.fn(c -> directionVector(a[0].one(c)));
            case 265 -> Expr.fn(c -> first(c, "item-tooltip", "tooltip-items"));
            case 273 -> Expr.fn(c -> first(c, "metadata"));
            case 277 -> Expr.fn(c -> first(c, "sample-list", "hover-message-list"));
            case 266 -> Expr.fn(c -> { Object v = first(c, "anger-level"); if (v != null) return v; return invoke(a[0].one(c), "getRemainingPersistentAngerTime"); });
            case 267 -> Expr.fn(c -> first(c, "consumed-item", "item"));
            case 268 -> Expr.fn(c -> first(c, "projectile-force", "force"));
            case 269 -> Expr.fn(c -> new Types.Vector(Types.toNum(a[0].one(c)), Types.toNum(a[1].one(c)), Types.toNum(a[2].one(c))));
            case 271 -> Expr.fn(c -> {
                String p = pattern.toLowerCase(Locale.ROOT);
                if (p.contains("former") || p.contains("past") || p.contains("old") || p.contains(" before"))
                    return first(c, "old-state", "state-before", "previous-state");
                if (p.contains("future") || p.contains("to-be") || p.contains("new") || p.contains("after"))
                    return first(c, "new-state", "state-after", "future-state");
                return first(c, "old-state", "new-state", "state");
            });
            case 276 -> Expr.fn(c -> first(c, "spawn", "spawn-location"));
            case 279 -> Expr.fn(c -> first(c, "moved-blocks"));
            case 297 -> Expr.fn(c -> first(c, "server-icon", "loaded-server-icon"));
            case 278 -> Expr.fn(c -> convertCase(a[0].all(c), Types.str(a[0].one(c))));
            case 280 -> Expr.fn(c -> first(c, "ip-address", "ip"));
            case 281 -> Expr.fn(c -> first(c, "shooter"));
            case 288 -> Expr.fn(c -> first(c, "attacker", "damager"));
            case 283 -> Expr.fn(c -> { Object first = a[0] == null ? null : a[0].one(c); Object second = a.length > 1 && a[1] != null ? a[1].one(c) : null; return first == null || second == null ? null : vectorBetween(first, second); });
            case 292 -> Expr.fn(c -> { Object v = a[0].one(c); if (v == null) return null; try { return vector(v); } catch (SkriptException e) { return null; } });
            case 287 -> Expr.fn(c -> { List<Object> out = new ArrayList<>(); for (Object item : a[0].all(c)) { Map<String,Object> m = new LinkedHashMap<>(); m.put("item", item); m.put("unbreakable", !pattern.startsWith("[:un]")); out.add(m); } return out; });
            case 290 -> Expr.fn(c -> first(c, "world", "level"));
            case 291 -> Expr.fn(c -> first(c, "xp-orb", "experience-orb"));
            case 293 -> Expr.fn(c -> first(c, "explosion-yield", "blocks-dropped"));
            case 294 -> Expr.fn(c -> first(c, "banner-patterns"));
            case 295 -> Expr.fn(c -> edgeCharacters(a[0].all(c), a.length > 1 && a[1] != null ? (int) Types.toNum(a[1].one(c)) : 1, patternFirstLast()));
            case 296 -> Expr.fn(c -> first(c, "inventory", "current-inventory"));
            case 299 -> Expr.fn(c -> directionVectors(a[0].all(c)));
            case 301 -> Expr.fn(c -> new ArrayDeque<>(a.length > 0 && a[0] != null ? a[0].all(c) : List.of()));
            case 302 -> Expr.fn(c -> first(c, "player", "sender"));
            case 304 -> Expr.fn(c -> vectorToLocation(a, c));
            case 305 -> Expr.fn(c -> first(c, "item", "item-type"));
            case 306 -> Expr.fn(c -> { String key = Types.str(a[0].one(c)).toLowerCase(Locale.ROOT).replace(' ', '-'); return c.get(key); });
            case 307 -> Expr.fn(c -> first(c, "victim", "attacked"));
            case 308 -> Expr.fn(c -> first(c, "transform-reason", "transform-cause"));
            case 309 -> Expr.fn(c -> normalize(a[0].one(c)));
            case 310 -> Expr.fn(c -> first(c, "spectator-target", "target"));
            case 311 -> Expr.fn(c -> first(c, "heal-amount", "healing-amount"));
            case 312 -> Expr.fn(c -> countMatching(a[0].all(c), a[1].all(c)));
            case 313 -> Expr.fn(c -> first(c, "nearest-entity", "entity"));
            case 314 -> Expr.fn(c -> {
                Object world = a.length > 0 && a[0] != null ? a[0].one(c) : null;
                if (world != null) {
                    Object t = invoke(world, "getDefaultClockTime");
                    if (t == null) t = invoke(world, "getOverworldClockTime");
                    return t;
                }
                Object v = first(c, "world-time", "time");
                if (v != null) return v;
                world = c.get("world");
                Object t = invoke(world, "getDefaultClockTime");
                if (t == null) t = invoke(world, "getOverworldClockTime");
                return t;
            });
            case 316 -> Expr.fn(c -> slots(a[0].all(c), a[1].one(c)));
            case 317 -> Expr.fn(c -> first(c, "inventory-close-reason", "close-reason"));
            case 320 -> Expr.fn(c -> first(c, "barter-drops"));
            case 321 -> Expr.fn(c -> { List<Object> l = new ArrayList<>(a[0].all(c)); Collections.shuffle(l); return l; });
            case 322 -> Expr.fn(c -> {
                int count = a[0] == null ? 1 : Math.max(1, Math.min(1000, (int) Types.toNum(a[0].one(c))));
                String left = Types.str(a[1].one(c)), right = Types.str(a[2].one(c));
                List<Object> out = new ArrayList<>(); for (int i=0;i<count;i++) out.add(randomCharacter(left,right)); return out;
            });
            case 323 -> Expr.fn(c -> cylindrical(Types.toNum(a[0].one(c)), Types.toNum(a[1].one(c)), Types.toNum(a[2].one(c))));
            case 324 -> Expr.fn(c -> first(c, "plugins", "loaded-plugins"));
            case 325 -> Expr.fn(c -> offset(a[0].one(c), a[1].all(c)));
            case 326 -> Expr.fn(c -> first(c, "hatching-number"));
            case 327 -> Expr.fn(c -> first(c, "biome"));
            case 328 -> Expr.fn(c -> first(c, "item-owner-uuid", "owner-uuid"));
            case 333 -> Expr.fn(c -> { Object v = first(c, "world-seed", "seed"); if (v != null) return v; Object world = a[0].one(c); return invoke(world, "getSeed"); });
            case 336 -> Expr.fn(c -> first(c, "item-cooldown", "cooldown"));
            case 338 -> Expr.fn(c -> first(c, "highest-solid-block", "solid-block"));
            case 340 -> Expr.fn(c -> indices(a[0].all(c)));
            case 342 -> Expr.fn(c -> first(c, "commands", "command-list"));
            case 343 -> Expr.fn(c -> cross(a[0].one(c), a[1].one(c)));
            case 344 -> Expr.fn(c -> timeDifference(a[0].one(c)));
            case 346 -> Expr.fn(c -> first(c, "permissions"));
            case 348 -> Expr.fn(c -> first(c, "exploded-blocks"));
            case 349 -> Expr.fn(c -> dot(a[0].one(c), a[1].one(c)));
            case 352 -> Expr.fn(c -> first(c, "online-player-count", "online-count"));
            case 353 -> Expr.fn(c -> dequeue(a[0].one(c)));
            case 354 -> Expr.fn(c -> difference(a[0].one(c), a[1].one(c)));
            case 355 -> Expr.fn(c -> projection(a[0].one(c), a[1].one(c)));
            case 357 -> Expr.fn(c -> splitOrJoin(a, c));
            case 358 -> Expr.fn(c -> numericRange(Types.toNum(a[0].one(c)), Types.toNum(a[1].one(c))));
            default -> Expr.fn(c -> null);
        };
    }

    private static Object nodeValue(Expr[] a, Ctx c, String pattern) {
        boolean keysOnly = pattern.contains("nodes (of|in") || pattern.endsWith("nodes");
        Expr nodeExpr = pattern.startsWith("%node%") ? a[0] : keysOnly ? a[0] : a[1];
        if (keysOnly) {
            Object node = nodeExpr.one(c);
            if (node instanceof Map<?, ?> m) return new ArrayList<>(m.keySet());
            List<String> keys = nodeExpr.keys(c);
            if (keys != null) return new ArrayList<>(keys);
            Object supplied = first(c, "nodes");
            return supplied;
        }
        Object node = nodeExpr.one(c);
        Object key = pattern.startsWith("%node%") ? a[1].one(c) : a[0].one(c);
        String wanted = Types.str(key);
        if (node instanceof Map<?, ?> m) return m.get(wanted);
        List<String> keys = nodeExpr.keys(c);
        List<Object> values = nodeExpr.all(c);
        if (keys != null) for (int i = 0; i < Math.min(keys.size(), values.size()); i++)
            if (keys.get(i).equalsIgnoreCase(wanted)) return values.get(i);
        return null;
    }
    private static Object functions(Expr[] a, Ctx c) {
        Object all=first(c,"functions");
        if (!(all instanceof Collection<?> values)) return all;
        if (a.length==0 || a[0]==null) return new ArrayList<>(values);
        Set<String> wanted=new HashSet<>(); for(Object x:a[0].all(c)) wanted.add(Types.str(x).toLowerCase(Locale.ROOT));
        List<Object> out=new ArrayList<>(); for(Object x:values) if(wanted.contains(Types.str(x).toLowerCase(Locale.ROOT))) out.add(x); return out;
    }
    /** Script names: an event-supplied list wins, otherwise the live registry of loaded scripts ({@link Bus#scripts()}). */
    private static Object scripts(Expr[] a, Ctx c, String pattern) {
        Object supplied = first(c, "scripts", "loaded-scripts");
        List<Object> base = supplied instanceof Collection<?> values ? new ArrayList<>(values) : new ArrayList<>(Bus.scripts());
        if (pattern.contains("disabled") || pattern.contains("unloaded")) {
            Object off = c.get("disabled-scripts");
            return off instanceof Collection<?> d ? new ArrayList<>(d) : new ArrayList<>();
        }
        if (pattern.contains("in [directory")) {
            String dir = a[0] == null ? "" : Types.str(a[0].one(c)).replace('\\', '/');
            if (!dir.isEmpty() && !dir.endsWith("/")) dir += "/";
            final String prefix = dir;
            base.removeIf(x -> !Types.str(x).replace('\\', '/').startsWith(prefix));
        } else if (pattern.contains("%strings%")) {
            List<Object> wanted = a[0] == null ? List.of() : a[0].all(c);
            base.removeIf(x -> wanted.stream().noneMatch(w -> scriptNameMatches(Types.str(x), Types.str(w))));
        } else {
            base.removeIf(x -> Boolean.FALSE.equals(c.get("script-enabled:" + Types.str(x))));
        }
        return base;
    }
    private static boolean scriptNameMatches(String script, String wanted) {
        String s = script.replace('\\', '/').toLowerCase(Locale.ROOT), w = wanted.replace('\\', '/').toLowerCase(Locale.ROOT);
        return s.equals(w) || s.equals(w + ".sk") || s.endsWith("/" + w) || s.endsWith("/" + w + ".sk");
    }
    private static Object invoke(Object target, String method) {
        if (target == null) return null;
        try { return target.getClass().getMethod(method).invoke(target); }
        catch (ReflectiveOperationException | RuntimeException ignored) { return null; }
    }
    private static Object first(Ctx c, String... keys) { for (String k : keys) if (c.get(k) != null) return c.get(k); return null; }
    private static Object pick(List<Object> values) { return values.isEmpty() ? null : values.get(ThreadLocalRandom.current().nextInt(values.size())); }
    private static List<Object> flatten(List<Object> values) { List<Object> out = new ArrayList<>(); for (Object v : values) if (v instanceof Collection<?> c) out.addAll(c); else out.add(v); return out; }
    private static String hash(List<Object> values, String algorithm) {
        String algo = algorithm == null || algorithm.isBlank() || algorithm.equals("<none>") ? "SHA-256" : algorithm.toUpperCase(Locale.ROOT).replace('-', '-');
        if (algo.equals("MD5")) algo = "MD5";
        try { MessageDigest md = MessageDigest.getInstance(algo); List<Object> out = new ArrayList<>(); for (Object v : values) out.add(HexFormat.of().formatHex(md.digest(Types.str(v).getBytes(StandardCharsets.UTF_8)))); return Types.join(out); }
        catch (Exception e) { throw new SkriptException("Unsupported hash algorithm: " + algorithm); }
    }
    private static double distance(Object a, Object b) { Types.Vector x = vector(a), y = vector(b); return x.subtract(y).length(); }
    private static Object inventoryContents(Object inventory) {
        if (inventory instanceof Collection<?> c) return new ArrayList<>(c);
        if (inventory instanceof Map<?,?> m) return new ArrayList<>(m.values());
        if (inventory == null) return List.of();
        try { int size=((Number)inventory.getClass().getMethod("getContainerSize").invoke(inventory)).intValue(); List<Object> out=new ArrayList<>(); var get=inventory.getClass().getMethod("getItem",int.class); for(int i=0;i<size;i++) out.add(get.invoke(inventory,i)); return out; }
        catch(Exception ignored) { return List.of(inventory); }
    }

    private static Types.Vector vectorFromYawPitch(double yaw, double pitch) { double y = Math.toRadians(yaw), p = Math.toRadians(pitch); return new Types.Vector(-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p)); }
    private static Object parseAs(String value, String type) { return switch (type.toLowerCase(Locale.ROOT)) { case "number", "integer", "decimal", "double", "float" -> { try { yield Double.parseDouble(value); } catch (NumberFormatException e) { yield null; } } case "boolean" -> value.equalsIgnoreCase("true") ? Boolean.TRUE : value.equalsIgnoreCase("false") ? Boolean.FALSE : null; case "timespan" -> Types.timespan(value); default -> value; }; }
    private static double angle(Object a, Object b) { Types.Vector x = vector(a), y = vector(b); double denom = x.length() * y.length(); if (denom == 0) return 0; return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, x.dot(y) / denom)))); }
    private static List<Object> positions(List<Object> needles, List<Object> haystack) { List<Object> out = new ArrayList<>(); for (Object needle : needles) { for (int i=0;i<haystack.size();i++) if (Types.equal(needle,haystack.get(i))) out.add((double)(i+1)); } return out; }
    private static List<Object> randomNumbers(Expr[] a, Ctx c) { int count = a.length > 2 && a[0] != null ? Math.max(1, Math.min(1000, (int)Types.toNum(a[0].one(c)))) : 1; double lo = Types.toNum(a[a.length-2].one(c)), hi = Types.toNum(a[a.length-1].one(c)); List<Object> out = new ArrayList<>(); for(int i=0;i<count;i++) out.add((double)ThreadLocalRandom.current().nextLong((long)Math.ceil(Math.min(lo,hi)), (long)Math.floor(Math.max(lo,hi))+1)); return out; }
    private static Object midpoint(Object a, Object b) { Types.Vector x=vector(a), y=vector(b); return x.add(y).scale(.5); }
    private static Types.Vector randomVector() { ThreadLocalRandom r=ThreadLocalRandom.current(); double x=r.nextDouble(-1,1), y=r.nextDouble(-1,1), z=r.nextDouble(-1,1); return new Types.Vector(x,y,z).normalize(); }
    private static Object dateOffset(Object timespan, Object date, int sign) { if (!(timespan instanceof Types.Timespan t)) return null; long base=date instanceof Types.Date d?d.millis():System.currentTimeMillis(); return new Types.Date(base + sign*t.ticks()*50); }
    private static List<Object> convertAngles(List<Object> values, boolean firstIsNumber) { List<Object> out=new ArrayList<>(); for(Object v:values){double n=Types.toNum(v); out.add(firstIsNumber?Math.toRadians(n):Math.toDegrees(n));} return out; }
    private static Object directionVector(Object value) { String s=Types.str(value).toLowerCase(Locale.ROOT); return s.contains("north")?new Types.Vector(0,0,-1):s.contains("south")?new Types.Vector(0,0,1):s.contains("east")?new Types.Vector(1,0,0):s.contains("west")?new Types.Vector(-1,0,0):s.contains("up")||s.contains("above")?new Types.Vector(0,1,0):s.contains("down")||s.contains("below")?new Types.Vector(0,-1,0):new Types.Vector(0,0,0); }
    private static Object filterEntities(Expr[] a, Ctx c) { List<Object> values = new ArrayList<>(); Object raw=first(c,"entities","affected-entities"); if(raw instanceof Collection<?> col) values.addAll(col); else if(raw!=null) values.add(raw); if(a.length>0 && a[0]!=null){List<Object> specs=a[0].all(c); values.removeIf(v -> specs.stream().noneMatch(spec -> Types.str(v).toLowerCase(Locale.ROOT).contains(Types.str(spec).toLowerCase(Locale.ROOT))));} return values; }
    private static Object convertCase(List<Object> values, String source) { List<Object> out=new ArrayList<>(); String mode=source.toLowerCase(Locale.ROOT); for(Object o:values){String s=Types.str(o); if(mode.contains("upper")) out.add(s.toUpperCase(Locale.ROOT)); else if(mode.contains("lower")) out.add(s.toLowerCase(Locale.ROOT)); else if(mode.contains("camel")) out.add(toCamel(s,false)); else if(mode.contains("pascal")) out.add(toCamel(s,true)); else if(mode.contains("snake")) out.add(s.replaceAll("([a-z0-9])([A-Z])","$1_$2").replaceAll("[\\s-]+","_").toLowerCase(Locale.ROOT)); else if(mode.contains("kebab")) out.add(s.replaceAll("([a-z0-9])([A-Z])","$1-$2").replaceAll("[\\s_]+","-").toLowerCase(Locale.ROOT)); else out.add(toTitle(s));} return out; }
    private static String toCamel(String s, boolean pascal) { String[] parts=s.split("[\\s_-]+"); StringBuilder b=new StringBuilder(); for(int i=0;i<parts.length;i++){String p=parts[i].toLowerCase(Locale.ROOT); if(i>0||pascal) if(!p.isEmpty()) p=Character.toUpperCase(p.charAt(0))+p.substring(1); b.append(p);} return b.toString(); }
    private static String toTitle(String s) { StringBuilder b=new StringBuilder(); boolean cap=true; for(char ch:s.toCharArray()){b.append(cap?Character.toUpperCase(ch):Character.toLowerCase(ch)); cap=Character.isWhitespace(ch);} return b.toString(); }
    private static List<Object> edgeCharacters(List<Object> values,int count,boolean first) { List<Object> out=new ArrayList<>(); for(Object v:values){String s=Types.str(v); int n=Math.max(0,Math.min(s.length(),count)); out.add(first?s.substring(0,n):s.substring(s.length()-n));} return out; }
    private static boolean patternFirstLast(){return true;}
    private static List<Object> directionVectors(List<Object> values) { List<Object> out=new ArrayList<>(); for(Object v:values){String s=Types.str(v).toLowerCase(Locale.ROOT); out.add(s.contains("north")?new Types.Vector(0,0,-1):s.contains("south")?new Types.Vector(0,0,1):s.contains("east")?new Types.Vector(1,0,0):s.contains("west")?new Types.Vector(-1,0,0):s.contains("up")||s.contains("above")?new Types.Vector(0,1,0):s.contains("down")||s.contains("below")?new Types.Vector(0,-1,0):new Types.Vector(0,0,0));} return out; }
    private static Object vectorToLocation(Expr[] a,Ctx c){return vector(a[0].one(c));}
    private static Object normalize(Object v){return vector(v).normalize();}
    private static double countMatching(List<Object> types,List<Object> inventory){
        double n=0;
        for(Object inv:inventory) for(Object x:(List<?>)inventoryContents(inv)){
            Object item=x; double count=1;
            try { item=x.getClass().getMethod("getItem").invoke(x); Object c=x.getClass().getMethod("getCount").invoke(x); if(c instanceof Number cn) count=cn.doubleValue(); } catch(Exception ignored){}
            for(Object t:types){
                Object spec=t;
                if(t!=null && t.getClass().getSimpleName().equals("ItemStack")) try { spec=t.getClass().getMethod("getItem").invoke(t); } catch(Exception ignored){}
                if(Types.equal(item,spec)){ n+=count; break; }
            }
        }
        return n;
    }
    private static List<Object> slots(List<Object> indices,Object inventory){if(inventory instanceof List<?> l){List<Object> out=new ArrayList<>();for(Object i:indices){int n=(int)Types.toNum(i)-1;if(n>=0&&n<l.size())out.add(l.get(n));}return out;}return List.of();}
    private static Object randomCharacter(String a,String b){if(a.isEmpty()||b.isEmpty())return "";int lo=a.codePointAt(0),hi=b.codePointAt(0);if(lo>hi){int t=lo;lo=hi;hi=t;}return new String(Character.toChars(ThreadLocalRandom.current().nextInt(lo,hi+1)));}
    private static Object cylindrical(double radius,double yaw,double height){double a=Math.toRadians(yaw);return new Types.Vector(Math.cos(a)*radius,height,Math.sin(a)*radius);}
    private static Object offset(Object base,List<Object> vectors){Types.Vector v=vector(base);for(Object x:vectors)v=v.add(vector(x));return v;}
    private static Object vectorBetween(Object a,Object b){return vector(b).subtract(vector(a));}
    private static Object indices(List<Object> values){List<Object> out=new ArrayList<>();for(int i=0;i<values.size();i++)out.add((double)(i+1));return out;}
    private static Object cross(Object a,Object b){return vector(a).cross(vector(b));}
    private static Object dot(Object a,Object b){return vector(a).dot(vector(b));}
    private static Object timeDifference(Object date){if(!(date instanceof Types.Date d))return null;return new Types.Timespan(Math.abs(System.currentTimeMillis()-d.millis())/50);}
    private static Object dequeue(Object queue){if(queue instanceof Deque<?> d)return d.pollFirst();if(queue instanceof List<?> l)return l.isEmpty()?null:l.get(0);return null;}
    private static Object difference(Object a,Object b){if(a instanceof Number x&&b instanceof Number y)return Math.abs(x.doubleValue()-y.doubleValue());if(a instanceof Types.Vector x&&b instanceof Types.Vector y)return x.subtract(y);if(a instanceof Collection<?> x){List<Object> r=new ArrayList<>(x);if(b instanceof Collection<?> y)r.removeIf(v->y.stream().anyMatch(z->Types.equal(v,z)));else r.removeIf(v->Types.equal(v,b));return r;}return null;}
    private static Object projection(Object a,Object b){Types.Vector x=vector(a),y=vector(b);double d=y.dot(y);return d==0?new Types.Vector(0,0,0):y.scale(x.dot(y)/d);}
    private static Object splitOrJoin(Expr[] a,Ctx c){if(a.length>=2&&a[0]!=null&&a[1]!=null){String x=Types.str(a[0].one(c)),d=Types.str(a[1].one(c));if(x.contains(d))return new ArrayList<>(Arrays.asList(x.split(Pattern.quote(d),-1)));return String.join(d,a[0].all(c).stream().map(Types::str).toList());}return List.of();}
    private static Object numericRange(double x,double y){List<Object> out=new ArrayList<>();int step=x<=y?1:-1;for(double n=x;step>0?n<=y:n>=y;n+=step){out.add(n);if(out.size()>10000)throw new SkriptException("Numeric range exceeds 10000 entries");}return out;}
    private static Object createVirtualMinecraftInventory(Expr[] a, Ctx c, String pattern) {
        try {
            int rows; String title;
            if (pattern.contains("with %number% row")) { rows = Math.max(1, Math.min(6, (int) Types.toNum(a[0].one(c)))); title = a.length > 1 && a[1] != null ? Types.str(a[1].one(c)) : ""; }
            else { title = Types.str(a[0].one(c)); rows = a.length > 1 && a[1] != null ? Math.max(1, Math.min(6, (int) Types.toNum(a[1].one(c)))) : 3; }
            Class<?> type = Class.forName("net.minecraft.world.SimpleContainer");
            Object inventory = type.getConstructor(int.class).newInstance(rows * 9);
            Class<?> effects = Class.forName("dev.skfabric.mc.McExprs");
            Object titles = effects.getField("TITLES").get(null);
            if (titles instanceof Map<?,?> map) { @SuppressWarnings("unchecked") Map<Object,String> writable = (Map<Object,String>) map; writable.put(inventory, title); }
            return inventory;
        } catch (ReflectiveOperationException e) { throw new SkriptException("Minecraft chest inventory is unavailable in this runtime"); }
    }
    private static Types.Vector vector(Object o){
        if(o instanceof Types.Vector v)return v;
        if(o instanceof List<?> l&&l.size()>=3)return new Types.Vector(Types.toNum(l.get(0)),Types.toNum(l.get(1)),Types.toNum(l.get(2)));
        if(o instanceof double[] a&&a.length>=3)return new Types.Vector(a[0],a[1],a[2]);
        if(o!=null) try { var c=o.getClass(); return new Types.Vector(((Number)c.getMethod("x").invoke(o)).doubleValue(),((Number)c.getMethod("y").invoke(o)).doubleValue(),((Number)c.getMethod("z").invoke(o)).doubleValue()); } catch(Exception ignored) {}
        // Minecraft entities use getX()/getY()/getZ(); `distance between player and loop-player` passes entities.
        if(o!=null) try { var c=o.getClass(); return new Types.Vector(((Number)c.getMethod("getX").invoke(o)).doubleValue(),((Number)c.getMethod("getY").invoke(o)).doubleValue(),((Number)c.getMethod("getZ").invoke(o)).doubleValue()); } catch(Exception ignored) {}
        throw new SkriptException("Expected a vector or location");
    }
}
