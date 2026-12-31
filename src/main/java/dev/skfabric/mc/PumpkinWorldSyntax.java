package dev.skfabric.mc;

import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.Expr;
import dev.skfabric.engine.SkriptException;
import dev.skfabric.engine.Types;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

import java.util.List;
import java.util.Locale;

import static dev.skfabric.engine.Syntax.condDetailed;

/** Pumpkin syntax: vanilla-backed conditions with explicit negative handling. */
public final class PumpkinWorldSyntax {
    private PumpkinWorldSyntax() {}

    public static void register() {
        // Direct entity line-of-sight checks use the vanilla server-side ray test.
        condDetailed("%livingentities% (has|have) [a[n]] [direct] line of sight to %entities/locations%",
                (c, a, s) -> lineOfSight(c, a, false));
        condDetailed("%livingentities% does(n't| not) have [a[n]] [direct] line of sight to %entities/locations%",
                (c, a, s) -> lineOfSight(c, a, true));
        condDetailed("%livingentities% (has|have) no [direct] line of sight to %entities/locations%",
                (c, a, s) -> lineOfSight(c, a, true));

        // Respawn-location type is determined from the player's stored spawn block (when available).
        condDetailed("[the] respawn location (was|is)[1:(n't| not)] [a[n]] (:bed|respawn anchor)", (c, a, s) -> respawnLocationType(c, s));

        // Dimension-specific respawn-anchor behaviour is exposed by vanilla dimension data.
        condDetailed("respawn anchors do work in %worlds%", (c, a, s) -> worldsAnchor(a[0].all(c), true));
        condDetailed("respawn anchors don't work in %worlds%", (c, a, s) -> worldsAnchor(a[0].all(c), false));

        // Entity visibility: invisible entities are hidden from the given viewer; otherwise visible.
        condDetailed("%entities% are visible for %players%", (c, a, s) -> visibility(c, a, false));
        condDetailed("%players% can see %entities%", (c, a, s) -> visibility(c, a, false, true));
        condDetailed("%entities% are not visible for %players%", (c, a, s) -> visibility(c, a, true));
        condDetailed("%players% can't see %entities%", (c, a, s) -> visibility(c, a, true, true));

        // Inventory capacity is checked using the actual item stack's stackability and limits.
        condDetailed("%inventories% can hold %itemtypes%", (c, a, s) -> inventoryCapacity(c, a, false));
        condDetailed("%inventories% cannot hold %itemtypes%", (c, a, s) -> inventoryCapacity(c, a, true));
        condDetailed("%inventories% (can hold|has [enough] space (for|to hold)) %itemtypes%", (c, a, s) -> inventoryCapacity(c, a, false));
        condDetailed("%inventories% (cannot hold|can't hold|doesn't have [enough] space (for|to hold)|has not [enough] space (for|to hold)) %itemtypes%", (c, a, s) -> inventoryCapacity(c, a, true));

        // Main/offhand raised means the entity is actively using an item in that hand.
        condDetailed("%livingentities%'s main hand is raised", (c, a, s) -> raised(c, a, false, false));
        condDetailed("%livingentities%'s main hand is not raised", (c, a, s) -> raised(c, a, false, true));
        condDetailed("%livingentities%'s off hand is raised", (c, a, s) -> raised(c, a, true, false));
        condDetailed("%livingentities%'s off hand is not raised", (c, a, s) -> raised(c, a, true, true));

        // PvP is a server player-list setting in vanilla, not a per-world rule.
        condDetailed("PvP is enabled", (c, a, s) -> pvp(true));
        condDetailed("PvP is disabled", (c, a, s) -> pvp(false));

        // Item cooldowns are player-specific and use vanilla cooldown tracking.
        condDetailed("%players% have %itemtypes% on item cooldown", (c, a, s) -> cooldown(c, a, true));
        condDetailed("%players% don't have %itemtypes% on item cooldown", (c, a, s) -> cooldown(c, a, false));

        // Directional chunk-loaded condition (catalogue record 158). The direction selects the adjacent chunk from a base location.
        condDetailed("chunk[s] %directions% [%locations%] (is|are)[(1¦(n't|not))] loaded", (c, a, s) -> directionalChunkLoaded(c, a, s));

        // Container lid state is read from the block's OPEN property where supported.
        condDetailed("the lids of %blocks% are open", (c, a, s) -> lids(c, a, true));
        condDetailed("the lids of %blocks% are closed", (c, a, s) -> lids(c, a, false));
        condDetailed("[the] %blocks%'[s] lid[s] (is|are) (open[ed]|close[d])", (c, a, s) -> lids(c, a, s.toLowerCase(Locale.ROOT).contains("open")));
        condDetailed("[the] lid[s] of %blocks% (is|are) (open[ed]|close[d])", (c, a, s) -> lids(c, a, s.toLowerCase(Locale.ROOT).contains("open")));

        // HIDE_TOOLTIP is a vanilla data component. Additional-tooltip is kept distinct.
        condDetailed("the tooltips of %itemtypes% are hidden", (c, a, s) -> tooltip(c, a, true));
        condDetailed("the tooltips of %itemtypes% are shown", (c, a, s) -> tooltip(c, a, false));
    }

