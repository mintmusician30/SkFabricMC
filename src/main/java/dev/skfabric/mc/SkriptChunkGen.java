package dev.skfabric.mc;

import dev.skfabric.engine.Block;
import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.Parser;
import dev.skfabric.engine.SkriptException;
import dev.skfabric.engine.Types;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerChunkEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/** Registration, compilation and runtime execution for `register chunk generator with id <id>:` structures. */
public final class SkriptChunkGen {
    private SkriptChunkGen() {}

    private static final Set<String> ENTRY_KEYS = Set.of("vanilla decor", "vanilla caves", "vanilla structures", "vanilla mobs");
    private static final List<String> SECTION_ORDER = List.of("chunk gen", "noise gen", "surface gen", "cave gen", "biome gen", "height gen", "block pop");
    private static final Set<String> SECTION_KEYS = Set.copyOf(SECTION_ORDER);

    public record Definition(String id, String script, boolean vanillaDecor, boolean vanillaCaves,
                             boolean vanillaStructures, boolean vanillaMobs, Map<String, Block> bodies) {}

    private static final Map<String, Definition> DEFS = new LinkedHashMap<>();
    /** World dimension id -> chunk generator id, set by `set chunk generator of <world creator>` / `load world`. */
    private static final Map<String, String> WORLD_GENERATORS = new ConcurrentHashMap<>();
    private static final AtomicBoolean REGISTERED = new AtomicBoolean();

    public static void register() {
        Parser.chunkGenHandler = SkriptChunkGen::handle;
        Parser.chunkGenReset = SkriptChunkGen::clear;
        if (REGISTERED.compareAndSet(false, true)) {
            ServerChunkEvents.CHUNK_GENERATE.register((world, chunk) -> {
                Definition def = definitionFor(world);
                if (def == null) return;
                try { run(def, world, chunk); }
                catch (RuntimeException e) { SkMod.LOG.error("[skfabric] chunk generator '{}' failed for chunk {},{}: {}", def.id(), chunk.getPos().x(), chunk.getPos().z(), e.toString()); }
            });
        }
    }

    private static void handle(Parser parser, String script, String id, Parser.Node n) {
        boolean decor = false, caves = false, structures = false, mobs = false;
        Map<String, Block> sections = new LinkedHashMap<>();
        for (Parser.Node k : n.kids()) {
            String t = k.text().trim();
            int colon = t.indexOf(':');
            if (t.endsWith(":") && k.kids() != null && !k.kids().isEmpty()) {
                String head = t.substring(0, t.length() - 1).trim().toLowerCase(Locale.ROOT);
                if (!SECTION_KEYS.contains(head)) throw new SkriptException("line " + k.line() + ": unknown chunk generator section '" + head + "'");
                try { sections.put(head, parser.block(k.kids())); }
                catch (SkriptException e) {
                    String m = e.getMessage();
                    throw new SkriptException(m.startsWith("line ") ? m : "line " + k.line() + ": " + m);
                }
                continue;
            }
            if (colon <= 0) throw new SkriptException("line " + k.line() + ": expected 'entry: value' or 'section:' in chunk generator");
            String key = t.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            String val = t.substring(colon + 1).trim();
            if (!ENTRY_KEYS.contains(key)) throw new SkriptException("line " + k.line() + ": unknown chunk generator entry '" + key + "'");
            boolean b = val.equalsIgnoreCase("true") || val.equalsIgnoreCase("yes") || val.equalsIgnoreCase("on");
            switch (key) {
                case "vanilla decor" -> decor = b;
                case "vanilla caves" -> caves = b;
                case "vanilla structures" -> structures = b;
                case "vanilla mobs" -> mobs = b;
            }
        }
        DEFS.put(id.toLowerCase(Locale.ROOT), new Definition(id, script, decor, caves, structures, mobs, sections));
    }

    public static boolean has(String id) { return id != null && DEFS.containsKey(id.toLowerCase(Locale.ROOT)); }
    public static Definition get(String id) { return id == null ? null : DEFS.get(id.toLowerCase(Locale.ROOT)); }
    public static Set<String> ids() { return Collections.unmodifiableSet(DEFS.keySet()); }
    public static void clear() { DEFS.clear(); WORLD_GENERATORS.clear(); }

