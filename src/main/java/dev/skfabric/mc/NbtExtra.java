package dev.skfabric.mc;

import com.mojang.serialization.Codec;
import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

import java.util.*;

/**
 * Entity / block-entity NBT, persistent custom data, list + array operations and SNBT helpers (SkBee NBT parity slice).
 * Source-level only: written against 26.3 signatures read with javap, NOT compiled with Gradle/Loom or run in game.
 */
public final class NbtExtra {
    private NbtExtra() {}

    /** Persistent custom data for entities, saved/loaded by Fabric's data attachment API under skfabric:custom_nbt. */
    public static final AttachmentType<CompoundTag> ENTITY_CUSTOM =
            AttachmentRegistry.createPersistent(Identifier.fromNamespaceAndPath("skfabric", "custom_nbt"), CompoundTag.CODEC);

    // ------------------------------------------------------------ entity
    static CompoundTag readEntity(Entity e) {
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, e.registryAccess());
        e.saveWithoutId(out);
        return out.buildResult();
    }
    /** Merges the supplied tag over the live entity's data; unrelated keys survive. Players keep their identity keys. */
    static void mergeEntity(Entity e, CompoundTag patch) {
        CompoundTag merged = readEntity(e);
        merged.merge(patch);
        if (e instanceof Player) merged.remove("UUID");
        try { e.load(TagValueInput.create(ProblemReporter.DISCARDING, e.registryAccess(), merged)); }
        catch (RuntimeException ex) { throw new SkriptException("Could not apply NBT to entity: " + ex.getMessage()); }
    }
    static CompoundTag entityCustom(Entity e) {
        CompoundTag t = ((AttachmentTarget) e).getAttached(ENTITY_CUSTOM);
        return t == null ? new CompoundTag() : t.copy();
    }
    static void setEntityCustom(Entity e, CompoundTag t) {
        if (t == null || t.isEmpty()) ((AttachmentTarget) e).removeAttached(ENTITY_CUSTOM);
        else ((AttachmentTarget) e).setAttached(ENTITY_CUSTOM, t.copy());
    }

    // ------------------------------------------------------------ block entity
    static BlockEntity blockEntity(Object o) {
        if (o instanceof Blk b) return b.level().getBlockEntity(b.pos());
        if (o instanceof Loc l) return l.level().getBlockEntity(l.pos());
        return null;
    }
    static CompoundTag readBlockEntity(BlockEntity be) {
        return be.saveWithFullMetadata(be.getLevel().registryAccess());
    }
    static void mergeBlockEntity(BlockEntity be, CompoundTag patch) {
        CompoundTag merged = readBlockEntity(be);
        merged.merge(patch);
        // position/identity keys are never changed through NBT writes
        for (String k : new String[]{"x", "y", "z", "id"}) { Tag orig = readBlockEntity(be).get(k); if (orig != null) merged.put(k, orig); }
        try {
            be.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING, be.getLevel().registryAccess(), merged));
            be.setChanged();
            be.getLevel().sendBlockUpdated(be.getBlockPos(), be.getBlockState(), be.getBlockState(), 3);
        } catch (RuntimeException ex) { throw new SkriptException("Could not apply NBT to block entity: " + ex.getMessage()); }
    }
    static CompoundTag blockCustom(BlockEntity be) {
        CustomData d = be.components().get(DataComponents.CUSTOM_DATA);
        return d == null ? new CompoundTag() : d.copyTag();
    }
    static void setBlockCustom(BlockEntity be, CompoundTag t) {
        DataComponentMap.Builder b = DataComponentMap.builder().addAll(be.components());
        if (t != null && !t.isEmpty()) b.set(DataComponents.CUSTOM_DATA, CustomData.of(t.copy()));
        else {
            DataComponentMap.Builder without = DataComponentMap.builder();
            for (var entry : be.components()) if (entry.type() != DataComponents.CUSTOM_DATA) copy(without, entry);
            b = without;
        }
        be.setComponents(b.build());
        be.setChanged();
        be.getLevel().sendBlockUpdated(be.getBlockPos(), be.getBlockState(), be.getBlockState(), 3);
    }
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void copy(DataComponentMap.Builder b, net.minecraft.core.component.TypedDataComponent<?> t) { b.set((net.minecraft.core.component.DataComponentType) t.type(), t.value()); }

    // ------------------------------------------------------------ registration
    public static void register() {
        // Whole-entity / whole-block-entity NBT (merge on write; delete is rejected because vanilla has no "remove entity NBT").
        Syntax.expr("[full] [entity] nbt of %entities%", a -> new Expr() {
            @Override public boolean isList() { return true; }
            @Override public List<Object> all(Ctx c) { List<Object> out = new ArrayList<>(); for (Entity e : Mc.of(a[0], c, Entity.class)) out.add(readEntity(e)); return out; }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Expr.Mode mode, List<Object> v) {
                if (mode != Expr.Mode.SET && mode != Expr.Mode.ADD || v.isEmpty()) throw new SkriptException("Entity NBT can only be set/merged, not deleted or removed from");
                CompoundTag patch = AdditionalMinecraft.asCompound(v.get(0));
                for (Entity e : Mc.of(a[0], c, Entity.class)) mergeEntity(e, patch);
            }
        });
        Syntax.expr("[full] block nbt of %objects%", a -> new Expr() {
            @Override public boolean isList() { return true; }
            @Override public List<Object> all(Ctx c) {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) { BlockEntity be = blockEntity(o); if (be != null && be.getLevel() != null) out.add(readBlockEntity(be)); }
                return out;
            }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Expr.Mode mode, List<Object> v) {
                if (mode != Expr.Mode.SET && mode != Expr.Mode.ADD || v.isEmpty()) throw new SkriptException("Block NBT can only be set/merged, not deleted");
                CompoundTag patch = AdditionalMinecraft.asCompound(v.get(0));
                for (Object o : a[0].all(c)) { BlockEntity be = blockEntity(o); if (be != null) mergeBlockEntity(be, patch); }   // blocks without a block entity are skipped
            }
        });
        // Persistent custom data
        Syntax.expr("persistent [custom] nbt of %objects%", a -> new Expr() {
            @Override public boolean isList() { return true; }
            @Override public List<Object> all(Ctx c) {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) {
                    if (o instanceof Entity e) out.add(entityCustom(e));
                    else { BlockEntity be = blockEntity(o); if (be != null && be.getLevel() != null) out.add(blockCustom(be)); }
                }
                return out;
            }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Expr.Mode mode, List<Object> v) {
                CompoundTag t = mode == Expr.Mode.DELETE || v.isEmpty() ? new CompoundTag() : AdditionalMinecraft.asCompound(v.get(0)).copy();
                for (Object o : a[0].all(c)) {
                    if (o instanceof Entity e) setEntityCustom(e, t);
                    else { BlockEntity be = blockEntity(o); if (be != null) setBlockCustom(be, t); }
                }
            }
        });
        // SNBT
        Syntax.expr("snbt of %nbtcompound%", a -> Expr.fn(c -> AdditionalMinecraft.asCompound(a[0].one(c)).toString()));
        Syntax.expr("pretty snbt of %nbtcompound%", a -> Expr.fn(c -> new SnbtPrinter().print(AdditionalMinecraft.asCompound(a[0].one(c)))));
        // Arrays and lists
        for (String kind : new String[]{"byte", "int", "long"}) {
            Syntax.expr("nbt " + kind + " array of %numbers%", a -> Expr.fn(c -> {
                List<Object> src = a[0].all(c);
                return switch (kind) {
                    case "byte" -> { byte[] b = new byte[src.size()]; for (int i = 0; i < b.length; i++) b[i] = (byte) Types.toNum(src.get(i)); yield new ByteArrayTag(b); }
                    case "int" -> { int[] b = new int[src.size()]; for (int i = 0; i < b.length; i++) b[i] = (int) Types.toNum(src.get(i)); yield new IntArrayTag(b); }
                    default -> { long[] b = new long[src.size()]; for (int i = 0; i < b.length; i++) b[i] = (long) Types.toNum(src.get(i)); yield new LongArrayTag(b); }
                };
            }));
        }
        // Typed set: set nbt byte/short/int/long/float/double "path" of <compound> to <number>
        Syntax.effectDetailed("set nbt (byte|short|int|long|float|double) %string% of %nbtcompound% to %number%", (c, a, src) -> {
            String kind = src.toLowerCase(Locale.ROOT).replaceFirst("^\\s*set nbt (\\w+) .*", "$1");
            double v = Types.toNum(a[2].one(c));
            Tag t = switch (kind) {
                case "byte" -> ByteTag.valueOf((byte) v); case "short" -> ShortTag.valueOf((short) v);
                case "int" -> IntTag.valueOf((int) v); case "long" -> LongTag.valueOf((long) v);
                case "float" -> FloatTag.valueOf((float) v); default -> DoubleTag.valueOf(v);
            };
            AdditionalMinecraft.setNbtPath(AdditionalMinecraft.asCompound(a[1].one(c)), Types.str(a[0].one(c)), t);
        });
        // List operations on a path: add / insert / remove by index / size
        Syntax.effect("add %objects% to nbt list %string% of %nbtcompound%", (c, a) -> {
            CompoundTag root = AdditionalMinecraft.asCompound(a[2].one(c));
            String path = Types.str(a[1].one(c));
            Tag cur = AdditionalMinecraft.nbtPath(root, path);
            if (cur == null) { ListTag fresh = new ListTag(); AdditionalMinecraft.setNbtPath(root, path, fresh); cur = AdditionalMinecraft.nbtPath(root, path); }
            if (!(cur instanceof ListTag list)) throw new SkriptException("NBT path '" + path + "' is not a list");
            for (Object o : a[0].all(c)) {
                try { list.add(AdditionalMinecraft.toNbtTag(o)); }
                catch (RuntimeException ex) { throw new SkriptException("NBT list elements must share one tag type: " + ex.getMessage()); }
            }
        });
        Syntax.effect("remove index %number% from nbt list %string% of %nbtcompound%", (c, a) -> {
            Tag cur = AdditionalMinecraft.nbtPath(AdditionalMinecraft.asCompound(a[2].one(c)), Types.str(a[1].one(c)));
            if (!(cur instanceof ListTag list)) throw new SkriptException("NBT path is not a list");
            int i = (int) Types.toNum(a[0].one(c));
            if (i < 0 || i >= list.size()) throw new SkriptException("NBT list index out of range: " + i);
            list.remove(i);
        });
        Syntax.expr("size of nbt list %string% of %nbtcompound%", a -> Expr.fn(c -> {
            Tag cur = AdditionalMinecraft.nbtPath(AdditionalMinecraft.asCompound(a[1].one(c)), Types.str(a[0].one(c)));
            if (cur instanceof ListTag l) return (double) l.size();
            if (cur instanceof ByteArrayTag b) return (double) b.size();
            if (cur instanceof IntArrayTag b) return (double) b.size();
            if (cur instanceof LongArrayTag b) return (double) b.size();
            return null;
        }));
        Syntax.cond("nbt %string% exists in %nbtcompound%", (c, a) -> AdditionalMinecraft.nbtPath(AdditionalMinecraft.asCompound(a[1].one(c)), Types.str(a[0].one(c))) != null);
        // Reconstruct an item from serialized item NBT using the live registry context
        Syntax.expr("item from nbt %nbtcompound%", a -> Expr.fn(c -> {
            if (Mc.server == null) throw new SkriptException("Server not running");
            var ops = Mc.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            var res = net.minecraft.world.item.ItemStack.CODEC.parse(ops, AdditionalMinecraft.asCompound(a[0].one(c)));
            return res.result().orElseThrow(() -> new SkriptException("Invalid item NBT: " + res.error().map(e -> e.message()).orElse("unknown")));
        }));
        Syntax.expr("nbt of item %itemtypes%", a -> Expr.fn(c -> {
            if (Mc.server == null) throw new SkriptException("Server not running");
            var ops = Mc.server.registryAccess().createSerializationContext(NbtOps.INSTANCE);
            List<Object> out = new ArrayList<>();
            for (var s : Mc.of(a[0], c, net.minecraft.world.item.ItemStack.class)) {
                if (s.isEmpty()) continue;   // empty stacks have no serialized form
                var res = net.minecraft.world.item.ItemStack.CODEC.encodeStart(ops, s);
                out.add(res.result().orElseThrow(() -> new SkriptException("Cannot serialize item: " + res.error().map(e -> e.message()).orElse("unknown"))));
            }
            return out;
        }));
    }

    /** Minimal indented SNBT printer (vanilla's visitor API differs between versions; this uses only Tag/CompoundTag/ListTag). */
    static final class SnbtPrinter {
        String print(Tag t) { StringBuilder b = new StringBuilder(); go(t, b, 0); return b.toString(); }
        private void go(Tag t, StringBuilder b, int d) {
            if (t instanceof CompoundTag c && !c.isEmpty()) {
                b.append("{\n"); Iterator<String> it = new TreeSet<>(c.keySet()).iterator();
                while (it.hasNext()) { String k = it.next(); b.append("  ".repeat(d + 1)).append(k).append(": "); go(c.get(k), b, d + 1); if (it.hasNext()) b.append(','); b.append('\n'); }
                b.append("  ".repeat(d)).append('}');
            } else if (t instanceof ListTag l && !l.isEmpty()) {
                b.append("[\n");
                for (int i = 0; i < l.size(); i++) { b.append("  ".repeat(d + 1)); go(l.get(i), b, d + 1); if (i < l.size() - 1) b.append(','); b.append('\n'); }
                b.append("  ".repeat(d)).append(']');
            } else b.append(t);
        }
    }
}
