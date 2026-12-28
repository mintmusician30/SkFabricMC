package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import dev.skfabric.mc.Mc.Loc;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementProgress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.RangedAttackMob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.entity.BaseContainerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

import static dev.skfabric.engine.Syntax.*;

/**
 * Remaining-syntax list, part 1 (SkBee rows 1-100), Minecraft layer. Compiled against the real 26.3 server jar; not run in game.
 * Fabric has no region threading, so "owned by current region" is always true; Paper-only concepts are documented per handler.
 */
public final class SkBeeRemainingMinecraft {
    private SkBeeRemainingMinecraft() {}

    /** A chunk coordinate in a world, produced by the chunk expressions below. */
    public record ChunkRef(ServerLevel level, int cx, int cz) {
        @Override public String toString() { return "chunk " + cx + "," + cz + " of " + Mc.worldName(level); }
        LevelChunk load() { return level.getChunk(cx, cz); }
    }

    /** Viewer uuid -> uuids of players the viewer has been told to hide from the tab list. */
    private static final Map<UUID, Set<UUID>> UNLISTED = new HashMap<>();

    // ------------------------------------------------------------------ helpers
    private static Loc lastLoc(Expr[] a, Ctx c) {
        for (int i = a.length - 1; i >= 0; i--) if (a[i] != null) { for (Object o : a[i].all(c)) { Loc l = Mc.locOf(o); if (l != null) return l; } }
        return null;
    }
    private static Loc needLastLoc(Expr[] a, Ctx c) {
        Loc l = lastLoc(a, c); if (l == null) throw new SkriptException("Expected a location"); return l;
    }

    // `%directions% %locations%` is two adjacent placeholders, which the pattern engine cannot split reliably when the pair is optional.
    // So every such effect is registered twice: the original catalogue pattern, plus a form with explicit direction words.
    private static final String DIRLOC = "(at|above|below|(north|south|east|west) of|(in front|behind|left|right) of) %locations%";
    private interface LocEff { void run(Ctx c, Expr[] b, int li, String src); }
    private static void locEffect(String pattern, LocEff h) {
        int dirIdx = 0; int at = pattern.indexOf("%directions%");
        for (int i = pattern.indexOf('%'); i >= 0 && i < at; i = pattern.indexOf('%', i + 1)) { int j = pattern.indexOf('%', i + 1); if (j < 0 || j > at) break; dirIdx++; i = j; }
        final int di = dirIdx;
        effectDetailed(pattern.replace("[%directions% %locations%]", "[" + DIRLOC + "]").replace("%directions% %locations%", DIRLOC), (c, b, src) -> h.run(c, b, di, src));
        effectDetailed(pattern, (c, a, src) -> {
            Expr[] b = new Expr[a.length - 1];
            for (int i = 0, k = 0; i < a.length; i++) if (i != di) b[k++] = a[i];
            h.run(c, b, di, src);
        });
    }
    private static Loc at(Expr e, Ctx c, String src) {
        Loc l = e == null ? null : lastLoc(new Expr[]{e}, c);
        if (l == null) { Loc ev = Mc.locOf(c.get("player")); if (ev == null) throw new SkriptException("Expected a location"); return ev; }
        String s = src.toLowerCase(Locale.ROOT);
        double dx = 0, dy = 0, dz = 0;
        if (s.contains(" above ")) dy = 1; else if (s.contains(" below ")) dy = -1;
        else if (s.contains(" north of ")) dz = -1; else if (s.contains(" south of ")) dz = 1;
        else if (s.contains(" east of ")) dx = 1; else if (s.contains(" west of ")) dx = -1;
        return new Loc(l.level(), l.x() + dx, l.y() + dy, l.z() + dz, l.yaw(), l.pitch());
    }
    private static CompoundTag tag(Object o) {
        if (o instanceof CompoundTag t) return t.copy();
        if (o instanceof String s) return AdditionalMinecraft.parseNbt(s);
        throw new SkriptException("Expected an NBT compound");
    }
    private static List<ChunkRef> chunks(Expr e, Ctx c) {
        List<ChunkRef> out = new ArrayList<>();
        for (Object o : e.all(c)) {
            if (o instanceof ChunkRef r) out.add(r);
            else { Loc l = Mc.locOf(o); if (l != null) out.add(new ChunkRef(l.level(), ((int) Math.floor(l.x())) >> 4, ((int) Math.floor(l.z())) >> 4)); }
        }
        return out;
    }
    private static boolean neg(String src) {
        String s = src.toLowerCase(Locale.ROOT);
        return s.contains("isn't") || s.contains("is not") || s.contains("aren't") || s.contains("are not") || s.contains("doesn't") || s.contains("does not") || s.contains("don't") || s.contains("do not");
    }
    private static <T> boolean all(List<T> subjects, java.util.function.Predicate<T> p) {
        if (subjects.isEmpty()) return false;
        for (T o : subjects) if (!p.test(o)) return false;
        return true;
    }