    /** Binds a loaded world to a chunk generator id. Null/blank generator unbinds. */
    public static void bindWorld(ServerLevel level, String generatorId) {
        if (level == null) return;
        String key = level.dimension().identifier().toString();
        if (generatorId == null || generatorId.isBlank()) WORLD_GENERATORS.remove(key);
        else WORLD_GENERATORS.put(key, generatorId.toLowerCase(Locale.ROOT));
    }
    public static Definition definitionFor(ServerLevel level) {
        if (level == null) return null;
        String id = WORLD_GENERATORS.get(level.dimension().identifier().toString());
        return id == null ? null : DEFS.get(id);
    }
    public static boolean hasGenerator(ServerLevel level, java.util.function.Predicate<Definition> test) {
        Definition d = definitionFor(level);
        return d != null && test.test(d);
    }

    /** Per-chunk generation state, stored in Ctx under the special key used by chunkdata expressions. */
    public static final class Session {
        final ServerLevel level; final LevelChunk chunk;
        Session(ServerLevel level, LevelChunk chunk) { this.level = level; this.chunk = chunk; }
        int originX() { return chunk.getPos().getMinBlockX(); }
        int originZ() { return chunk.getPos().getMinBlockZ(); }
        BlockPos pos(int relX, int y, int relZ) {
            if (relX >= 0 && relX < 16 && relZ >= 0 && relZ < 16) return new BlockPos(originX() + relX, y, originZ() + relZ);
            return new BlockPos(originX() + relX, y, originZ() + relZ);
        }
        void set(int relX, int y, int relZ, BlockState state) {
            BlockPos p = pos(relX, y, relZ);
            if (relX >= 0 && relX < 16 && relZ >= 0 && relZ < 16) {
                chunk.setBlockState(p, state, 0);
            } else {
                level.setBlock(p, state, 2);
            }
        }
        void fillBiome(String raw) {
            var id = Mc.id(raw);
            if (id == null) throw new SkriptException("Unknown biome '" + raw + "'");
            var holder = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.BIOME)
                    .get(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME, id)).orElse(null);
            if (holder == null) throw new SkriptException("Unknown biome '" + raw + "'");
            chunk.fillBiomesFromNoise((qx, qy, qz) -> holder);
        }
    }
    public static Session session(Ctx c) { return c == null ? null : (c.ev.get("__chunkgen") instanceof Session s ? s : null); }

    public static BlockState stateOfValue(Object v) {
        if (v instanceof BlockState st) return st;
        if (v instanceof Mc.Blk b) return b.state();
        if (v instanceof ItemStack s) v = Mc.itemOf(s);
        if (v instanceof net.minecraft.world.item.Item it) {
            if (it instanceof BlockItem bi) return bi.getBlock().defaultBlockState();
            if (it == net.minecraft.world.item.Items.AIR) return Blocks.AIR.defaultBlockState();
            return null;
        }
        if (v == null) return null;
        try {
            Object r = Types.resolve("blockdata", Types.str(v));
            if (r instanceof BlockState st) return st;
        } catch (RuntimeException ignored) {}
        Object r = Mc.parseItem(Types.str(v));
        return r instanceof ItemStack s && Mc.itemOf(s) instanceof BlockItem bi ? bi.getBlock().defaultBlockState() : null;
    }

    private static void run(Definition def, ServerLevel world, LevelChunk chunk) {
        Session session = new Session(world, chunk);
        for (String section : SECTION_ORDER) {
            Block body = def.bodies().get(section);
            if (body == null) continue;
            Ctx c = new Ctx();
            c.script = def.script();
            c.set("world", world);
            c.set("chunk", chunk);
            c.set("chunk-x", (double) chunk.getPos().x());
            c.set("chunk-z", (double) chunk.getPos().z());
            c.set("chunk-key", (double) chunk.getPos().pack());
            c.set("location", new Mc.Loc(world, chunk.getPos().getMinBlockX(), world.getMinY(), chunk.getPos().getMinBlockZ(), 0f, 0f));
            c.ev.put("__chunkgen", session);
            try { body.run(c, () -> {}); }
            catch (SkriptException e) { SkMod.LOG.error("[skfabric] chunk generator '{}' section '{}': {}", def.id(), section, e.getMessage()); }
        }
    }
}