    private static boolean directionalChunkLoaded(Ctx c, Expr[] a, String source) {
        Object direction = a[0].one(c);
        Object base = a.length > 1 && a[1] != null ? a[1].one(c) : c.get("location");
        if (base == null) base = c.get("player") != null ? c.get("player") : c.get("entity");
        Loc loc = Mc.locOf(base);
        if (loc == null) return false;
        String d = Types.str(direction).toLowerCase(Locale.ROOT);
        double[] delta = switch (d) {
            case "north" -> new double[]{0, 0, -1}; case "south" -> new double[]{0, 0, 1};
            case "east" -> new double[]{1, 0, 0}; case "west" -> new double[]{-1, 0, 0};
            case "up", "above" -> new double[]{0, 1, 0}; case "down", "below" -> new double[]{0, -1, 0};
            default -> throw new SkriptException("Unknown direction: " + d);
        };
        var pos = net.minecraft.core.BlockPos.containing(loc.x() + delta[0] * 16.0, loc.y(), loc.z() + delta[2] * 16.0);
        boolean loaded = loc.level().hasChunkAt(pos);
        boolean negate = source.toLowerCase(Locale.ROOT).matches(".*\\b(doesn't|does not|isn't|is not|aren't|are not|not)\\b.*");
        return negate != loaded;
    }

    private static boolean respawnLocationType(Ctx c, String source) {
        Object who = c.get("player") != null ? c.get("player") : c.get("entity");
        if (!(who instanceof ServerPlayer player) || Mc.server == null) return false;
        Object pos = Mc.tryInvoke(player, "getRespawnPosition");
        Object dimension = Mc.tryInvoke(player, "getRespawnDimension");
        if (!(pos instanceof net.minecraft.core.BlockPos blockPos) || dimension == null) return false;
        Object level = Mc.tryInvoke(Mc.server, "getLevel", dimension);
        Object state = level == null ? null : Mc.tryInvoke(level, "getBlockState", blockPos);
        Object block = state == null ? null : Mc.tryInvoke(state, "getBlock");
        boolean bed = block instanceof net.minecraft.world.level.block.BedBlock;
        boolean anchor = block instanceof net.minecraft.world.level.block.RespawnAnchorBlock;
        boolean wantsBed = source.toLowerCase(Locale.ROOT).contains("bed");
        boolean matches = wantsBed ? bed : anchor;
        String lower = source.toLowerCase(Locale.ROOT);
        boolean negated = lower.contains("n't") || lower.contains(" not");
        return negated ? !matches : matches;
    }

    private static boolean lineOfSight(Ctx c, Expr[] a, boolean negate) {
        List<Entity> sources = Mc.entities(a[0], c);
        List<Entity> targets = Mc.entities(a[1], c);
        boolean all = !sources.isEmpty() && !targets.isEmpty();
        for (Entity source : sources) {
            if (!(source instanceof LivingEntity living)) return false;
            for (Entity target : targets) {
                if (living.hasLineOfSight(target) == negate) all = false;
            }
        }
        return all;
    }