    // --- advancement progress ownership: AdvancementProgress carries no player, so find who holds the instance
    private record Owner(ServerPlayer player, AdvancementHolder holder) {}
    private static Owner ownerOf(AdvancementProgress p) {
        if (Mc.server == null) return null;
        for (ServerPlayer pl : Mc.online()) for (AdvancementHolder h : Mc.server.getAdvancements().getAllAdvancements())
            if (pl.getAdvancements().getOrStartProgress(h) == p) return new Owner(pl, h);
        return null;
    }
    private static boolean done(Object o) {
        if (o instanceof AdvancementProgress p) return p.isDone();
        if (o instanceof Number n) return n.doubleValue() >= 100.0;
        return false;
    }

    // --- tracking
    private static boolean trackedBy(Entity e, ServerPlayer p) {
        if (!(e.level() instanceof ServerLevel lv)) return false;
        boolean[] seen = {false};
        lv.getChunkSource().chunkMap.forEachEntityTrackedBy(p, x -> { if (x == e) seen[0] = true; });
        return seen[0];
    }

    // --- tab list
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void sendListed(ServerPlayer viewer, ServerPlayer target, boolean listed) {
        try {
            var entry = new ClientboundPlayerInfoUpdatePacket.Entry(target.getUUID(), target.getGameProfile(), listed, 0,
                    target.gameMode.getGameModeForPlayer(), null, true, 0, null);
            for (var ctor : ClientboundPlayerInfoUpdatePacket.class.getDeclaredConstructors()) {
                Class<?>[] pt = ctor.getParameterTypes();
                if (pt.length == 2 && pt[0] == EnumSet.class && pt[1] == List.class) {
                    ctor.setAccessible(true);
                    viewer.connection.send((ClientboundPlayerInfoUpdatePacket) ctor.newInstance(EnumSet.of(ClientboundPlayerInfoUpdatePacket.Action.UPDATE_LISTED), List.of(entry)));
                    return;
                }
            }
            throw new SkriptException("This Minecraft version has no entry-based player info packet constructor");
        } catch (ReflectiveOperationException ex) { throw new SkriptException("Could not send tab list update: " + ex); }
    }
    private static void setListed(Expr players, Expr viewers, Ctx c, boolean listed) {
        for (ServerPlayer v : Mc.players(viewers, c)) for (ServerPlayer t : Mc.players(players, c)) {
            Set<UUID> hidden = UNLISTED.computeIfAbsent(v.getUUID(), k -> new HashSet<>());
            if (listed) hidden.remove(t.getUUID()); else hidden.add(t.getUUID());
            sendListed(v, t, listed);
        }
    }
    private static boolean isListed(ServerPlayer target, ServerPlayer viewer) {
        Set<UUID> hidden = UNLISTED.get(viewer.getUUID());
        return hidden == null || !hidden.contains(target.getUUID());
    }
    public static void forget(UUID id) { UNLISTED.remove(id); }

    // --- blocks
    private static BlockEntity be(Object o) { return o instanceof Blk b ? b.level().getBlockEntity(b.pos()) : null; }

    private static void refresh(ChunkRef r, ServerPlayer p) {
        LevelChunk ch = r.load();
        p.connection.send(new ClientboundLevelChunkWithLightPacket(ch, r.level().getLightEngine(), null, null));
    }
    private static void refreshChunk(ChunkRef r) {
        int view = Mc.server == null ? 10 : Mc.server.getPlayerList().getViewDistance();
        for (ServerPlayer p : r.level().players()) {
            int dx = Math.abs(p.chunkPosition().x() - r.cx()), dz = Math.abs(p.chunkPosition().z() - r.cz());
            if (Math.max(dx, dz) <= view) refresh(r, p);
        }
    }
    private static void unloadChunk(ChunkRef r) {
        r.level().getChunkSource().updateChunkForced(new ChunkPos(r.cx(), r.cz()), false);
    }

    private static Object particleOf(Object o) {
        if (o instanceof SimpleParticleType s) return s;
        if (o instanceof String s) { var p = Mc.val(BuiltInRegistries.PARTICLE_TYPE, s.replace(' ', '_')); if (p instanceof SimpleParticleType sp) return sp; }
        return null;
    }

