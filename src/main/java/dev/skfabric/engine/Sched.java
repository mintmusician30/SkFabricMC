package dev.skfabric.engine;

import java.util.*;

/** Tick scheduler for `wait`. Must be pumped from the server thread once per tick. */
public final class Sched {
    private record Task(long due, Runnable r) {}
    private static final List<Task> TASKS = new ArrayList<>();
    private static long now;

    public static void later(long ticks, Runnable r) {
        if (TASKS.size() >= Limits.maxPendingTasks)
            throw new SkriptException("Too many pending wait/scheduled tasks (" + Limits.maxPendingTasks + ") - possible runaway script");
        TASKS.add(new Task(now + Math.max(1, ticks), r));
    }
    private static int taskIds;
    private static final Set<Integer> CANCELLED = new HashSet<>();
    public static volatile int lastTaskId;
    /** Allocates a script-visible task id (used by `run ... later` sections). */
    public static int newTaskId() { lastTaskId = ++taskIds; return lastTaskId; }
    public static void cancelTask(int id) { CANCELLED.add(id); }
    public static boolean isCancelled(int id) { return CANCELLED.contains(id); }
    public static int pending() { return TASKS.size(); }
    public static void clear() { TASKS.clear(); CANCELLED.clear(); }

    public static void pump() {
        now++;
        if (TASKS.isEmpty()) return;
        List<Task> due = new ArrayList<>();
        for (Iterator<Task> it = TASKS.iterator(); it.hasNext(); ) {
            Task t = it.next();
            if (t.due <= now) { due.add(t); it.remove(); }
        }
        for (Task t : due) {
            try { t.r.run(); } catch (Throwable e) { Bus.error("Scheduled task failed: " + e, e); }
        }
    }
}
