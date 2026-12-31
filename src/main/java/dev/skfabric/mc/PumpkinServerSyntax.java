package dev.skfabric.mc;

import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.Expr;
import dev.skfabric.engine.SkriptException;
import dev.skfabric.engine.Types;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.List;

import static dev.skfabric.engine.Syntax.effectDetailed;

/**
 * Pumpkin syntax: only entries with concrete, locally supportable semantics are
 * registered here. Unsupported upstream-only operations remain in the parity ledger.
 */
public final class PumpkinServerSyntax {
    private PumpkinServerSyntax() {}

    public static void register() {
        // Source catalog: effect-009-00. Deliberately throws through the normal script
        // error path; it is not swallowed or converted into a successful no-op.
        effectDetailed("cause exception", (c, a, source) -> {
            throw new SkriptException("Script explicitly caused an exception");
        });

        // Source catalog: effect-012-00. The optional destination is constrained to
        // <scripts>/logs so a script cannot write arbitrary paths on the host.
        effectDetailed("log %strings% [(to|in) [file[s]] %-strings%] [with [the|a[n]] severity [of] (1:warning|2:severe)]",
                PumpkinServerSyntax::log);

        // Source catalog: effect-008-00. Use the server's own whitelist API and
        // update the player list state through the public server method.
        effectDetailed("[:un]enforce [the] [server] white[ ]list", (c, a, source) -> {
            if (Mc.server == null) throw new SkriptException("Whitelist can only be changed while the server is running");
            boolean enable = !source.toLowerCase(java.util.Locale.ROOT).startsWith("un");
            Mc.server.setUsingWhitelist(enable);
        });

        // Source catalog: effect-011-00. FIRE_RESISTANT is a vanilla item component.
        effectDetailed("make %itemtypes% [:not] (fire resistant|resistant to fire)", (c, a, source) -> {
            boolean resistant = !source.toLowerCase(java.util.Locale.ROOT).contains("not");
            for (Object value : a[0].all(c)) {
                Mc.setFireResistant(Mc.liveStack(value, "Making an item fire resistant"), resistant);   // real item, not a copy
            }
        });

        // Source catalog: effect-028-00. Only Mob has the vanilla handedness flag;
        // fail explicitly for other LivingEntity implementations instead of no-oping.
        effectDetailed("make %livingentities% (:left|right)( |-)handed", (c, a, source) -> {
            boolean left = source.toLowerCase(java.util.Locale.ROOT).contains("left");
            for (net.minecraft.world.entity.Entity entity : Mc.entities(a[0], c)) {
                if (entity instanceof net.minecraft.world.entity.Mob mob) mob.setLeftHanded(left);
                else throw new SkriptException("Handedness is only supported by mob entities");
            }
        });

        // Source catalog: effect-017-01. Piglins expose the vanilla dancing state.
        effectDetailed("make %livingentities% (stop dancing|not dance)", (c, a, source) -> {
            for (net.minecraft.world.entity.Entity entity : Mc.entities(a[0], c)) {
                Object result = Mc.tryInvoke(entity, "setDancing", false);
                if (result == null && !entity.getClass().getSimpleName().toLowerCase(java.util.Locale.ROOT).contains("piglin"))
                    throw new SkriptException("Dancing is only supported by Piglin entities");
            }
        });
    }

    private static void log(Ctx c, Expr[] a, String source) {
        List<String> lines = a[0].all(c).stream().map(Types::str).toList();
        String message = String.join(System.lineSeparator(), lines);
        String s = source.toLowerCase(java.util.Locale.ROOT);
        if (s.contains("severe")) SkMod.LOG.error(message);
        else if (s.contains("warning")) SkMod.LOG.warn(message);
        else SkMod.LOG.info(message);

        if (a.length > 1 && a[1] != null) {
            if (SkMod.scriptsDir == null) throw new SkriptException("Script log directory is not initialized");
            Object raw = a[1].one(c);
            String filename = raw == null ? "" : Types.str(raw).trim();
            if (filename.isBlank()) throw new SkriptException("Log file name cannot be blank");
            Path root = SkMod.scriptsDir.resolve("logs").normalize();
            Path target = root.resolve(filename).normalize();
            if (!target.startsWith(root) || target.equals(root))
                throw new SkriptException("Log file must stay inside the scripts/logs directory");
            try {
                Files.createDirectories(root);
                Files.createDirectories(target.getParent());
                Files.writeString(target, "[" + Instant.now() + "] " + message + System.lineSeparator(),
                        StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND);
            } catch (IOException ex) {
                throw new SkriptException("Unable to write script log: " + ex.getMessage());
            }
        }
    }
}