    public static void register() {
        // ================================================================= types / helper expressions
        Types.resolver("minecraftparticle|minecraftparticles", t -> particleOf(t));
        Types.resolver("equipmentslot|equipmentslots", t -> { try { return slot(t); } catch (SkriptException e) { return null; } });
        Types.resolver("namespacedkey|namespacedkeys", t -> Mc.id(t));
        expr("[the] chunk[s] (of|at|containing) %objects%", a -> c -> new ArrayList<Object>(chunks(a[0], c)));
        expr("[the] chunk at %number%,[ ]%number% (in|of) [world] %world%", a -> Expr.fn(c -> {
            ServerLevel lv = (ServerLevel) a[2].one(c);
            return new ChunkRef(lv, (int) Mc.num(a[0], c, 0), (int) Mc.num(a[1], c, 0));
        }));

        // ================================================================= conditions
        cond("%advancementpro% is done", (c, a) -> all(a[0].all(c), SkBeeRemainingMinecraft::done));
        for (String n : new String[]{"isn't", "is not"}) cond("%advancementpro% " + n + " done", (c, a) -> all(a[0].all(c), o -> !done(o)));

        cond("%chunks% (has|have) block[ ]data %blockdata%", (c, a) -> chunkHas(a, c, true));
        cond("%chunks% (doesn't|does not|do not|don't) have block[ ]data %blockdata%", (c, a) -> chunkHas(a, c, false));

        cond("%entities% (is|are) tracked by %players%", (c, a) -> tracked(a, c, true));
        cond("%entities% (isn't|are not|aren't) tracked by %players%", (c, a) -> tracked(a, c, false));

        for (String v : new String[]{"is", "are"}) {
            cond("%entities/blocks/locations% " + v + " owned by current region", (c, a) -> !a[0].all(c).isEmpty());
            cond("%entities/blocks/locations% " + v + "n't owned by current region", (c, a) -> a[0].all(c).isEmpty());
        }
        cond("chunk at %integer%,[ ]%integer% (in|of) %world% is owned by current region", (c, a) -> chunkInRegion(a, c, true));
        cond("chunk at %integer%,[ ]%integer% (in|of) %world% isn't owned by current region", (c, a) -> chunkInRegion(a, c, false));
        condDetailed("chunk at %integer%,[ ]%integer% (in|of) %world% is[neg:n't] owned by current region", (c, a, src) -> {
            String low = src.toLowerCase(Locale.ROOT);
            boolean neg = low.contains("isn't") || low.contains("is not") || low.contains("aren't") || low.contains("are not");
            return chunkInRegion(a, c, !neg);
        });

        cond("%players% (is|are) listed for %players%", (c, a) -> listedFor(a, c, true));
        cond("%players% (is|are)(n't| not) listed for %players%", (c, a) -> listedFor(a, c, false));

        cond("%players% (is|are) transferred", (c, a) -> all(Mc.players(a[0], c), p -> Boolean.TRUE.equals(Mc.getField(p.connection, net.minecraft.server.network.ServerCommonPacketListenerImpl.class, "transferred"))));
        cond("%players% (is|are)(n't| not) transferred", (c, a) -> all(Mc.players(a[0], c), p -> !Boolean.TRUE.equals(Mc.getField(p.connection, net.minecraft.server.network.ServerCommonPacketListenerImpl.class, "transferred"))));

        cond("%blocks% (is|are) activated", (c, a) -> all(a[0].all(c), SkBeeRemainingMinecraft::spawnerActive));
        cond("%blocks% (isn't|is not|aren't|are not) activated", (c, a) -> all(a[0].all(c), o -> !spawnerActive(o)));
        cond("%string% (is|are) intermediate", (c, a) -> all(a[0].all(c), o -> intermediate(Types.str(o))));
        cond("%string% (isn't|is not|aren't|are not) intermediate", (c, a) -> all(a[0].all(c), o -> !intermediate(Types.str(o))));
        cond("%blocks% (is|are) locked", (c, a) -> all(a[0].all(c), o -> be(o) instanceof BaseContainerBlockEntity b && b.isLocked()));
        cond("%blocks% (isn't|is not|aren't|are not) locked", (c, a) -> all(a[0].all(c), o -> !(be(o) instanceof BaseContainerBlockEntity b && b.isLocked())));

        cond("hit is [a] critical", (c, a) -> critical(c));
        cond("hit (isn't|is not) [a] critical", (c, a) -> !critical(c));

        cond("%entities% (is|are) tick frozen", (c, a) -> all(a[0].all(c), o -> o instanceof Entity e && Mc.server != null && Mc.server.tickRateManager().isEntityFrozen(e)));
        cond("%entities% (isn't|is not|aren't|are not) tick frozen", (c, a) -> all(a[0].all(c), o -> o instanceof Entity e && Mc.server != null && !Mc.server.tickRateManager().isEntityFrozen(e)));

        cond("world file %string% exists", (c, a) -> worldFile(Mc.str(a[0], c)) != null && Files.isDirectory(worldFile(Mc.str(a[0], c))));
        cond("world file %string% (does not|doesn't) exist", (c, a) -> worldFile(Mc.str(a[0], c)) == null || !Files.isDirectory(worldFile(Mc.str(a[0], c))));
        condDetailed("world file %string% (exists|1:(does not|doesn't) exist)", (c, a, src) -> {
            boolean neg = src.toLowerCase(Locale.ROOT).matches(".*(does not|doesn't|doesnt).*exist.*");
            boolean exists = worldFile(Mc.str(a[0], c)) != null && Files.isDirectory(worldFile(Mc.str(a[0], c)));
            return exists != neg;
        });

        // ================================================================= effects: advancements
        for (String verb : new String[]{"award", "revoke"}) effect(verb + " criteria %string% of %advancementpros%", (c, a) -> {
            String crit = Mc.str(a[0], c);
            for (Object o : a[1].all(c)) {
                if (!(o instanceof AdvancementProgress p)) continue;
                Owner ow = ownerOf(p);
                if (ow == null) throw new SkriptException("That advancement progress does not belong to an online player");
                if (!ow.holder().value().criteria().containsKey(crit)) throw new SkriptException("Advancement '" + ow.holder().id() + "' has no criterion '" + crit + "'");
                if (verb.equals("award")) ow.player().getAdvancements().award(ow.holder(), crit); else ow.player().getAdvancements().revoke(ow.holder(), crit);
            }
        });

        effectDetailed("(award|1:revoke) criteria %string% of %advancementpros%", (c, a, src) -> {
            String crit = Mc.str(a[0], c);
            boolean revoke = src.toLowerCase(Locale.ROOT).contains("revoke");
            for (Object o : a[1].all(c)) {
                if (!(o instanceof AdvancementProgress pr)) continue;
                Owner ow = ownerOf(pr);
                if (ow == null) throw new SkriptException("That advancement progress does not belong to an online player");
                if (!ow.holder().value().criteria().containsKey(crit)) throw new SkriptException("Advancement '" + ow.holder().id() + "' has no criterion '" + crit + "'");
                if (revoke) ow.player().getAdvancements().revoke(ow.holder(), crit); else ow.player().getAdvancements().award(ow.holder(), crit);
            }
        });

        // ================================================================= effects: nbt / spawning / blocks
        for (String kind : new String[]{"nbt[(-| )]block", "tile[(-| )]entity"}) locEffect("set " + kind + " %directions% %locations% to %itemtype/blockdata% with [nbt] %nbtcompound%", (c, b, li, src) -> {
            Loc l = at(b[li], c, src);
            Object v = b[li + 1].one(c); BlockState st = v instanceof BlockState bs ? bs : (Mc.itemOf(v) instanceof net.minecraft.world.item.BlockItem bi ? bi.getBlock().defaultBlockState() : null);
            if (st == null) throw new SkriptException("Expected a block");
            BlockPos pos = BlockPos.containing(l.x(), l.y(), l.z());
            l.level().setBlock(pos, st, 3);
            BlockEntity be = l.level().getBlockEntity(pos);
            if (be == null) throw new SkriptException("That block has no block entity to apply NBT to");
            NbtExtra.mergeBlockEntity(be, tag(b[li + 2].one(c)));
        });
        locEffect("spawn %number% of %entitytypes% [%directions% %locations%] with [nbt] %nbtcompound%", (c, b, li, src) -> spawnNbt((int) Mc.num(b[0], c, 1), b[1], at(b[li], c, src), b[li + 1], c));
        locEffect("spawn falling %blockdata% [%directions% %locations%] with [nbt] %nbtcompound%", (c, b, li, src) -> {
            Entity e = fall(at(b[li], c, src), McEffects.blockState(b[0].one(c)));
            NbtExtra.mergeEntity(e, tag(b[li + 1].one(c)));
            Mc.lastSpawned = e; c.ev.put("entity", e);
        });
        locEffect("spawn %entitytypes% [%directions% %locations%] with [nbt] %nbtcompound%", (c, b, li, src) -> spawnNbt(1, b[0], at(b[li], c, src), b[li + 1], c));
        locEffect("(skbee|le) spawn falling %blockdata% [%directions% %locations%]", (c, b, li, src) -> {
            Entity e = fall(at(b[li], c, src), McEffects.blockState(b[0].one(c)));
            Mc.lastSpawned = e; c.ev.put("entity", e);
        });

        effect("(remove|clear) lock (of|from) %blocks%", (c, a) -> { for (Object o : a[0].all(c)) setLock(o, null); });
        effect("apply lock to %blocks% using %itemstack%", (c, a) -> { ItemStack key = Mc.stackOf(a[1].one(c)); for (Object o : a[0].all(c)) setLock(o, key); });
        effect("force update %blockstates% without (neighbour|physics) updates", (c, a) -> updateBlocks(a[0], c, 2));
        effect("update %blockstates% without (neighbour|physics) updates", (c, a) -> updateBlocks(a[0], c, 2));
        effect("update server recipes", (c, a) -> Mc.runCommand(null, "reload"));
        effect("update server resources", (c, a) -> Mc.runCommand(null, "reload"));
        effect("force update %blockstates%", (c, a) -> updateBlocks(a[0], c, 3));
        effect("update %blockstates%", (c, a) -> updateBlocks(a[0], c, 3));
        effect("abort creature spawn", (c, a) -> c.cancelled = true);
        effect("unabort creature spawn", (c, a) -> c.cancelled = false);
        effectDetailed("[:un]abort creature spawn", (c, a, src) -> c.cancelled = !src.toLowerCase(Locale.ROOT).contains("unabort"));

        effect("list %players% for %players%", (c, a) -> setListed(a[0], a[1], c, true));
        effect("unlist %players% for %players%", (c, a) -> setListed(a[0], a[1], c, false));
        effectDetailed("[:un]list %players% for %players%", (c, a, src) -> setListed(a[0], a[1], c, !src.toLowerCase(Locale.ROOT).contains("unlist")));

        // ================================================================= resource packs / cookies
        effectDetailed("send [the] resource pack [from [[the] URL]] %string% with (uuid|id) %string% [with hash %-string%] [with prompt %-string%] to %players% [with force]", (c, a, src) -> {
            UUID id = UUID.fromString(Mc.str(a[1], c)); String hash = a[2] == null ? "" : Mc.str(a[2], c);
            var prompt = a[3] == null ? Optional.<net.minecraft.network.chat.Component>empty() : Optional.of(Mc.text(Mc.str(a[3], c)));
            boolean force = src.toLowerCase(Locale.ROOT).contains("with force");
            for (ServerPlayer p : Mc.players(a[4], c)) if (p.connection != null) p.connection.send(new net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket(id, Mc.str(a[0], c), hash, force, prompt));
        });
        effect("apply [resource] pack with url %string% [and] with (uuid|id) %string% [and with hash %-string%]", (c, a) -> {
            ServerPlayer p = Mc.eventPlayer(c); if (p == null) throw new SkriptException("No player to apply the resource pack to");
            if (p.connection == null) throw new SkriptException("That player is not connected");
            UUID uuid; try { uuid = UUID.fromString(Mc.str(a[1], c)); } catch (IllegalArgumentException ex) { throw new SkriptException("Invalid resource pack UUID '" + Mc.str(a[1], c) + "'"); }
            p.connection.send(new net.minecraft.network.protocol.common.ClientboundResourcePackPushPacket(uuid, Mc.str(a[0], c), a[2] == null ? "" : Mc.str(a[2], c), false, Optional.empty()));
        });
        effect("remove resource pack[s] with (uuid|id)[s] %strings% from %players%", (c, a) -> {
            for (ServerPlayer p : Mc.players(a[1], c)) for (Object o : a[0].all(c))
                if (p.connection != null) p.connection.send(new net.minecraft.network.protocol.common.ClientboundResourcePackPopPacket(Optional.of(UUID.fromString(Types.str(o)))));
        });
        effect("store cookie %string% with key %namespacedkey/string% on %players%", (c, a) -> {
            Object k = a[1].one(c); Identifier id = k instanceof Identifier i ? i : Mc.id(Types.str(k));
            if (id == null) throw new SkriptException("Invalid cookie key");
            byte[] data = Mc.str(a[0], c).getBytes(java.nio.charset.StandardCharsets.UTF_8);
            for (ServerPlayer p : Mc.players(a[2], c)) p.connection.send(new net.minecraft.network.protocol.common.ClientboundStoreCookiePacket(id, data));
        });

        // ================================================================= entity packets / visuals
        effectDetailed("make %entities% (appear|disappear) (for|to|from) %players%", (c, a, src) -> {
            boolean appear = src.toLowerCase(Locale.ROOT).contains("appear") && !src.toLowerCase(Locale.ROOT).contains("disappear");
            for (Entity e : Mc.entities(a[0], c)) for (ServerPlayer p : Mc.players(a[1], c)) {
                if (appear) {
                    p.connection.send(new ClientboundAddEntityPacket(e, 0, e.blockPosition()));
                    p.connection.send(new ClientboundSetEntityDataPacket(e.getId(), e.getEntityData().getNonDefaultValues()));
                } else p.connection.send(new ClientboundRemoveEntitiesPacket(e.getId()));
            }
        });
        effect("make %livingentity% range attack %livingentities% [with charge %-number%]", (c, a) -> {
            Object shooter = a[0].one(c);
            if (!(shooter instanceof RangedAttackMob r)) throw new SkriptException("That entity has no ranged attack");
            float charge = (float) Mc.num(a[2], c, 1.0);
            for (Object t : a[1].all(c)) if (t instanceof LivingEntity le) r.performRangedAttack(le, charge);
        });
        effectDetailed("make %players% see [front|back] sign lines (at|of) %blocks% as %textcomps% [with color %-color%] [and glowing]", (c, a, src) -> {
            boolean back = src.toLowerCase(Locale.ROOT).contains("back");
            List<Object> lines = a[2].all(c);
            for (Object o : a[1].all(c)) {
                if (!(be(o) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign)) continue;
                CompoundTag full = sign.saveWithFullMetadata(sign.getLevel().registryAccess());
                CompoundTag side = new CompoundTag();
                var msgs = new net.minecraft.nbt.ListTag();
                for (int i = 0; i < 4; i++) {
                    net.minecraft.network.chat.Component line = i < lines.size() ? (lines.get(i) instanceof net.minecraft.network.chat.Component cc ? cc : Mc.text(Types.str(lines.get(i)))) : net.minecraft.network.chat.Component.empty();
                    msgs.add(net.minecraft.network.chat.ComponentSerialization.CODEC.encodeStart(sign.getLevel().registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), line).getOrThrow());
                }
                side.put("messages", msgs);
                full.put(back ? "back_text" : "front_text", side);
                var pkt = ClientboundBlockEntityDataPacket.create(sign, (b, reg) -> full);
                for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(pkt);
            }
        });
        effect("make %players% see damage of %block% as %number% [(by|from) %-entity/number%]", (c, a) -> {
            Object b = a[1].one(c); Loc l = Mc.locOf(b); if (l == null) throw new SkriptException("Expected a block");
            int stage = (int) Math.max(-1, Math.min(9, Math.round(Mc.num(a[2], c, 0) * 9)));
            Object by = a[3] == null ? null : a[3].one(c);
            int id = by instanceof Entity e ? e.getId() : by instanceof Number n ? n.intValue() : l.pos().hashCode();
            for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(new ClientboundBlockDestructionPacket(id, l.pos(), stage));
        });
        effect("make %players% see %equipmentslots% of %livingentities% as %itemtype%", (c, a) -> {
            ItemStack stack = Mc.stackOf(a[3].one(c));
            List<com.mojang.datafixers.util.Pair<EquipmentSlot, ItemStack>> list = new ArrayList<>();
            for (Object s : a[1].all(c)) list.add(com.mojang.datafixers.util.Pair.of(slot(s), stack.copy()));
            for (LivingEntity e : Mc.of(a[2], c, LivingEntity.class)) for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(new ClientboundSetEquipmentPacket(e.getId(), list));
        });