    private static boolean worldsAnchor(List<Object> values, boolean expected) {
        if (values.isEmpty()) return false;
        for (Object value : values) {
            if (!(value instanceof ServerLevel level)) return false;
            if (level.environmentAttributes().getValue(net.minecraft.world.attribute.EnvironmentAttributes.RESPAWN_ANCHOR_WORKS, net.minecraft.world.phys.Vec3.ZERO) != expected) return false;
        }
        return true;
    }

    private static boolean visibility(Ctx c, Expr[] a, boolean expectedHidden) { return visibility(c, a, expectedHidden, false); }

    private static boolean visibility(Ctx c, Expr[] a, boolean expectedHidden, boolean playerFirst) {
        List<Entity> entities = Mc.entities(a[playerFirst ? 1 : 0], c);
        List<ServerPlayer> viewers = Mc.of(a[playerFirst ? 0 : 1], c, ServerPlayer.class);
        if (entities.isEmpty() || viewers.isEmpty()) return false;
        for (Entity entity : entities) for (ServerPlayer viewer : viewers) {
            boolean hidden = entity.isInvisibleTo(viewer);
            if (hidden != expectedHidden) return false;
        }
        return true;
    }

    private static boolean inventoryCapacity(Ctx c, Expr[] a, boolean expectedCannot) {
        List<Object> inventories = a[0].all(c);
        List<Object> itemValues = a[1].all(c);
        if (inventories.isEmpty() || itemValues.isEmpty()) return false;
        for (Object inv : inventories) {
            Inventory inventory = inv instanceof Inventory i ? i : inv instanceof ServerPlayer p ? p.getInventory() : null;
            if (inventory == null) return false;
            for (Object item : itemValues) {
                ItemStack stack = Mc.stackOf(item);
                boolean can = !stack.isEmpty() && Mc.canFit(inventory, stack.copy());
                if (can == expectedCannot) return false;
            }
        }
        return true;
    }

    private static boolean raised(Ctx c, Expr[] a, boolean offhand, boolean expectedNot) {
        List<Entity> entities = Mc.entities(a[0], c);
        if (entities.isEmpty()) return false;
        for (Entity entity : entities) {
            if (!(entity instanceof LivingEntity living) || !living.isUsingItem()) return expectedNot;
            boolean usingOff = living.getUsedItemHand().name().equalsIgnoreCase("OFF_HAND");
            if (usingOff != offhand) return expectedNot;
        }
        return !expectedNot;
    }

    private static boolean pvp(boolean expected) {
        if (Mc.server == null) return false;
        return Mc.server.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.PVP) == expected;
    }

    private static boolean cooldown(Ctx c, Expr[] a, boolean expected) {
        List<ServerPlayer> players = Mc.of(a[0], c, ServerPlayer.class);
        List<Object> items = a[1].all(c);
        if (players.isEmpty() || items.isEmpty()) return false;
        for (ServerPlayer player : players) for (Object item : items) {
            ItemStack stack = Mc.stackOf(item);
            boolean active = !stack.isEmpty() && player.getCooldowns().isOnCooldown(stack);
            if (active != expected) return false;
        }
        return true;
    }

    private static boolean lids(Ctx c, Expr[] a, boolean expectedOpen) {
        List<Object> blocks = a[0].all(c);
        if (blocks.isEmpty()) return false;
        for (Object value : blocks) {
            if (!(value instanceof Mc.Blk block)) return false;
            var state = block.state();
            if (!state.hasProperty(BlockStateProperties.OPEN) || state.getValue(BlockStateProperties.OPEN) != expectedOpen) return false;
        }
        return true;
    }

    private static boolean tooltip(Ctx c, Expr[] a, boolean expectedHidden) {
        List<Object> items = a[0].all(c);
        if (items.isEmpty()) return false;
        for (Object value : items) {
            ItemStack stack = Mc.stackOf(value);
            if (stack.isEmpty()) return false;
            boolean hidden = Mc.tooltipHidden(stack, false);
            if (hidden != expectedHidden) return false;
        }
        return true;
    }
}
