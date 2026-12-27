package dev.skfabric.engine;

import java.time.LocalTime;
import java.util.*;
import java.util.function.Supplier;
import java.util.regex.*;

/**
 * Pumpkin records 521/523: `at <time> [in <worlds>]` (game clock; 0 ticks = 06:00, 18:00 = 12000) and
 * `at <time> in real time` (server wall clock). The game clock is driven by {@link #gameClock}, called from the
 * Minecraft tick hook; the real clock is driven from Bus.tick.
 */
public final class PumpkinBatch14 {
    private PumpkinBatch14() {}

    private record Clock(int target, boolean real, Expr worlds, Bus.Trigger t) {}
    private static final List<Clock> CLOCKS = new ArrayList<>();
    private static final Map<Clock, Long> LAST = new HashMap<>();
    /** Wall-clock source; replaced by tests. */
    public static Supplier<LocalTime> now = LocalTime::now;

    static void clear() { CLOCKS.clear(); LAST.clear(); }
    static int remove(String script) { int b = CLOCKS.size(); CLOCKS.removeIf(c -> script.equals(c.t().script)); return b - CLOCKS.size(); }

    private static final Pattern TIME = Pattern.compile("^(\\d{1,2})(?::(\\d{2}))?(?::\\d{2})?\\s*(am|pm)?$", Pattern.CASE_INSENSITIVE);

    /** Minutes since midnight, or -1 if not a time literal. */
    public static int parseMinutes(String s) {
        Matcher m = TIME.matcher(s.trim()); if (!m.matches()) return -1;
        int h = Integer.parseInt(m.group(1)), mi = m.group(2) == null ? 0 : Integer.parseInt(m.group(2)); String ap = m.group(3);
        if (ap != null) { if (h < 1 || h > 12) return -1; h = h % 12 + (ap.equalsIgnoreCase("pm") ? 12 : 0); }
        else if (m.group(2) == null) return -1;           // a bare number is not a time of day
        if (h > 23 || mi > 59) return -1;
        return h * 60 + mi;
    }
    /** Minecraft day-time tick (0..23999) of a wall-clock minute-of-day. */
    public static int gameTick(int minutes) { return (int) Math.floorMod((minutes - 360) * 1000L / 60, 24000L); }

    static boolean clock(Parser p, String rest, Parser.Node n) {
        Matcher m = Pattern.compile("^(.+?)(?:\\s+in\\s+(.+))?$", Pattern.CASE_INSENSITIVE).matcher(rest.endsWith(":") ? rest.substring(0, rest.length() - 1) : rest);
        if (!m.matches()) return false;
        int mins = parseMinutes(m.group(1)); if (mins < 0) return false;
        String where = m.group(2) == null ? null : m.group(2).trim();
        boolean real = where != null && where.equalsIgnoreCase("real time");
        Expr worlds = where == null || real ? null : p.expr(where, "world");
        Bus.Trigger t = new Bus.Trigger("at", p.file());
        t.body = p.block(n.kids());
        CLOCKS.add(new Clock(real ? mins : gameTick(mins), real, worlds, t));
        return true;
    }

    /** Fires wall-clock triggers once per matching minute. */
    static void realClockTick() {
        if (CLOCKS.isEmpty()) return;
        LocalTime t = now.get(); int mins = t.getHour() * 60 + t.getMinute(); long key = java.time.LocalDate.now().toEpochDay() * 1440L + mins;
        for (Clock c : new ArrayList<>(CLOCKS)) {
            if (!c.real() || c.target() != mins || Objects.equals(LAST.get(c), key)) continue;
            LAST.put(c, key); Ctx x = new Ctx(); x.script = c.t().script; Bus.run(c.t(), x);
        }
    }

    /** Called by the Minecraft layer once per tick per world with that world's current time of day (0..23999). */
    public static void gameClock(Object world, String worldName, long dayTime) {
        if (CLOCKS.isEmpty()) return;
        int tod = (int) Math.floorMod(dayTime, 24000L); long key = Math.floorDiv(dayTime, 24000L) * 24000L + tod;
        for (Clock c : new ArrayList<>(CLOCKS)) {
            if (c.real() || c.target() != tod) continue;
            Ctx probe = new Ctx(); probe.set("world", world);
            if (c.worlds() != null && !c.worlds().all(probe).contains(world)) continue;
            Long prev = LAST.get(c); long id = key + (world == null ? 0 : (long) System.identityHashCode(world) << 32);
            if (prev != null && prev == id) continue;
            LAST.put(c, id); Ctx x = new Ctx(); x.script = c.t().script; x.set("world", world); Bus.run(c.t(), x);
        }
    }

    /** 371: `spawn|summon [<n> of] <entity data> [at <location>]:` runs the spawn effect (n times), then the body with `entity` bound. */
    static boolean spawnSection(Parser p, Parser.Node n, String body, List<Block.Stmt> out) {
        Matcher m = Pattern.compile("^(?:spawn|summon)\\s+(?:(\\d+|\\{[^}]*\\})\\s+of\\s+)?(.+)$", Pattern.CASE_INSENSITIVE).matcher(body);
        if (!m.matches() || n.kids().isEmpty()) return false;
        Expr count = m.group(1) == null ? null : p.expr(m.group(1), "number");
        Block spawn = p.block(List.of(new Parser.Node(n.line(), "spawn " + m.group(2), List.of())));
        Block inner = p.block(n.kids());
        out.add((c, next) -> {
            int times = count == null ? 1 : (int) Math.max(0, Math.min(1000, Types.toNum(count.one(c))));
            step(spawn, inner, c, times, next);
        });
        return true;
    }
    private static void step(Block spawn, Block inner, Ctx c, int left, Runnable next) {
        if (left <= 0 || c.stopped) { next.run(); return; }
        spawn.run(c, () -> inner.run(c, () -> step(spawn, inner, c, left - 1, next)));
    }
}