        // ================================================================= chunks / world
        effect("refresh chunk at %number%,[ ]%number% (in|of) [world] %world%", (c, a) -> refreshChunk(new ChunkRef(McEffects.world(a[2], c), (int) Mc.num(a[0], c, 0), (int) Mc.num(a[1], c, 0))));
        effect("refresh [chunk[s]] %chunks%", (c, a) -> { for (ChunkRef r : chunks(a[0], c)) refreshChunk(r); });
        effect("unload chunk at %number%,[ ]%number% (in|of) [world] %world% [without saving]", (c, a) -> unloadChunk(new ChunkRef(McEffects.world(a[2], c), (int) Mc.num(a[0], c, 0), (int) Mc.num(a[1], c, 0))));
        effect("unload chunk at %location% [without saving]", (c, a) -> { for (ChunkRef r : chunks(a[0], c)) unloadChunk(r); });
        effect("unload chunk at %location% [nosave:without saving]", (c, a) -> { for (ChunkRef r : chunks(a[0], c)) unloadChunk(r); });
        effect("unload %chunks% [nosave:without saving]", (c, a) -> { for (ChunkRef r : chunks(a[0], c)) unloadChunk(r); });
        effect("delete world file for [world] %string%", (c, a) -> deleteWorld(Mc.str(a[0], c)));
        effect("delete world file for world with key %namespacedkey%", (c, a) -> deleteWorld(String.valueOf(a[0].one(c))));

