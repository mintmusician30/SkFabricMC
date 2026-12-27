package dev.skfabric.engine;

/**
 * Server-safety limits for script execution. Server-thread only (all engine code is).
 *
 * <p>A "run" is one top-level entry into script code (an event trigger, a command, a timer or a resumed
 * {@code wait}). Each run gets a statement budget and a wall-clock budget; nested entries (a function
 * called from a trigger, an event fired by an effect) share the budget of the outermost run.
 */
public final class Limits {
    public static volatile long maxSteps = 2_000_000L;       // statements per run
    public static volatile long maxMillis = 1_000L;          // wall-clock per run
    public static volatile int maxCallDepth = 128;           // nested function calls
    public static volatile int maxPendingTasks = 20_000;     // outstanding `wait` continuations

    public static volatile int maxSpawnsPerTick = 200;       // entities spawned by scripts per tick
    public static volatile int maxParticlesPerTick = 5000;   // particles emitted by scripts per tick

    private static int depth, callDepth, spawnsThisTick;
    private static long particlesThisTick;
    private static long steps, deadlineNanos;

    private Limits() {}

    /** Runs {@code r} inside a budgeted run (re-entrant: only the outermost call resets the budget). */
    public static void run(Runnable r) {
        if (depth++ == 0) { steps = 0; callDepth = 0; deadlineNanos = System.nanoTime() + maxMillis * 1_000_000L; }
        try { r.run(); } finally { depth--; }
    }

    /** Called once per executed statement. Throws when the current run exceeds its budget. */
    public static void step() {
        if (depth == 0) return;
        if (++steps > maxSteps)
            throw new SkriptException("Script exceeded its execution budget of " + maxSteps + " statements (infinite loop?) - aborted");
        if ((steps & 0xFF) == 0 && System.nanoTime() > deadlineNanos)
            throw new SkriptException("Script ran longer than " + maxMillis + " ms without waiting - aborted");
    }

    public static void enterCall(String fn) {
        if (++callDepth > maxCallDepth) {
            callDepth--;
            throw new SkriptException("Function call depth exceeded " + maxCallDepth + " in '" + fn + "' (runaway recursion?)");
        }
    }
    public static void exitCall() { if (callDepth > 0) callDepth--; }

    /** Call once per server tick. */
    public static void newTick() { spawnsThisTick = 0; particlesThisTick = 0; }
    /** True if one more entity may be spawned this tick (and counts it). */
    public static boolean allowSpawn() { return ++spawnsThisTick <= maxSpawnsPerTick; }
    /** True if {@code n} more particles may be emitted this tick (and counts them). */
    public static boolean allowParticles(long n) { particlesThisTick += n; return particlesThisTick <= maxParticlesPerTick; }

    public static long stepsUsed() { return steps; }
}
