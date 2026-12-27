package dev.skfabric.engine;

import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SkBee-style scheduled sections that run on the server tick scheduler:
 * <pre>
 * run 2 seconds later repeating every 1 second:
 * while &lt;condition&gt; repeating every 5 ticks:
 * </pre>
 * ("async" and "execute task" are accepted; everything runs on the server thread.) A repeating task ends when its body uses `stop`,
 * when the scripts are reloaded, or (for the while form) when the condition turns false.
 */
final class TaskSections {
    private TaskSections() {}

    private static final Pattern RUN = Pattern.compile("^(?:async\\s+)?(?:run|execute)(?:\\s+task)?\\s+(.+?)\\s+later(?:\\s+repeating\\s+every\\s+(.+?))?(?:\\s+(?:globally|in\\s+worlds?\\s+.+|(?:at|on|for)\\s+.+|and\\s+store(?:\\s+task)?\\s+id\\s+in\\s+.+))*$", Pattern.CASE_INSENSITIVE);
    private static final Pattern WHILE = Pattern.compile("^(?:async\\s+)?while\\s+(.+?)\\s+repeating\\s+every\\s+(.+?)(?:\\s+(?:globally|in\\s+worlds?\\s+.+|(?:at|on|for)\\s+.+))?$", Pattern.CASE_INSENSITIVE);

    private static long ticks(Expr e, Ctx c) { Object v = e.one(c); return v instanceof Types.Timespan t ? t.ticks() : (long) Types.toNum(v); }

    private static void runBody(Block body, Ctx c) {
        if (c.gen != Bus.generation) return;
        c.stopped = false;
        try { Limits.run(() -> body.run(c, () -> {})); } catch (Throwable e) { Bus.error("[" + c.script + "] " + e.getMessage(), e); }
    }

    static boolean section(Parser p, Parser.Node n, String body, List<Block.Stmt> out) {
        Matcher m = RUN.matcher(body);
        if (m.matches()) {
            Expr delay = p.expr(m.group(1), "timespan"), every = m.group(2) == null ? null : p.expr(m.group(2), "timespan");
            Block b = p.block(n.kids());
            out.add((c, next) -> {
                long first = ticks(delay, c), period = every == null ? 0 : Math.max(1, ticks(every, c));
                final int taskId = Sched.newTaskId();
                Runnable[] tick = new Runnable[1];
                tick[0] = () -> {
                    if (c.gen != Bus.generation || Sched.isCancelled(taskId)) return;
                    c.set("task-id", (double) taskId);
                    runBody(b, c);
                    boolean ended = c.stopped; c.stopped = false;
                    if (period > 0 && !ended && c.gen == Bus.generation && !Sched.isCancelled(taskId)) Sched.later(period, tick[0]);
                };
                Sched.later(first, tick[0]);
                next.run();
            });
            return true;
        }
        m = WHILE.matcher(body);
        if (m.matches()) {
            Predicate<Ctx> cond = p.cond(m.group(1)); Expr every = p.expr(m.group(2), "timespan");
            Block b = p.block(n.kids());
            out.add((c, next) -> {
                long period = Math.max(1, ticks(every, c));
                Runnable[] tick = new Runnable[1];
                tick[0] = () -> {
                    if (c.gen != Bus.generation || !cond.test(c)) return;
                    runBody(b, c);
                    boolean ended = c.stopped; c.stopped = false;
                    if (!ended && c.gen == Bus.generation) Sched.later(period, tick[0]);
                };
                Sched.later(period, tick[0]);
                next.run();
            });
            return true;
        }
        return false;
    }
}