        // ================================================================= spawners / storage / attributes
        effect("reset spawner timer [of %-blocks%]", (c, a) -> {
            List<Object> targets = a[0] == null ? (c.get("block") == null ? List.of() : List.of(c.get("block"))) : a[0].all(c);
            for (Object o : targets) if (be(o) instanceof SpawnerBlockEntity sp) {
                var s = sp.getSpawner();
                Object min = Mc.getField(s, net.minecraft.world.level.BaseSpawner.class, "minSpawnDelay"), max = Mc.getField(s, net.minecraft.world.level.BaseSpawner.class, "maxSpawnDelay");
                int lo = min instanceof Integer i ? i : 200, hi = max instanceof Integer i ? i : 800;
                Mc.setField(s, net.minecraft.world.level.BaseSpawner.class, "spawnDelay", lo + new Random().nextInt(Math.max(1, hi - lo + 1)));
                sp.setChanged();
            }
        });
        effect("add %entities% to storage of %block%", (c, a) -> {
            BlockEntity b = be(a[1].one(c)); if (b == null) throw new SkriptException("That block has no entity storage");
            for (Entity e : Mc.entities(a[0], c)) Mc.invoke(b, "addOccupant", e);
        });
        effect("release [all] entities from [storage of] %blocks% [for %-timespan%] [into %-objects%]", (c, a) -> {
            for (Object o : a[0].all(c)) { BlockEntity b = be(o); if (b == null) continue;
                Object r = Mc.tryInvoke(b, "removeOccupants"); if (r == null) Mc.tryInvoke(b, "releaseAllOccupants"); }
        });
        effect("remove [%-attributetypes%] attribute modifier with key %string/namespacedkey% from %itemtypes/entities%", (c, a) -> {
            Object k = a[1].one(c); Identifier key = k instanceof Identifier i ? i : Mc.id(Types.str(k));
            List<Holder<net.minecraft.world.entity.ai.attributes.Attribute>> only = new ArrayList<>();
            if (a[0] != null) for (Object o : a[0].all(c)) { var h = o instanceof Holder<?> hh ? (Holder<net.minecraft.world.entity.ai.attributes.Attribute>) hh : Mc.holder(BuiltInRegistries.ATTRIBUTE, Types.str(o)); if (h != null) only.add(h); }
            for (Object o : a[2].all(c)) {
                if (o instanceof LivingEntity le) {
                    var it = only.isEmpty() ? BuiltInRegistries.ATTRIBUTE.listElements().map(h -> (Holder<net.minecraft.world.entity.ai.attributes.Attribute>) h).toList() : only;
                    for (var h : it) { var inst = le.getAttribute(h); if (inst != null) inst.removeModifier(key); }
                }
            }
        });

