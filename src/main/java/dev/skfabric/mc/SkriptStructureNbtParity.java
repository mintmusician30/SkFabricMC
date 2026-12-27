package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import dev.skfabric.mc.Mc.Loc;
import static dev.skfabric.engine.Syntax.condDetailed;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Locale;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.Syntax.effectDetailed;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/** Structure templates (exists/lookup/save/delete/fill/size) and NBT compound helpers (blank, delete tags, files, type, uuid parts). */
public final class SkriptStructureNbtParity {
    private SkriptStructureNbtParity() {}

    private static final Map<StructureTemplate, Identifier> IDS = new IdentityHashMap<>();
    private static final Map<CompoundTag, Path> FILES = new IdentityHashMap<>();

    private static Identifier id(String s) { return Identifier.tryParse(s.contains(":") ? s : "minecraft:" + s); }
    private static Path nbtFile(String name) {
        Path dir = (Mc.server != null ? Mc.server.getServerDirectory() : Path.of(".")).resolve("nbt-files");
        return dir.resolve(name.endsWith(".nbt") ? name : name + ".nbt").normalize();
    }
    private static boolean insideNbtDir(Path p) { return p.startsWith(nbtFile("x").getParent()); }
    private static CompoundTag compound(Object o) { return AdditionalMinecraft.asCompound(o); }

