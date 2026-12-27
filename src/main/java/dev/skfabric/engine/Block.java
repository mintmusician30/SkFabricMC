package dev.skfabric.engine;

import java.util.*;
import java.util.function.Predicate;

/**
 * Statement list executed in continuation-passing style so `wait` can suspend without blocking the
 * server thread. The sync/fin flags let purely synchronous statements run in a flat loop (no recursion).
 */
public final class Block {
    public interface Stmt { void run(Ctx c, Runnable next); }

    private final List<Stmt> s;
    boolean loopBody;

    public Block(List<Stmt> s) { this.s = s; }

    public void run(Ctx c, Runnable done) { step(0, c, done); }

    private void step(int i, Ctx c, Runnable done) {
        for (; i < s.size(); i++) {
            if (c.stopped) return;
            Limits.step();
            if (c.cont || c.brk) { loopFlags(c); done.run(); return; }
            if (c.exit > 0) { c.exit--; if (loopBody) c.broke = true; done.run(); return; }
            boolean[] sync = {true}, fin = {false};
            final int nxt = i + 1;
            s.get(i).run(c, () -> { fin[0] = true; if (!sync[0]) step(nxt, c, done); });
            sync[0] = false;
            if (!fin[0]) return;
        }
        if (c.stopped) return;
        if (c.cont || c.brk) loopFlags(c);
        if (c.exit > 0) { c.exit--; if (loopBody) c.broke = true; }
        done.run();
    }

    /** `continue` / `stop loop` bubble up through if-blocks until the enclosing loop body consumes them. */
    private void loopFlags(Ctx c) {
        if (!loopBody) return;
        if (c.brk) c.broke = true;
        c.cont = false; c.brk = false;
    }

    // ---- control flow statements ----
    public static Stmt ifChain(List<Predicate<Ctx>> conds, List<Block> blocks, Block els) {
        return (c, next) -> {
            for (int i = 0; i < conds.size(); i++) if (conds.get(i).test(c)) { blocks.get(i).run(c, next); return; }
            if (els != null) els.run(c, next); else next.run();
        };
    }

    public static Stmt loop(Expr src, Block body) {
        body.loopBody = true;
        return (c, next) -> {
            List<Object> items = new ArrayList<>(src.all(c));
            List<String> keys = src.keys(c);
            if (keys != null && keys.size() != items.size()) keys = null;
            Object pv = c.ev.get("loop-value"), pi = c.ev.get("loop-index"), pc = c.ev.get("loop-counter"), pd = c.ev.get("loop-depth");
            final int depth = (pd instanceof Integer d ? d : 0) + 1;       // 1 = outermost loop, as in Skript's loop-value-1
            Object pdv = c.ev.get("loop-value-" + depth), pdi = c.ev.get("loop-index-" + depth);
            c.ev.put("loop-depth", depth);
            iter(0, items, keys, body, c, depth, () -> {
                restore(c, "loop-value", pv); restore(c, "loop-index", pi); restore(c, "loop-counter", pc); restore(c, "loop-depth", pd);
                restore(c, "loop-value-" + depth, pdv); restore(c, "loop-index-" + depth, pdi);
                next.run();
            });
        };
    }
    private static void restore(Ctx c, String k, Object v) { if (v == null) c.ev.remove(k); else c.ev.put(k, v); }

    /** Integer-like keys become numbers (so `loop-index is 2` works); other keys stay text. */
    private static Object idx(String k) { try { return (double) Long.parseLong(k); } catch (NumberFormatException e) { return k; } }

    private static void iter(int i, List<Object> items, List<String> keys, Block body, Ctx c, int depth, Runnable done) {
        for (; i < items.size(); i++) {
            if (c.stopped) return;
            if (c.broke) { c.broke = false; done.run(); return; }
            c.ev.put("loop-value", items.get(i));
            c.ev.put("loop-index", keys == null ? (Object) (double) (i + 1) : idx(keys.get(i)));
            c.ev.put("loop-value-" + depth, items.get(i));
            c.ev.put("loop-index-" + depth, keys == null ? (Object) (double) (i + 1) : idx(keys.get(i)));
            c.ev.put("loop-counter", (double) (i + 1));   // 1-based iteration number read by `loop counter` / `loop iteration`
            boolean[] sync = {true}, fin = {false};
            final int nxt = i + 1;
            body.run(c, () -> { fin[0] = true; if (!sync[0]) iter(nxt, items, keys, body, c, depth, done); });
            sync[0] = false;
            if (!fin[0]) return;
        }
        if (c.broke) c.broke = false;
        done.run();
    }

    public static Stmt whileLoop(Predicate<Ctx> cond, Block body) {
        body.loopBody = true;
        return (c, next) -> wl(cond, body, c, next);
    }
    private static void wl(Predicate<Ctx> cond, Block body, Ctx c, Runnable next) {
        int guard = 0;
        while (true) {
            if (c.stopped) return;
            if (c.broke) { c.broke = false; next.run(); return; }
            if (!cond.test(c)) { next.run(); return; }
            if (++guard > 1_000_000) throw new SkriptException("while loop ran 1,000,000 times without a wait - aborting");
            boolean[] sync = {true}, fin = {false};
            body.run(c, () -> { fin[0] = true; if (!sync[0]) wl(cond, body, c, next); });
            sync[0] = false;
            if (!fin[0]) return;
        }
    }

    /** `do while <cond>:` runs the body once before testing the condition. */
    public static Stmt doWhile(Predicate<Ctx> cond, Block body) {
        body.loopBody = true;
        return (c, next) -> body.run(c, () -> {
            if (c.stopped) return;
            if (c.broke) { c.broke = false; next.run(); return; }
            wl(cond, body, c, next);
        });
    }

    public static Stmt waitFor(Expr ts) {
        return (c, next) -> {
            Object v = ts.one(c);
            long ticks = v instanceof Types.Timespan t ? t.ticks() : (long) Types.toNum(v);
            Sched.later(ticks, () -> {
                if (c.gen != Bus.generation || c.stopped) return;
                try { Limits.run(next); } catch (Throwable e) { Bus.error("[" + c.script + "] " + e.getMessage(), e); }
            });
        };
    }
}
