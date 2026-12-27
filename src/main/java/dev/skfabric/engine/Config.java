package dev.skfabric.engine;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

/** key=value config (skfabric/config.properties). Unknown/bad keys are reported, never fatal. */
public final class Config {
    private Config() {}
    public static volatile int autosaveSeconds = 300;
    public static volatile boolean enableHeavySk = true;
    public static volatile boolean enableErrorLogging = true;
    /** off, partial (suggest only), or auto (apply only an unambiguous one-token correction). */
    public static volatile String syntaxCorrectionMode = "partial";

    public static final String DEFAULTS = String.join("\n",
            "# SkFabric configuration. Reload with /skript reload.",
            "enable-heavy-sk=true",
            "enable-error-logging=true",
            "syntax-correction-mode=partial",
            "autosave-seconds=300",
            "max-steps-per-run=2000000",
            "max-millis-per-run=1000",
            "max-call-depth=128",
            "max-pending-tasks=20000",
            "max-spawns-per-tick=200",
            "max-particles-per-tick=5000", "");

    /** Immutable snapshot exposed to scripts through the explicitly SkFabric-scoped config expression. */
    public static Map<String, Object> snapshot() {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("enable-heavy-sk", enableHeavySk);
        values.put("enable-error-logging", enableErrorLogging);
        values.put("syntax-correction-mode", syntaxCorrectionMode);
        values.put("autosave-seconds", autosaveSeconds);
        values.put("max-steps-per-run", Limits.maxSteps);
        values.put("max-millis-per-run", Limits.maxMillis);
        values.put("max-call-depth", Limits.maxCallDepth);
        values.put("max-pending-tasks", Limits.maxPendingTasks);
        values.put("max-spawns-per-tick", Limits.maxSpawnsPerTick);
        values.put("max-particles-per-tick", Limits.maxParticlesPerTick);
        return Collections.unmodifiableMap(values);
    }

    /** Applies the text; returns human-readable problems. */
    public static List<String> apply(String text) {
        List<String> problems = new ArrayList<>();
        int ln = 0;
        for (String raw : text.split("\\R")) {
            ln++;
            String l = raw.trim();
            if (l.isEmpty() || l.startsWith("#")) continue;
            int i = l.indexOf('=');
            if (i < 1) { problems.add("config line " + ln + ": expected key=value"); continue; }
            String k = l.substring(0, i).trim().toLowerCase(Locale.ROOT), v = l.substring(i + 1).trim();
            if (k.equals("enable-heavy-sk") || k.equals("enable-error-logging")) {
                if (!v.equalsIgnoreCase("true") && !v.equalsIgnoreCase("false")) { problems.add("config line " + ln + ": " + k + " must be true or false"); continue; }
                if (k.equals("enable-heavy-sk")) enableHeavySk = Boolean.parseBoolean(v);
                else enableErrorLogging = Boolean.parseBoolean(v);
                continue;
            }
            if (k.equals("syntax-correction-mode")) {
                String mode = v.toLowerCase(Locale.ROOT);
                if (!Set.of("off", "partial", "auto").contains(mode)) { problems.add("config line " + ln + ": syntax-correction-mode must be off, partial, or auto"); continue; }
                syntaxCorrectionMode = mode;
                continue;
            }
            long n;
            try { n = Long.parseLong(v); } catch (NumberFormatException e) { problems.add("config line " + ln + ": '" + v + "' is not a whole number"); continue; }
            if (n < 1) { problems.add("config line " + ln + ": " + k + " must be at least 1"); continue; }
            switch (k) {
                case "autosave-seconds" -> autosaveSeconds = (int) Math.min(n, 86400);
                case "max-steps-per-run" -> Limits.maxSteps = n;
                case "max-millis-per-run" -> Limits.maxMillis = n;
                case "max-call-depth" -> Limits.maxCallDepth = (int) Math.min(n, 100_000);
                case "max-pending-tasks" -> Limits.maxPendingTasks = (int) Math.min(n, 10_000_000);
                case "max-spawns-per-tick" -> Limits.maxSpawnsPerTick = (int) Math.min(n, 1_000_000);
                case "max-particles-per-tick" -> Limits.maxParticlesPerTick = (int) Math.min(n, 10_000_000);
                default -> problems.add("config line " + ln + ": unknown key '" + k + "'");
            }
        }
        return problems;
    }

    /** Restores every config setting to its documented default. */
    public static void resetDefaults() {
        autosaveSeconds = 300;
        enableHeavySk = true;
        enableErrorLogging = true;
        syntaxCorrectionMode = "partial";
        Limits.maxSteps = 2_000_000;
        Limits.maxMillis = 1000;
        Limits.maxCallDepth = 128;
        Limits.maxPendingTasks = 20_000;
        Limits.maxSpawnsPerTick = 200;
        Limits.maxParticlesPerTick = 5000;
    }

    /** Returns the bundled default config text, or the inline defaults if the resource is missing. */
    public static String defaultText() {
        try (java.io.InputStream in = Config.class.getResourceAsStream("/skfabric/config.properties")) {
            if (in != null) return new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        } catch (IOException ignored) { }
        return DEFAULTS;
    }

    /** Loads the file, writing defaults if it doesn't exist yet. */
    public static List<String> load(Path file) throws IOException {
        if (file.getParent() != null) Files.createDirectories(file.getParent());
        if (!Files.exists(file)) Files.writeString(file, defaultText());
        resetDefaults();
        return apply(Files.readString(file));
    }
}