    public static void register() {
        // ---- structure templates
        Types.resolver("structuretemplate|structuretemplates", raw -> {
            if (Mc.server == null) return null;
            Identifier i = id(Types.str(raw)); if (i == null) return null;
            StructureTemplate t = Mc.server.getStructureTemplateManager().getOrCreate(i);
            IDS.put(t, i); return t;
        });
        cond("structure template %string% exists", (c, a) -> Mc.server != null && id(Types.str(a[0].one(c))) != null && Mc.server.getStructureTemplateManager().get(id(Types.str(a[0].one(c)))).isPresent());
        cond("structure template %string% (doesn't|does not) exist", (c, a) -> Mc.server == null || id(Types.str(a[0].one(c))) == null || Mc.server.getStructureTemplateManager().get(id(Types.str(a[0].one(c)))).isEmpty());
        for (String head : new String[]{"structure template[s]", "structure[s]"}) {
            expr(head + " (named|with id[s]|with key[s]) %strings%", a -> c -> { List<Object> out = new ArrayList<>(); if (Mc.server == null) return out;
                for (Object s : a[0].all(c)) { Identifier i = id(Types.str(s)); if (i == null) continue; StructureTemplate t = Mc.server.getStructureTemplateManager().getOrCreate(i); IDS.put(t, i); out.add(t); }
                return out; });
        }
        add("structure size", o -> o instanceof StructureTemplate t ? new Types.Vector(t.getSize().getX(), t.getSize().getY(), t.getSize().getZ()) : null, null);
        for (String head : new String[]{"structure template[s]", "structure[s]"}) {
            effect("save " + head + " %structuretemplates%", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof StructureTemplate t && IDS.get(t) != null && Mc.server != null) Mc.server.getStructureTemplateManager().save(IDS.get(t)); });
            effect("delete " + head + " %structuretemplates%", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof StructureTemplate t && IDS.get(t) != null && Mc.server != null) { Mc.server.getStructureTemplateManager().remove(IDS.get(t)); IDS.remove(t); } });
        }
        for (String head : new String[]{"structure[s]", "structure template[s]"}) {
            effectDetailed("(save|1:delete) " + head + " %structuretemplates%", (c, a, src) -> {
                boolean del = src.toLowerCase(Locale.ROOT).contains("delete");
                for (Object o : a[0].all(c)) if (o instanceof StructureTemplate t && IDS.get(t) != null && Mc.server != null) {
                    if (del) { Mc.server.getStructureTemplateManager().remove(IDS.get(t)); IDS.remove(t); }
                    else Mc.server.getStructureTemplateManager().save(IDS.get(t));
                }
            });
        }
        for (String verb : new String[]{"place [structure [template]] %structuretemplate% [using palette %-number%] %directions% %locations%", "place chunk[ ]data structure %structuretemplate% at %vector%"}) {
            effect(verb, (c, a) -> {
                Object t = a[0].one(c); Expr le = a.length > 3 && a[3] != null ? a[3] : (a.length > 1 ? a[1] : null);
                Loc l = le == null ? null : Mc.locOf(le.one(c));
                if (!(t instanceof StructureTemplate st) || l == null || l.level() == null) return;
                int palette = a.length > 2 && a[2] != null ? (int) Types.toNum(a[2].one(c)) : 0;
                var settings = new net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings();
                if (palette > 0) Mc.setField(settings, net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings.class, "palette", palette);
                BlockPos pos = BlockPos.containing(l.x(), l.y(), l.z());
                st.placeInWorld(l.level(), pos, pos, settings, l.level().getRandom(), 2);
            });
        }
        effect("fill [structure [template]] %structuretemplate% (between|within) %location% and %location%", (c, a) -> {
            Object t = a[0].one(c); Loc p = Mc.locOf(a[1].one(c)), q = Mc.locOf(a[2].one(c)); if (!(t instanceof StructureTemplate st) || p == null || q == null || p.level() == null) return;
            BlockPos lo = new BlockPos((int) Math.floor(Math.min(p.x(), q.x())), (int) Math.floor(Math.min(p.y(), q.y())), (int) Math.floor(Math.min(p.z(), q.z())));
            BlockPos hi = new BlockPos((int) Math.floor(Math.max(p.x(), q.x())), (int) Math.floor(Math.max(p.y(), q.y())), (int) Math.floor(Math.max(p.z(), q.z())));
            st.fillFromWorld(p.level(), lo, hi.subtract(lo).offset(1, 1, 1), true, List.of());
        });

        // ---- NBT compounds
        expr("[a[n]] (blank|empty|new) nbt compound", a -> Expr.fn(c -> new CompoundTag()));
        effect("delete tag[s] %strings% of %nbtcompound%", (c, a) -> { CompoundTag t = compound(a[1].one(c)); for (Object k : a[0].all(c)) t.remove(Types.str(k)); });
        add("nbt tags", o -> { try { return new ArrayList<Object>(compound(o).keySet()); } catch (RuntimeException e) { return null; } }, null);
        expr("[nbt[ ]]tag[ ]type of tag %string% of %nbtcompound%", a -> Expr.fn(c -> { Tag t = compound(a[1].one(c)).get(Types.str(a[0].one(c))); return t == null ? null : t.getType().getName(); }));
        expr("pretty nbt (of|from) %nbtcompounds%[ (with|using) split %-string%]", a -> c -> { List<Object> out = new ArrayList<>();
            for (Object o : a[0].all(c)) { String s = new NbtExtra.SnbtPrinter().print(compound(o)); if (a[1] != null) s = s.replace("\n", Types.str(a[1].one(c))); out.add(s); } return out; });
        cond("%nbtcompounds% (is|are) [a[n]] (blank|empty) nbt compound", (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof CompoundTag t && t.isEmpty())) return false; return !l.isEmpty(); });
        cond("%nbtcompounds% (is|are) [nbt] tag %string%", (c, a) -> { List<Object> l = a[0].all(c); String k = Types.str(a[1].one(c)); for (Object o : l) if (!(o instanceof CompoundTag t && t.contains(k))) return false; return !l.isEmpty(); });

        // ---- NBT files (server directory / nbt-files)
        cond("nbt file %string% exists", (c, a) -> { Path p = nbtFile(Types.str(a[0].one(c))); return insideNbtDir(p) && Files.exists(p); });
        cond("nbt file %string% doesn't exist", (c, a) -> { Path p = nbtFile(Types.str(a[0].one(c))); return !insideNbtDir(p) || !Files.exists(p); });
        condDetailed("nbt file %string% (exists|1:doesn't exist)", (c, a, src) -> {
            Path p = nbtFile(Types.str(a[0].one(c)));
            boolean exists = insideNbtDir(p) && Files.exists(p);
            boolean neg = src.toLowerCase(Locale.ROOT).contains("doesn't") || src.toLowerCase(Locale.ROOT).contains("does not");
            return exists != neg;
        });
        expr("nbt [compound] [copy] (of|from) file[s] %strings%", a -> c -> { List<Object> out = new ArrayList<>();
            for (Object s : a[0].all(c)) { Path p = nbtFile(Types.str(s)); if (!insideNbtDir(p) || !Files.exists(p)) continue;
                try { CompoundTag t = NbtIo.readCompressed(p, NbtAccounter.unlimitedHeap()); FILES.put(t, p); out.add(t); } catch (IOException e) { /* unreadable file: skip */ } }
            return out; });
        effect("save nbt file[s] (from|for|of) %nbtcompounds%", (c, a) -> { for (Object o : a[0].all(c)) if (o instanceof CompoundTag t && FILES.get(t) != null) {
            try { Files.createDirectories(FILES.get(t).getParent()); NbtIo.writeCompressed(t, FILES.get(t)); } catch (IOException e) { /* ignore: file not writable */ } } });

        // ---- UUID parts
        expr("uuid int array[ as string] [(from|of) %-entity%]", a -> Expr.fn(c -> { UUID u = uuidOf(a[0], c); return u == null ? null : intArray(u); }));
        expr("uuid most[ bits] [(from|of) %-entity%]", a -> Expr.fn(c -> { UUID u = uuidOf(a[0], c); return u == null ? null : (Object) (double) u.getMostSignificantBits(); }));
        expr("uuid least[ bits] [(from|of) %-entity%]", a -> Expr.fn(c -> { UUID u = uuidOf(a[0], c); return u == null ? null : (Object) (double) u.getLeastSignificantBits(); }));
    }

    private static UUID uuidOf(Expr e, Ctx c) {
        if (e == null) return null;
        Object o = e.one(c);
        return o instanceof Entity x ? x.getUUID() : o instanceof McTypes.Off f ? f.id() : null;
    }
    private static String intArray(UUID u) {
        long m = u.getMostSignificantBits(), l = u.getLeastSignificantBits();
        return "[I;" + (int) (m >> 32) + "," + (int) m + "," + (int) (l >> 32) + "," + (int) l + "]";
    }
}
