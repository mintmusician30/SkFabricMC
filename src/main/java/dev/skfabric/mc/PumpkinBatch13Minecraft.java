package dev.skfabric.mc;

import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.Expr;
import dev.skfabric.engine.SkriptException;
import dev.skfabric.engine.Types;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.*;

import static dev.skfabric.engine.Syntax.*;

/**
 * Pumpkin catalog batch 13, Minecraft-facing records. Members that may have moved between 26.x snapshots are reached
 * through Mc.invoke, which fails loudly ("API wasn't found") instead of silently doing nothing.
 * The look-at-part head rotation uses direct 26.3 LivingEntity rotation accessors.
 */
public final class PumpkinBatch13Minecraft {
    private PumpkinBatch13Minecraft() {}

    public static void register() {
        // ---- 139: game version ----
        condDetailed("running [(1¦below)] minecraft %string%", (c, a, s) -> {
            int cmp = PumpkinBatch9Minecraft.versionCompare(Mc.str(a[0], c));
            return s.toLowerCase(Locale.ROOT).contains(" below ") ? cmp < 0 : cmp == 0; });

        // ---- 138: chat visibility (client option: FULL = all messages, SYSTEM = commands/system only, HIDDEN = none) ----
        cond("%player% can see all messages [in chat]", (c, a) -> chat(a[0], c, "FULL", true));
        cond("%player% can only see (commands|system messages) [in chat]", (c, a) -> chat(a[0], c, "SYSTEM", true));
        cond("%player% can('t|[ ]not) see any (command[s]|message[s]) [in chat]", (c, a) -> chat(a[0], c, "HIDDEN", true));
        cond("%player% can('t|[ ]not) see all messages [in chat]", (c, a) -> chat(a[0], c, "FULL", false));
        cond("%player% can('t|[ ]not) only see (commands|system messages) [in chat]", (c, a) -> chat(a[0], c, "SYSTEM", false));

        // ---- 149: IP bans (strings are IP addresses; players use their connection address) ----
        cond("%players/strings% (is|are) IP(-| |)banned", (c, a) -> ipBanned(a[0], c, true));
        cond("%players/strings% (isn't|is not|aren't|are not) IP(-| |)banned", (c, a) -> ipBanned(a[0], c, false));

        // ---- 082: look at an entity's eyes or feet ----
        effectDetailed("(force|make) %livingentities% [to] (face [towards]|look [(at|towards)]) %entity%'s (feet:feet|eyes) [(at|with) [head] [rotation] speed %-number%] [[and] max[imum] [head] pitch %-number%]", (c, a, s) -> lookAtPart(a, c, s));
        effectDetailed("(force|make) %livingentities% [to] (face [towards]|look [(at|towards)]) [the] (feet:feet|eyes) of %entity% [(at|with) [head] [rotation] speed %-number%] [[and] max[imum] [head] pitch %-number%]", (c, a, s) -> lookAtPart(a, c, s));

        // ---- 091-01 / 004-02 / 010-01 ----
        effect("force %livingentities% to (randomly teleport|teleport randomly)", (c, a) -> {
            Random r = new Random();
            for (LivingEntity e : Mc.of(a[0], c, LivingEntity.class)) e.teleportTo(e.getX() + (r.nextDouble() - .5) * 16, e.getY(), e.getZ() + (r.nextDouble() - .5) * 16); });
        effect("transfer %players% to server %string% [on port %-number%]", (c, a) -> {
            String host = Mc.str(a[1], c); int port = (int) Mc.num(a.length > 2 ? a[2] : null, c, 25565);
            for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(new net.minecraft.network.protocol.common.ClientboundTransferPacket(host, port)); });
        effect("send [the] resource pack [from [[the] URL]] %string% with hash %string% to %players%", (c, a) -> {
            String url = Mc.str(a[0], c), hash = Mc.str(a[1], c);
            if (hash.length() != 40) throw new SkriptException("A resource pack hash must be a 40-character SHA-1 hex string");
            UUID id = UUID.nameUUIDFromBytes(url.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            for (ServerPlayer p : Mc.players(a[2], c)) p.connection.send(new net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket(id, url, hash, false, Optional.empty())); });
    }

    private static boolean chat(Expr who, Ctx c, String level, boolean want) {
        List<ServerPlayer> ps = Mc.players(who, c); if (ps.isEmpty()) return false;
        for (ServerPlayer p : ps) {
            Object v = Mc.invoke(p, "getChatVisibility");
            if (String.valueOf(v).equalsIgnoreCase(level) != want) return false;
        }
        return true;
    }
    private static boolean ipBanned(Expr who, Ctx c, boolean want) {
        if (Mc.server == null) return false; List<Object> all = who.all(c); if (all.isEmpty()) return false;
        Object bans = Mc.invoke(Mc.server.getPlayerList(), "getIpBans");
        for (Object o : all) {
            String ip;
            if (o instanceof ServerPlayer p) { String addr = String.valueOf(Mc.invoke(p.connection, "getRemoteAddress")); ip = addr.replaceFirst("^[^/]*/", "").replaceFirst(":\\d+$", ""); }
            else ip = Types.str(o);
            Object r = Mc.invoke(bans, "isBanned", ip);
            if ((r instanceof Boolean b && b) != want) return false;
        }
        return true;
    }
    private static void lookAtPart(Expr[] a, Ctx c, String src) {
        Expr who = a[0], target = a[1];
        Entity t = Mc.of(target, c, Entity.class).stream().findFirst().orElse(null); if (t == null) return;
        boolean feet = src.toLowerCase(Locale.ROOT).contains("feet");
        double tx = t.getX(), ty = feet ? t.getY() : t.getY() + t.getEyeHeight(), tz = t.getZ();
        double speed = Math.max(0, Math.min(360, Mc.num(a.length > 2 ? a[2] : null, c, 360)));
        double maxPitch = Math.max(0, Math.min(90, Mc.num(a.length > 3 ? a[3] : null, c, 90)));
        for (LivingEntity e : Mc.of(who, c, LivingEntity.class)) rotateHeadToward(e, tx, ty, tz, speed, maxPitch);
    }

    private static void rotateHeadToward(LivingEntity e, double tx, double ty, double tz, double speed, double maxPitch) {
        double dx = tx - e.getX(), dy = ty - (e.getY() + e.getEyeHeight()), dz = tz - e.getZ();
        double horizontal = Math.sqrt(dx * dx + dz * dz);
        float targetYaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        float targetPitch = (float) -Math.toDegrees(Math.atan2(dy, horizontal));
        targetPitch = (float) Math.max(-maxPitch, Math.min(maxPitch, targetPitch));
        float currentYaw = e.getYHeadRot(), currentPitch = e.getXRot();
        float nextYaw = currentYaw + (float) Math.max(-speed, Math.min(speed, wrapDegrees(targetYaw - currentYaw)));
        float nextPitch = currentPitch + (float) Math.max(-speed, Math.min(speed, targetPitch - currentPitch));
        e.setYHeadRot(nextYaw);
        e.setXRot((float) Math.max(-maxPitch, Math.min(maxPitch, nextPitch)));
    }

    private static float wrapDegrees(float degrees) {
        float v = degrees % 360.0F;
        if (v >= 180.0F) v -= 360.0F;
        if (v < -180.0F) v += 360.0F;
        return v;
    }
}