        // ================================================================= particles (full forms of the fragmented rows)
        locEffect("(lerp|draw|make) %number% [of] %minecraftparticle% [particle] [using %-object%] %directions% %locations% [with (delta|offset) %-vector%] [with extra %-number%] [with force] [(for|to) %-players%]", (c, b, li, src) -> {
            int count = (int) Mc.num(b[0], c, 1);
            Object p = particleOf(b[1].one(c)); if (!(p instanceof SimpleParticleType pt)) throw new SkriptException("Only simple particles are supported");
            Loc l = at(b[li], c, src);
            double dx = 0, dy = 0, dz = 0;
            if (b[li + 1] != null && b[li + 1].one(c) instanceof Types.Vector v) { dx = v.x(); dy = v.y(); dz = v.z(); }
            double extra = Mc.num(b[li + 2], c, 0);
            if (b[li + 4] != null) for (ServerPlayer pl : Mc.players(b[li + 4], c)) l.level().sendParticles(pl, pt, true, true, l.x(), l.y(), l.z(), count, dx, dy, dz, extra);
            else l.level().sendParticles(pt, l.x(), l.y(), l.z(), count, dx, dy, dz, extra);
        });

        // ================================================================= tree population
        effect("populate %treetype% at %vectors%", (c, a) -> {
            ServerLevel lv = c.get("world") instanceof ServerLevel w ? w : Mc.overworld();
            String type = Types.str(a[0].one(c)).toLowerCase(Locale.ROOT).replace(' ', '_');
            var key = net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.FEATURE, Mc.id(type));
            var feature = lv.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.FEATURE).get(key);
            if (feature.isEmpty()) throw new SkriptException("Unknown tree type '" + type + "'");
            for (Object o : a[1].all(c)) if (o instanceof Types.Vector v)
                feature.get().value().place(lv, lv.getChunkSource().getGenerator(), lv.getRandom(), BlockPos.containing(v.x(), v.y(), v.z()));
        });
    }

    // ------------------------------------------------------------------ handler bodies
    private static boolean chunkHas(Expr[] a, Ctx c, boolean want) {
        List<ChunkRef> cs = chunks(a[0], c); Object bd = a[1].one(c);
        if (cs.isEmpty() || !(bd instanceof BlockState state)) return false;
        for (ChunkRef r : cs) {
            boolean found = false;
            for (LevelChunkSection s : r.load().getSections()) if (s.maybeHas(st -> st.equals(state))) { found = true; break; }
            if (found != want) return false;
        }
        return true;
    }
    private static boolean tracked(Expr[] a, Ctx c, boolean want) {
        List<Entity> es = Mc.entities(a[0], c); List<ServerPlayer> ps = Mc.players(a[1], c);
        if (es.isEmpty() || ps.isEmpty()) return false;
        for (Entity e : es) for (ServerPlayer p : ps) if (trackedBy(e, p) != want) return false;
        return true;
    }
    private static boolean listedFor(Expr[] a, Ctx c, boolean want) {
        List<ServerPlayer> ts = Mc.players(a[0], c), vs = Mc.players(a[1], c);
        if (ts.isEmpty() || vs.isEmpty()) return false;
        for (ServerPlayer t : ts) for (ServerPlayer v : vs) if (isListed(t, v) != want) return false;
        return true;
    }
    private static boolean chunkInRegion(Expr[] a, Ctx c, boolean want) {
        Object w = a[2].one(c);
        String world = w instanceof ServerLevel l ? Mc.worldName(l) : Types.str(w);
        int cx = (int) Types.toNum(a[0].one(c)), cz = (int) Types.toNum(a[1].one(c));
        boolean inside = !Regions.at(new Regions.Point(world, cx * 16 + 8, 64, cz * 16 + 8)).isEmpty();
        return inside == want;
    }
    private static boolean spawnerActive(Object o) {
        if (!(be(o) instanceof SpawnerBlockEntity sp) || !(o instanceof Blk b)) return false;
        Object r = Mc.getField(sp.getSpawner(), net.minecraft.world.level.BaseSpawner.class, "requiredPlayerRange");
        int range = r instanceof Integer i ? i : 16;
        return b.level().hasNearbyAlivePlayer(b.pos().getX() + .5, b.pos().getY() + .5, b.pos().getZ() + .5, range);
    }
    private static boolean intermediate(String state) {
        String s = state.toLowerCase(Locale.ROOT).replaceAll("[^a-z]", "");
        return s.equals("accepted") || s.equals("downloaded");
    }
    private static boolean critical(Ctx c) {
        if (c.get("critical") instanceof Boolean b) return b;
        if (c.get("attacker") instanceof ServerPlayer p)
            return p.fallDistance > 0 && !p.onGround() && !p.onClimbable() && !p.isInWater() && !p.isPassenger() && !p.isSprinting();
        return false;
    }
    private static Path worldFile(String name) {
        if (Mc.server == null || name == null || name.isBlank() || name.contains("..") || name.contains("/") || name.contains("\\")) return null;
        return Mc.server.getWorldPath(LevelResource.ROOT).resolve(name);
    }
    private static void deleteWorld(String name) {
        Path dir = worldFile(name);
        if (dir == null || !Files.isDirectory(dir)) return;
        for (ServerLevel l : Mc.server.getAllLevels()) if (name.equalsIgnoreCase(Mc.worldName(l))) throw new SkriptException("Can't delete a world file while the world is loaded");
        try (var walk = Files.walk(dir)) { for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(p); }
        catch (IOException e) { throw new SkriptException("Could not delete world file: " + e.getMessage()); }
    }
    private static Entity fall(Loc l, BlockState st) {
        if (l == null || l.level() == null) throw new SkriptException("Falling block needs a location");
        if (st == null) throw new SkriptException("Falling block needs a block type");
        var e = net.minecraft.world.entity.item.FallingBlockEntity.fall(l.level(), BlockPos.containing(l.x(), l.y(), l.z()), st);
        return e;
    }
    private static void spawnNbt(int n, Expr types, Loc l, Expr nbt, Ctx c) {
        for (int i = 0; i < n; i++) for (Object t : types.all(c)) {
            if (!(t instanceof EntityType<?> type)) continue;
            if (!Limits.allowSpawn()) throw new SkriptException("Too many entities spawned this tick (limit " + Limits.maxSpawnsPerTick + ")");
            Entity e = Mc.createEntity(type, l.level(), EntitySpawnReason.COMMAND);
            if (e == null) throw new SkriptException("Can't spawn that");
            e.setPos(l.x(), l.y(), l.z());
            NbtExtra.mergeEntity(e, tag(nbt.one(c)));
            e.setPos(l.x(), l.y(), l.z());
            l.level().addFreshEntity(e);
            Mc.lastSpawned = e; c.ev.put("entity", e);
        }
    }
    private static EquipmentSlot slot(Object o) {
        if (o instanceof EquipmentSlot s) return s;
        String n = Types.str(o).toLowerCase(Locale.ROOT).replace(' ', '_').replace("_slot", "");
        n = switch (n) { case "hand", "main_hand", "tool" -> "mainhand"; case "off_hand" -> "offhand"; case "helmet", "head" -> "head"; case "chestplate", "chest" -> "chest";
            case "leggings", "legs" -> "legs"; case "boots", "feet" -> "feet"; default -> n; };
        for (EquipmentSlot s : EquipmentSlot.values()) if (s.getName().equals(n) || s.name().equalsIgnoreCase(n)) return s;
        throw new SkriptException("Unknown equipment slot '" + n + "'");
    }
    private static void setLock(Object o, ItemStack key) {
        if (!(be(o) instanceof BaseContainerBlockEntity b)) throw new SkriptException("That block can't be locked");
        net.minecraft.world.LockCode code;
        if (key == null) code = net.minecraft.world.LockCode.NO_LOCK;
        else code = new net.minecraft.world.LockCode(net.minecraft.advancements.predicates.ItemPredicate.Builder.item().of(BuiltInRegistries.ITEM, key.getItem()).build());
        if (!Mc.setField(b, BaseContainerBlockEntity.class, "lockKey", code)) throw new SkriptException("This Minecraft version moved the container lock field");
        b.setChanged();
    }
    private static void updateBlocks(Expr e, Ctx c, int flags) {
        for (Object o : e.all(c)) {
            Blk b = o instanceof Blk bb ? bb : null; if (b == null) { Loc l = Mc.locOf(o); if (l != null) b = new Blk(l.level(), BlockPos.containing(l.x(), l.y(), l.z())); }
            if (b == null) continue;
            BlockState st = b.level().getBlockState(b.pos());
            b.level().sendBlockUpdated(b.pos(), st, st, flags);
            if (flags == 3) b.level().updateNeighborsAt(b.pos(), st.getBlock());
        }
    }
}
