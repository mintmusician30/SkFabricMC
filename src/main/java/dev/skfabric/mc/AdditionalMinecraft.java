package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.engine.AdditionalSyntax.FireworkSpec;
import dev.skfabric.mc.Mc.*;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.ShortTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.entity.vehicle.boat.AbstractBoat;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Minecraft half of the "new syntax additions" set (see engine AdditionalSyntax): plugs real game behaviour into its hooks and holds the
 * entry points the mixins call (leash removal / lead drop, vehicle block collision, block can build check).
 * COMPILED against the real 26.3 jars; NOT run in a game, mixin injection points not verified at runtime.
 */
public final class AdditionalMinecraft {
    private AdditionalMinecraft() {}

    public static void register() {
        AdditionalSyntax.hooks = new AdditionalSyntax.Hooks() {
            @Override public void growTree(String type, Object location) {
                Loc l = Mc.locOf(location); if (l == null) throw new SkriptException("Expected a location to grow a tree at");
                PumpkinBatch18Minecraft.growTree(type, l);
            }
            @Override public void launchFirework(List<FireworkSpec> effects, Object location, int duration) { launch(effects, location, duration); }
            @Override public void senseDisturbance(Object entity, Object location) {
                Loc l = Mc.locOf(location); if (l == null) throw new SkriptException("Expected a location for the disturbance");
                if (entity instanceof net.minecraft.world.entity.monster.warden.Warden w)
                    net.minecraft.world.entity.monster.warden.WardenAi.setDisturbanceLocation(w, BlockPos.containing(l.x(), l.y(), l.z()));
            }
        };
        AdditionalSyntax.blockMatcher = Mc::itemMatches;
        AdditionalSyntax.bannerItem = AdditionalMinecraft::bannerPatternItem;
        Syntax.expr("[a[n]] %bannerpatterntype% colo[u]red %color%", a -> Expr.fn(c -> {
            Object t = a[0].one(c);
            AdditionalSyntax.BannerPatternType type = t instanceof AdditionalSyntax.BannerPatternType b ? b : null;
            if (type == null) throw new SkriptException("Unknown banner pattern: " + (t == null ? "<none>" : Types.str(t)));
            return new net.minecraft.world.level.block.entity.BannerPatternLayers.Layer(bannerPatternOf(type), dyeOf(a[1].one(c)));
        }));
        Types.stringifier(o -> o instanceof net.minecraft.world.level.block.entity.BannerPatternLayers.Layer l
                ? l.pattern().unwrapKey().map(k -> k.identifier().getPath()).orElse("pattern") + " colored " + l.color().getName() : null);
        // Vanilla Skript 2.11 item-with-tooltip expression. Return independent item copies;
        // the tooltip display component is changed on the copy, never on the source item.
        tooltipExpression("%itemtypes% with tooltip", false, false);
        tooltipExpression("%itemtypes% without tooltip", true, false);
        tooltipExpression("%itemtypes% with entire tool[ ]tip[s]", false, false);
        tooltipExpression("%itemtypes% without entire tool[ ]tip[s]", true, false);
        tooltipExpression("%itemtypes% with additional tool[ ]tip[s]", false, true);
        tooltipExpression("%itemtypes% without additional tool[ ]tip[s]", true, true);
        // SkBee NBT compatibility on modern Minecraft: item custom data is stored in the
        // minecraft:custom_data component (not legacy ItemStack tag NBT).
        Types.resolver("nbtcompound", text -> {
            try { return TagParser.parseCompoundFully(text); }
            catch (Exception ignored) { return null; }
        });
        Syntax.expr("nbt compound from %string%", a -> Expr.fn(c -> parseNbt(Types.str(a[0].one(c)))));
        // SkBee NBT access: `custom nbt of ...` is normalised to this pattern by the alias table.
        // Reads return copies, but the expression is changeable so typed/untyped tag writes persist.
        Syntax.expr("nbt compound [copy] (of|from) %objects%", a -> new Expr() {
            @Override public List<Object> all(Ctx c) {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) {
                    if (o instanceof CompoundTag tag) out.add(tag.copy());
                    else if (o instanceof ItemStack stack) out.add(customData(stack));
                    else if (o instanceof Entity e) out.add(NbtExtra.entityCustom(e));
                    else { var be = NbtExtra.blockEntity(o); if (be != null && be.getLevel() != null) out.add(NbtExtra.blockCustom(be)); }
                }
                return out;
            }
            @Override public boolean isList() { return true; }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Expr.Mode mode, List<Object> values) {
                CompoundTag supplied = values.isEmpty() ? new CompoundTag() : asCompound(values.get(0));
                List<Object> varVals = new ArrayList<>();
                for (Object o : a[0].all(c)) {
                    if (o instanceof CompoundTag) {
                        varVals.add(mode == Expr.Mode.DELETE ? new CompoundTag() : supplied.copy());
                    } else if (o instanceof ItemStack stack) {
                        if (mode == Expr.Mode.DELETE) stack.remove(DataComponents.CUSTOM_DATA);
                        else stack.set(DataComponents.CUSTOM_DATA, CustomData.of(supplied.copy()));
                    } else if (o instanceof Entity e) {
                        NbtExtra.setEntityCustom(e, mode == Expr.Mode.DELETE ? new CompoundTag() : supplied.copy());
                    } else {
                        var be = NbtExtra.blockEntity(o);
                        if (be != null && be.getLevel() != null) NbtExtra.setBlockCustom(be, mode == Expr.Mode.DELETE ? new CompoundTag() : supplied.copy());
                    }
                }
                if (!varVals.isEmpty() && a[0].changeable()) {
                    try { a[0].change(c, Expr.Mode.SET, varVals); } catch (RuntimeException ignored) { }
                }
            }
        });
        Syntax.expr("%itemtypes% with [custom] item nbt %nbtcompound%", a -> Expr.fn(c -> {
            CompoundTag supplied = asCompound(a[1].one(c));
            List<ItemStack> out = new ArrayList<>();
            for (ItemStack source : Mc.of(a[0], c, ItemStack.class)) {
                ItemStack copy = source.copy();
                copy.set(DataComponents.CUSTOM_DATA, CustomData.of(supplied.copy()));
                out.add(copy);
            }
            return out;
        }));
        Syntax.exprDetailed("%string% of %nbtcompound%", (a, source) -> {
            // Typed tag syntax (`string tag "x" of nbt`, `int tag "y" of nbt`, ...) is owned by the typed
            // nbttype pattern in SkriptGapFillSyntax; do not let this untyped fallback swallow it.
            String low = source == null ? "" : source.trim().toLowerCase(Locale.ROOT);
            if (low.matches("^(byte|short|int|integer|long|float|double|string|boolean|compound|byte array|int array|long array|uuid|double list|float list|long list|int list|compound list|string list)(\\s+tag)?\\s+.*")) return null;
            return new Expr() {
                @Override public List<Object> all(Ctx c) {
                    Tag value = nbtPath(asCompound(a[1].one(c)), Types.str(a[0].one(c)));
                    return value == null ? List.of() : List.of(nbtValue(value));
                }
                @Override public boolean changeable() { return true; }
                @Override public void change(Ctx c, Expr.Mode mode, List<Object> values) {
                    CompoundTag root = asCompound(a[1].one(c));
                    String path = Types.str(a[0].one(c));
                    if (mode == Expr.Mode.DELETE || values.isEmpty()) removeNbtPath(root, path);
                    else setNbtPath(root, path, values.get(0));
                    if (a[1].changeable()) {
                        try { a[1].change(c, Expr.Mode.SET, new ArrayList<>(List.of(root))); } catch (RuntimeException ignored) { /* read-only target */ }
                    }
                }
            };
        });
        // SkBee compatibility: absorption amount property (pure vanilla LivingEntity API; no Paper dependency).
        for (String pattern : new String[]{"[the] absorption amount of %entities%", "%entities%'[s] absorption amount"}) {
            Syntax.expr(pattern, a -> new Expr() {
                @Override public boolean isList() { return true; }
                @Override public List<Object> all(Ctx c) {
                    List<Object> out = new ArrayList<>();
                    for (LivingEntity entity : Mc.of(a[0], c, LivingEntity.class)) out.add((double) entity.getAbsorptionAmount());
                    return out;
                }
                @Override public boolean changeable() { return true; }
                @Override public void change(Ctx c, Expr.Mode mode, List<Object> values) {
                    double amount = values.isEmpty() ? 0 : Types.toNum(values.get(0));
                    for (LivingEntity entity : Mc.of(a[0], c, LivingEntity.class)) {
                        double next = switch (mode) {
                            case SET -> amount;
                            case ADD -> entity.getAbsorptionAmount() + amount;
                            case REMOVE -> entity.getAbsorptionAmount() - amount;
                            case DELETE -> 0;
                        };
                        entity.setAbsorptionAmount((float) Math.max(0, Math.min(entity.getMaxAbsorption(), next)));
                    }
                }
            });
        }
        // `%-itemtypes/blockdatas%` carries a leading '-', which the literal resolver looks up verbatim
        Types.resolver("-itemtypes|-itemtype", Mc::parseItem);
    }

    static CompoundTag parseNbt(String source) {
        try { return TagParser.parseCompoundFully(source); }
        catch (Exception e) { throw new SkriptException("Invalid SNBT compound: " + e.getMessage()); }
    }
    static CompoundTag asCompound(Object value) {
        if (value instanceof CompoundTag tag) return tag;
        if (value instanceof ItemStack stack) return customData(stack);
        throw new SkriptException("Expected an NBT compound");
    }
    private static CompoundTag customData(ItemStack stack) {
        CustomData data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? new CompoundTag() : data.copyTag();
    }
    /** Reads compound keys and list indices, e.g. `items[0].id` or `items;0;id`. */
    static Tag nbtPath(CompoundTag root, String path) {
        List<String> parts = nbtPathParts(path);
        Tag current = root;
        for (String part : parts) {
            if (part.startsWith("[") && part.endsWith("]")) {
                if (!(current instanceof ListTag list)) return null;
                int index = parseNbtIndex(part);
                if (index < 0 || index >= list.size()) return null;
                current = list.get(index);
            } else {
                if (!(current instanceof CompoundTag compound)) return null;
                current = compound.get(part);
                if (current == null) return null;
            }
        }
        return current;
    }

    /** Sets an existing list slot or creates nested compounds; list indices must already exist. */
    static void setNbtPath(CompoundTag root, String path, Object value) {
        List<String> parts = nbtPathParts(path);
        if (parts.isEmpty()) return;
        Tag current = root;
        for (int i = 0; i < parts.size() - 1; i++) {
            String part = parts.get(i);
            if (part.startsWith("[") && part.endsWith("]")) {
                if (!(current instanceof ListTag list)) throw new SkriptException("NBT path expects a list at " + part);
                int index = parseNbtIndex(part);
                if (index < 0 || index >= list.size()) throw new SkriptException("NBT list index out of range: " + index);
                current = list.get(index);
            } else {
                if (!(current instanceof CompoundTag compound)) throw new SkriptException("NBT path expects a compound at " + part);
                Tag child = compound.get(part);
                if (child == null) { child = new CompoundTag(); compound.put(part, child); }
                current = child;
            }
        }
        String leaf = parts.get(parts.size() - 1);
        Tag replacement = toNbtTag(value);
        if (leaf.startsWith("[") && leaf.endsWith("]")) {
            if (!(current instanceof ListTag list)) throw new SkriptException("NBT path expects a list at " + leaf);
            int index = parseNbtIndex(leaf);
            if (index < 0 || index >= list.size()) throw new SkriptException("NBT list index out of range: " + index);
            try { list.set(index, replacement); }
            catch (RuntimeException e) { throw new SkriptException("NBT list elements must have the same tag type"); }
        } else {
            if (!(current instanceof CompoundTag compound)) throw new SkriptException("NBT path expects a compound at " + leaf);
            compound.put(leaf, replacement);
        }
    }

    static void removeNbtPath(CompoundTag root, String path) {
        List<String> parts = nbtPathParts(path);
        if (parts.isEmpty()) return;
        Tag current = root;
        for (int i = 0; i < parts.size() - 1; i++) {
            String part = parts.get(i);
            if (part.startsWith("[") && part.endsWith("]")) {
                if (!(current instanceof ListTag list)) return;
                int index = parseNbtIndex(part);
                if (index < 0 || index >= list.size()) return;
                current = list.get(index);
            } else {
                if (!(current instanceof CompoundTag compound)) return;
                current = compound.get(part);
                if (current == null) return;
            }
        }
        String leaf = parts.get(parts.size() - 1);
        if (leaf.startsWith("[") && leaf.endsWith("]")) {
            if (current instanceof ListTag list) {
                int index = parseNbtIndex(leaf);
                if (index >= 0 && index < list.size()) list.remove(index);
            }
        } else if (current instanceof CompoundTag compound) compound.remove(leaf);
    }

    private static List<String> nbtPathParts(String path) {
        List<String> parts = new ArrayList<>();
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("([^.;\\[\\]]+)|\\[(\\d+)\\]").matcher(path == null ? "" : path.trim());
        while (matcher.find()) parts.add(matcher.group(2) == null ? matcher.group(1).trim() : "[" + matcher.group(2) + "]");
        return parts;
    }

    private static int parseNbtIndex(String token) {
        try { return Integer.parseInt(token.substring(1, token.length() - 1)); }
        catch (RuntimeException e) { throw new SkriptException("Invalid NBT list index: " + token); }
    }

    static Tag toNbtTag(Object value) {
        if (value instanceof Tag tag) return tag.copy();
        if (value instanceof Boolean b) return ByteTag.valueOf((byte) (b ? 1 : 0));
        if (value instanceof Byte n) return ByteTag.valueOf(n);
        if (value instanceof Short n) return ShortTag.valueOf(n);
        if (value instanceof Integer n) return IntTag.valueOf(n);
        if (value instanceof Long n) return LongTag.valueOf(n);
        if (value instanceof Float n) return FloatTag.valueOf(n);
        if (value instanceof Number n) return DoubleTag.valueOf(n.doubleValue());
        return StringTag.valueOf(Types.str(value));
    }
    static Object nbtValue(Tag value) {
        if (value instanceof CompoundTag compound) return compound.copy();
        return value.asNumber().<Object>map(Number::doubleValue).orElseGet(() -> value.asString().orElse(value.toString()));
    }
    private static Object typedNbtValue(Tag tag, String type) {
        try {
            return switch (type) {
                case "string" -> tag.asString().orElseGet(tag::toString);
                case "boolean" -> tag.asBoolean().orElseGet(() -> tag.asNumber().map(n -> n.doubleValue() != 0).orElse(false));
                case "integer" -> tag.asNumber().orElseThrow().intValue();
                case "long" -> tag.asNumber().orElseThrow().longValue();
                case "float" -> tag.asNumber().orElseThrow().floatValue();
                case "double", "number" -> tag.asNumber().orElseThrow().doubleValue();
                default -> nbtValue(tag);
            };
        } catch (RuntimeException e) { throw new SkriptException("NBT tag is not compatible with requested type '" + type + "'"); }
    }

    private static void tooltipExpression(String pattern, boolean hide, boolean additional) {
        Syntax.expr(pattern, a -> Expr.fn(c -> {
            List<ItemStack> out = new ArrayList<>();
            for (ItemStack source : Mc.of(a[0], c, ItemStack.class)) {
                ItemStack copy = source.copy();
                Mc.setTooltipHidden(copy, hide, additional);
                out.add(copy);
            }
            return out;
        }));
    }

    // ------------------------------------------------------------------ coloured banner pattern layers
    /** The vanilla pattern of a banner pattern type, found through the pattern item's own PROVIDES_BANNER_PATTERNS tag so no pattern id is hard-coded. */
    static net.minecraft.core.Holder<net.minecraft.world.level.block.entity.BannerPattern> bannerPatternOf(AdditionalSyntax.BannerPatternType t) {
        ItemStack stack = (ItemStack) bannerPatternItem(t);
        var set = stack.get(DataComponents.PROVIDES_BANNER_PATTERNS);
        if (set == null || set.size() == 0) throw new SkriptException("No banner pattern for '" + t.name() + "' in this Minecraft version");
        return set.get(0);
    }
    /** The dye for a script colour: an exact name match (the colour literal is an RGB int named in McTypes.COLORS), otherwise the nearest dye by RGB. */
    static net.minecraft.world.item.DyeColor dyeOf(Object color) {
        if (color instanceof net.minecraft.world.item.DyeColor d) return d;
        if (color instanceof Number n) {
            int rgb = n.intValue() & 0xFFFFFF;
            for (var e : McTypes.COLORS.entrySet()) if (e.getValue() == rgb) {
                var d = net.minecraft.world.item.DyeColor.byName(e.getKey().replace(' ', '_'), null);
                if (d != null) return d;
            }
            net.minecraft.world.item.DyeColor best = null; long bestDist = Long.MAX_VALUE;
            for (var d : net.minecraft.world.item.DyeColor.values()) {
                int c = d.getTextureDiffuseColor() & 0xFFFFFF;
                long dr = ((c >> 16) & 255) - ((rgb >> 16) & 255), dg = ((c >> 8) & 255) - ((rgb >> 8) & 255), db = (c & 255) - (rgb & 255);
                long dist = dr * dr + dg * dg + db * db;
                if (dist < bestDist) { bestDist = dist; best = d; }
            }
            return best;
        }
        var d = color == null ? null : net.minecraft.world.item.DyeColor.byName(Types.str(color).toLowerCase(Locale.ROOT).replace(' ', '_'), null);
        if (d == null) throw new SkriptException("Expected a dye colour for the banner pattern, got " + (color == null ? "<none>" : Types.str(color)));
        return d;
    }

    // ------------------------------------------------------------------ banner pattern items
    static Object bannerPatternItem(AdditionalSyntax.BannerPatternType t) {
        var item = Mc.val(BuiltInRegistries.ITEM, t.name().replace(' ', '_') + "_banner_pattern");
        if (item == null || !new ItemStack(item).has(DataComponents.PROVIDES_BANNER_PATTERNS)) throw new SkriptException("No banner pattern item for '" + t.name() + "' in this Minecraft version");
        return new ItemStack(item);
    }

    // ------------------------------------------------------------------ fireworks
    static void launch(List<FireworkSpec> specs, Object location, int duration) {
        Loc l = Mc.locOf(location); if (l == null) throw new SkriptException("Expected a location to launch a firework at");
        List<FireworkExplosion> explosions = new ArrayList<>();
        for (FireworkSpec s : specs) {
            FireworkExplosion.Shape shape = FireworkExplosion.Shape.valueOf(s.shape().toUpperCase(Locale.ROOT));
            explosions.add(new FireworkExplosion(shape, new IntArrayList(s.colors()), new IntArrayList(s.fade()), s.trail(), s.flicker()));
        }
        ItemStack rocket = new ItemStack(Items.FIREWORK_ROCKET);
        rocket.set(DataComponents.FIREWORKS, new Fireworks(duration, explosions));
        FireworkRocketEntity e = new FireworkRocketEntity(l.level(), rocket, l.x(), l.y(), l.z(), false);
        l.level().addFreshEntity(e);
        Mc.lastSpawned = e;
    }

    // ------------------------------------------------------------------ leash removal, unleash reason, lead drop control
    private record Pending(Entity holder, String reason) {}
    private static final Map<Entity, Pending> PENDING = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Entity, Pending> CAPTURED = Collections.synchronizedMap(new WeakHashMap<>());

    /** Called (Mob#setLeashData HEAD) while the old leash data is still present: records who held the leash and why it is ending. */
    public static void captureLeash(Mob mob, Entity holder) {
        if (!Bus.has("unleash")) return;
        String reason;
        if (holder == null || holder.isRemoved()) reason = "holder gone";
        else if (mob.distanceTo(holder) > mob.leashSnapDistance()) reason = "distance";
        else if (holder instanceof net.minecraft.world.entity.player.Player) reason = "player unleash";
        else reason = "unknown";
        CAPTURED.put(mob, new Pending(holder, reason));
    }

    /** Called from Mob#onLeashRemoved. The lead item is dropped (or not) right after this by vanilla, so the event is fired from the drop hook when a drop happens, or one task later when none does. */
    public static void onLeashRemoved(Mob mob) {
        if (!Bus.has("unleash") || !(mob.level() instanceof ServerLevel level)) return;
        Pending p = CAPTURED.remove(mob);
        PENDING.put(mob, p != null ? p : new Pending(null, "unknown"));
        level.getServer().execute(() -> { if (PENDING.containsKey(mob)) finish(mob, false); });
    }

    /** Entity#spawnAtLocation HEAD: true cancels the spawn of the lead item (a script blocked it). */
    public static boolean onLeadSpawn(Entity self, ItemLike item) {
        if (item != Items.LEAD || !PENDING.containsKey(self)) return false;
        return !finish(self, true);
    }

    /** Fires the unleash event once; returns whether the lead item should end up dropped. */
    private static boolean finish(Entity self, boolean vanillaDrop) {
        Pending p = PENDING.remove(self);
        if (p == null) return vanillaDrop;
        Ctx result;
        try {
            result = Bus.fire("unleash", c -> {
                c.set("entity", self).set("unleash-reason", p.reason()).set("lead-drop", vanillaDrop);
                if (self.level() instanceof ServerLevel lv) c.set("world", lv);
                if (p.holder() != null) { c.set("holder", p.holder()); if (p.holder() instanceof ServerPlayer sp) c.set("player", sp); }
            });
        } catch (RuntimeException e) { Bus.error("[hooks] unleash: " + e, e); return vanillaDrop; }
        boolean drop = !Boolean.FALSE.equals(result.get("lead-drop")) && Boolean.TRUE.equals(result.get("lead-drop"));
        if (!vanillaDrop && drop && self.level() instanceof ServerLevel lv) self.spawnAtLocation(lv, Items.LEAD);   // forced: vanilla did not drop it
        return drop;
    }

    // ------------------------------------------------------------------ vehicle block collision
    /** Entity#move RETURN: fires `vehicle block collision` for minecarts and boats that hit a solid block while moving. */
    public static void onVehicleMove(Entity e, Vec3 requested) {
        if (!Bus.has("vehicle block collision") || !(e.level() instanceof ServerLevel level)) return;
        if (!(e instanceof AbstractMinecart) && !(e instanceof AbstractBoat)) return;
        if (!e.horizontalCollision && !e.verticalCollision) return;
        BlockPos hit = collidingBlock(level, e, requested);
        if (hit == null) return;
        try {
            Bus.fire("vehicle block collision", c -> c.set("vehicle", e).set("entity", e).set("block", new Blk(level, hit)).set("world", level)
                    .set("location", new Loc(level, hit.getX() + 0.5, hit.getY() + 0.5, hit.getZ() + 0.5, 0, 0)));
        } catch (RuntimeException ex) { Bus.error("[hooks] vehicle block collision: " + ex, ex); }
    }

    /** The solid block the vehicle ran into: the nearest block with a collision shape inside the box swept along the requested movement. */
    static BlockPos collidingBlock(ServerLevel level, Entity e, Vec3 requested) {
        AABB probe = e.getBoundingBox().expandTowards(requested).inflate(1.0E-3);
        Vec3 centre = e.position();
        BlockPos best = null; double bestDist = Double.MAX_VALUE;
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(probe.minX, probe.minY, probe.minZ), BlockPos.containing(probe.maxX, probe.maxY, probe.maxZ))) {
            BlockState st = level.getBlockState(p);
            if (st.isAir()) continue;
            var shape = st.getCollisionShape(level, p);
            if (shape.isEmpty() || !shape.bounds().move(p).intersects(probe)) continue;
            double d = p.distToCenterSqr(centre.x, centre.y, centre.z);
            if (d < bestDist) { bestDist = d; best = p.immutable(); }
        }
        return best;
    }

    // ------------------------------------------------------------------ block can build check
    /** BlockItem#canPlace RETURN: fires `block can build check` with the vanilla result; scripts may change it. */
    public static boolean canBuild(BlockPlaceContext ctx, BlockState state, boolean vanilla) {
        if (!Bus.has("block can build") || !(ctx.getLevel() instanceof ServerLevel level)) return vanilla;
        try {
            BlockPos pos = ctx.getClickedPos();
            Ctx r = Bus.fire("block can build", c -> {
                c.set("block", new Blk(level, pos)).set("world", level).set("blockdata", state).set("item", ctx.getItemInHand()).set("can-build", vanilla)
                        .set("location", new Loc(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 0, 0));
                if (ctx.getPlayer() instanceof ServerPlayer sp) c.set("player", sp);
            });
            return AdditionalSyntax.canBuildResult(r);
        } catch (RuntimeException e) { Bus.error("[hooks] block can build: " + e, e); return vanilla; }
    }
}
