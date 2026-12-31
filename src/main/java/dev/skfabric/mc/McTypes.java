package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.level.GameType;

import java.util.*;

public final class McTypes {
    private McTypes() {}

    /** An offline player reference, e.g. after loading a player from a persisted variable. */
    public record Off(UUID id, String name) {}

    static final Map<String, Integer> COLORS = new LinkedHashMap<>();
    static {
        COLORS.put("black", 0x000000); COLORS.put("white", 0xFFFFFF); COLORS.put("red", 0xFF0000); COLORS.put("green", 0x00AA00);
        COLORS.put("blue", 0x0000FF); COLORS.put("yellow", 0xFFFF55); COLORS.put("orange", 0xFFAA00); COLORS.put("purple", 0xAA00AA);
        COLORS.put("pink", 0xFF55FF); COLORS.put("cyan", 0x00AAAA); COLORS.put("gray", 0x555555); COLORS.put("lime", 0x55FF55);
        COLORS.put("light blue", 0x55FFFF); COLORS.put("brown", 0x8B4513); COLORS.put("magenta", 0xFF00FF);
    }

    public static Holder<Enchantment> enchantment(String name) {
        if (Mc.server == null) return null;
        var lookup = Mc.server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        for (String cand : List.of(name.toLowerCase(Locale.ROOT).trim().replace(' ', '_'))) {
            var id = Mc.id(cand);
            if (id == null) continue;
            Optional<Holder.Reference<Enchantment>> h = lookup.get(ResourceKey.create(Registries.ENCHANTMENT, id));
            if (h.isPresent()) return h.get();
        }
        return null;
    }

    public static void register() {
        SkriptChunkGen.register();
        Aliases.itemTagExpander = tag -> {
            Identifier id = Mc.id(tag); if (id == null) return List.of();
            List<String> out = new ArrayList<>();
            BuiltInRegistries.ITEM.getTagOrEmpty(net.minecraft.tags.TagKey.create(Registries.ITEM, id)).forEach(h -> out.add(BuiltInRegistries.ITEM.getKey(h.value()).toString()));
            return out;
        };
        Aliases.blockTagExpander = tag -> {
            Identifier id = Mc.id(tag); if (id == null) return List.of();
            List<String> out = new ArrayList<>();
            BuiltInRegistries.BLOCK.getTagOrEmpty(net.minecraft.tags.TagKey.create(Registries.BLOCK, id)).forEach(h -> out.add(BuiltInRegistries.BLOCK.getKey(h.value()).toString()));
            return out;
        };
        // ---------------- literal resolvers (order matters for "object" fallback: most specific first)
        Types.resolver("console", t -> t.equalsIgnoreCase("console") ? Mc.CONSOLE : null);
        Types.resolver("gamemode", t -> GameType.byName(t.toLowerCase(Locale.ROOT).replace(" mode", ""), null));
        Types.resolver("world", Mc::world);
        Types.resolver("time", t -> switch (t.toLowerCase(Locale.ROOT)) {
            case "day" -> (Object) 1000.0; case "noon" -> 6000.0; case "sunset", "dusk" -> 12000.0;
            case "night" -> 13000.0; case "midnight" -> 18000.0; case "sunrise", "dawn" -> 23000.0; default -> null; });
        Types.resolver("color|colour", t -> COLORS.get(t.toLowerCase(Locale.ROOT)));
        Types.resolver("colors|colours", t -> {
            List<Object> out = new ArrayList<>();
            for (String part : t.trim().split("\\s*,\\s*|\\s+and\\s+")) {
                if (part.isBlank()) continue;
                Object c = COLORS.get(part.trim().toLowerCase(Locale.ROOT));
                if (c == null) return null;
                out.add(c);
            }
            return out.isEmpty() ? null : (out.size() == 1 ? out.get(0) : out);
        });
        Types.resolver("fireworktype|fireworktypes", t -> {
            String v = t.toLowerCase(Locale.ROOT).replace('_', ' ').replace('-', ' ').trim();
            return switch (v) { case "ball", "small ball", "large ball", "creeper", "star", "burst" -> v; default -> null; };
        });
        Types.resolver("statuseffect|potioneffect|effect|potioneffecttype|statuseffecttype|effecttype", t -> Mc.holder(BuiltInRegistries.MOB_EFFECT, t));
        Types.resolver("enchantment", McTypes::enchantment);
        Types.resolver("particle", t -> { var p = Mc.val(BuiltInRegistries.PARTICLE_TYPE, t); return p instanceof SimpleParticleType s ? s : null; });
        Types.resolver("treetype", t -> t.toLowerCase(Locale.ROOT).replace(" tree", "").replace(' ', '_'));
        Types.resolver("bukkittreetype", t -> t.toLowerCase(Locale.ROOT).replace(" tree", "").replace(' ', '_'));
        Types.resolver("direction", t -> switch (t.toLowerCase(Locale.ROOT)) {
            case "up", "down", "north", "south", "east", "west" -> t.toLowerCase(Locale.ROOT);
            case "upward", "upwards" -> "up"; case "downward", "downwards" -> "down"; default -> null; });
        Types.resolver("itemstack|itemtype|item|inventory", Mc::parseItem);
        Types.resolver("entitytype|livingentity|entity", t -> Mc.val(BuiltInRegistries.ENTITY_TYPE, t));
        Types.resolver("player|offlineplayer|livingentity|entity", Mc::player);
        // Pumpkin catalog patterns use plural type names. Register their literal resolvers as
        // aliases as well; otherwise a typed placeholder such as %itemtypes% could parse a
        // quoted string but fail to resolve a bare Minecraft literal like "diamond sword".
        Types.resolver("players|offlineplayers|commandsenders", Mc::player);
        Types.resolver("commandsenders", t -> t.equalsIgnoreCase("console") ? Mc.CONSOLE : Mc.player(t));
        Types.resolver("worlds", Mc::world);
        Types.resolver("itemtypes|itemstacks", Mc::parseItem);
        Types.resolver("entitydata|entitytypes|entitydatas|entities|livingentities", t -> Mc.val(BuiltInRegistries.ENTITY_TYPE, t));
        Types.resolver("directions", t -> switch (t.toLowerCase(Locale.ROOT)) {
            case "up", "down", "north", "south", "east", "west" -> t.toLowerCase(Locale.ROOT); default -> null; });
        Types.resolver("blockdata|blockdatas", McTypes::parseBlockState);

        // ---------------- stringifiers / keyers
        Types.stringifier(o -> o instanceof Entity e ? Mc.name(e) : null);
        Types.stringifier(o -> o instanceof Off f ? f.name() : null);
        Types.stringifier(o -> o instanceof ItemStack s ? (s.getCount() > 1 ? s.getCount() + " " : "") + s.getHoverName().getString() : null);
        Types.stringifier(o -> o instanceof Item i ? new ItemStack(i).getHoverName().getString() : null);
        Types.stringifier(o -> o instanceof ServerLevel l ? Mc.worldName(l) : null);
        Types.stringifier(o -> o instanceof EntityType<?> t ? t.getDescription().getString() : null);
        Types.stringifier(o -> o instanceof GameType g ? g.getName() : null);
        Types.stringifier(o -> o instanceof Holder<?> h && h.value() instanceof MobEffect m ? m.getDisplayName().getString() : null);
        Types.stringifier(o -> o instanceof Component c ? c.getString() : null);
        Types.keyer(o -> o instanceof Entity e ? e.getUUID().toString() : o instanceof Off f ? f.id().toString() : null);

        Types.sizer(o -> o instanceof Container c ? c.getContainerSize() : null);

        // ---------------- persistence of players / locations inside variables
        Vars.codec(new Vars.Codec() {
            public String tag() { return "uuid"; }
            public String enc(Object o) {
                if (o instanceof ServerPlayer p) return p.getUUID() + "|" + Mc.name(p);
                if (o instanceof Off f) return f.id() + "|" + f.name();
                return null;
            }
            public Object dec(String s) { String[] a = s.split("\\|", 2); return new Off(UUID.fromString(a[0]), a.length > 1 ? a[1] : "?"); }
        });
        Vars.codec(new Vars.Codec() {
            public String tag() { return "loc"; }
            public String enc(Object o) { return o instanceof Loc l ? Mc.worldName(l.level()) + "|" + l.x() + "|" + l.y() + "|" + l.z() + "|" + l.yaw() + "|" + l.pitch() : null; }
            public Object dec(String s) {
                String[] a = s.split("\\|");
                ServerLevel w = Mc.world(a[0]);
                return w == null ? null : new Loc(w, Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]), Float.parseFloat(a[4]), Float.parseFloat(a[5]));
            }
        });

        // ---------------- properties ("X of Y" / "Y's X")
        Props.def("name", o -> o instanceof Entity e ? Mc.name(e) : o instanceof ItemStack s ? s.getHoverName().getString() : o instanceof Off f ? f.name() : o instanceof ServerLevel l ? Mc.worldName(l) : o instanceof Blk b ? b.toString() : o instanceof Container c ? McExprs.TITLES.get(c) : o instanceof AbstractContainerMenu m ? McEffects.MENU_TITLES.get(m) : null,
                (o, v) -> { if (o instanceof Entity e) e.setCustomName(v == null ? null : Mc.text(Types.str(v)));
                            else if (o instanceof ItemStack s) { if (v == null) s.remove(DataComponents.CUSTOM_NAME); else s.set(DataComponents.CUSTOM_NAME, Mc.text(Types.str(v))); } });
        Props.def("display name|displayname", o -> o instanceof ServerPlayer p ? p.getDisplayName().getString() : null,
                (o, v) -> { if (o instanceof ServerPlayer p) p.setCustomName(v == null ? null : Mc.text(Types.str(v))); });
        Props.def("tab list name|tablist name", o -> o instanceof ServerPlayer p ? (Object) TimespanBossbarBanSyntax.tabName(p).getString() : null,
                (o, v) -> { if (o instanceof ServerPlayer p) TimespanBossbarBanSyntax.setTabName(p, v == null ? null : (v instanceof Component c ? c : Mc.text(Types.str(v)))); });
        Props.def("uuid", o -> o instanceof Entity e ? e.getUUID().toString() : o instanceof Off f ? f.id().toString() : null, null);
        Props.def("ip|ip address", o -> {
            if (!(o instanceof ServerPlayer p)) return null;
            Object a = Mc.tryInvoke(p.connection, "getRemoteAddress");
            String s = String.valueOf(a); s = s.startsWith("/") ? s.substring(1) : s;
            int i = s.lastIndexOf(':'); return i > 0 ? s.substring(0, i) : s;
        }, null);
        Props.def("ping", o -> o instanceof ServerPlayer p && Mc.tryInvoke(p.connection, "latency") instanceof Integer i ? (Object) (double) i : null, null);

        Props.def("health", o -> o instanceof LivingEntity l ? (Object) (double) l.getHealth() : null,
                (o, v) -> { if (o instanceof LivingEntity l && v != null) l.setHealth((float) Math.max(0, Math.min(l.getMaxHealth(), Types.toNum(v)))); });
        Props.def("max health|maximum health", o -> o instanceof LivingEntity l ? (Object) (double) l.getMaxHealth() : null,
                (o, v) -> { if (o instanceof LivingEntity l && v != null && l.getAttribute(Attributes.MAX_HEALTH) != null) l.getAttribute(Attributes.MAX_HEALTH).setBaseValue(Types.toNum(v)); });
        Props.defPriority("food level|food|hunger", o -> o instanceof ServerPlayer p ? (Object) (double) p.getFoodData().getFoodLevel() : null,
                (o, v) -> { if (o instanceof ServerPlayer p && v != null) p.getFoodData().setFoodLevel((int) Math.max(0, Math.min(20, Types.toNum(v)))); });
        Props.defPriority("saturation", o -> o instanceof ServerPlayer p ? (Object) (double) p.getFoodData().getSaturationLevel() : null,
                (o, v) -> { if (o instanceof ServerPlayer p && v != null) p.getFoodData().setSaturation((float) Types.toNum(v)); });
        Props.def("exhaustion", o -> o instanceof ServerPlayer p && Mc.tryInvoke(p.getFoodData(), "getExhaustionLevel") instanceof Float f ? (Object) (double) f : null,
                (o, v) -> { if (o instanceof ServerPlayer p && v != null) Mc.setField(p.getFoodData(), net.minecraft.world.food.FoodData.class, "exhaustionLevel", (float) Types.toNum(v)); });
        Props.def("level", o -> o instanceof ServerPlayer p ? (Object) (double) p.experienceLevel : null,
                (o, v) -> { if (o instanceof ServerPlayer p && v != null) p.setExperienceLevels((int) Types.toNum(v)); });
        Props.def("total xp|total experience|xp|experience", o -> o instanceof ServerPlayer p ? (Object) (double) p.totalExperience : null,
                (o, v) -> { if (o instanceof ServerPlayer p && v != null) { p.setExperienceLevels(0); p.setExperiencePoints(0); p.giveExperiencePoints((int) Types.toNum(v)); } });
        Props.def("gamemode|game mode", o -> o instanceof ServerPlayer p ? p.gameMode.getGameModeForPlayer() : null,
                (o, v) -> { if (o instanceof ServerPlayer p && v instanceof GameType g) p.setGameMode(g); });
        Props.def("fly speed|flying speed", o -> o instanceof ServerPlayer p ? (Object) (double) p.getAbilities().getFlyingSpeed() : null,
                (o, v) -> { if (o instanceof ServerPlayer p && v != null) { Mc.tryInvoke(p.getAbilities(), "setFlyingSpeed", Types.toNum(v)); p.onUpdateAbilities(); } });
        Props.def("walk speed|walking speed", o -> o instanceof ServerPlayer p ? (Object) (double) p.getAbilities().getWalkingSpeed() : null,
                (o, v) -> { if (o instanceof ServerPlayer p && v != null) { Mc.tryInvoke(p.getAbilities(), "setWalkingSpeed", Types.toNum(v)); p.onUpdateAbilities(); } });

        // locations
        dev.skfabric.engine.PumpkinValueExpressions.locationConverter = o -> { Loc l = Mc.locOf(o); return l != null ? l : o; };
        Props.def("location|position", o -> o instanceof Entity e ? Mc.loc(e) : o instanceof Blk b ? Mc.locOf(b) : o instanceof Loc l ? l : null,
                (o, v) -> { if (o instanceof Entity e && Mc.locOf(v) != null) McEffects.teleport(e, Mc.locOf(v)); });
        Props.def("x|x coordinate|x position", o -> { Loc l = Mc.locOf(o); return l == null ? null : (Object) l.x(); }, null);
        Props.def("y|y coordinate|y position", o -> { Loc l = Mc.locOf(o); return l == null ? null : (Object) l.y(); }, null);
        Props.def("z|z coordinate|z position", o -> { Loc l = Mc.locOf(o); return l == null ? null : (Object) l.z(); }, null);
        Props.def("yaw", o -> { Loc l = Mc.locOf(o); return l == null ? null : (Object) (double) l.yaw(); }, null);
        Props.def("pitch", o -> { Loc l = Mc.locOf(o); return l == null ? null : (Object) (double) l.pitch(); }, null);
        Props.def("world", o -> { Loc l = Mc.locOf(o); return l == null ? null : l.level(); }, null);
        Props.def("time", o -> o instanceof ServerLevel l ? (Object) (double) (Mc.dayTime(l) % 24000L) : null,
                (o, v) -> { if (o instanceof ServerLevel l && v != null) Mc.setDayTime(l, (long) Types.toNum(v)); });

        // equipment
        // Main-hand tool: priority so a registered read-only expression never shadows the changeable property (`set tool of entity to item`).
        Props.defPriority("tool|held item|main hand item", o -> o instanceof LivingEntity l ? l.getItemBySlot(EquipmentSlot.MAINHAND) : null,
                (o, v) -> { if (o instanceof LivingEntity l) l.setItemSlot(EquipmentSlot.MAINHAND, v == null ? ItemStack.EMPTY : Mc.stackOf(v)); });
        slotProp("off hand item|offhand item|off hand tool|offhand tool", EquipmentSlot.OFFHAND);
        slotProp("helmet", EquipmentSlot.HEAD);
        slotProp("chestplate", EquipmentSlot.CHEST);
        slotProp("leggings", EquipmentSlot.LEGS);
        slotProp("boots", EquipmentSlot.FEET);

        // inventories
        Props.def("inventory", o -> {
            if (o instanceof ServerPlayer p) return p.getInventory();
            if (o instanceof net.minecraft.world.Container c) return c;
            if (o instanceof Blk b) { var be = b.level().getBlockEntity(b.pos()); return be instanceof net.minecraft.world.Container c ? c : null; }
            return null;
        }, null);
        Props.def("ender chest|enderchest", o -> o instanceof ServerPlayer p ? p.getEnderChestInventory() : null, null);
        Props.def("size", o -> o instanceof Container c ? (Object) (double) c.getContainerSize() : null, null);

        // items (data components)
        Props.def("amount|stack size", o -> o instanceof ItemStack s ? (Object) (double) s.getCount() : null,
                (o, v) -> { if (o instanceof ItemStack s && v != null) s.setCount((int) Types.toNum(v)); });
        Props.def("durability", o -> o instanceof ItemStack s && s.isDamageableItem() ? (Object) (double) (s.getMaxDamage() - s.getDamageValue()) : null,
                (o, v) -> { if (o instanceof ItemStack s && v != null) s.setDamageValue(s.getMaxDamage() - (int) Types.toNum(v)); });
        Props.def("damage value", o -> o instanceof ItemStack s ? (Object) (double) s.getDamageValue() : null,
                (o, v) -> { if (o instanceof ItemStack s && v != null) s.setDamageValue((int) Types.toNum(v)); });
        Props.def("lore", o -> {
            if (!(o instanceof ItemStack s)) return null;
            ItemLore l = s.get(DataComponents.LORE);
            if (l == null) return null;
            List<Object> out = new ArrayList<>(); for (Component c : l.lines()) out.add(c.getString()); return out;
        }, (o, v) -> { if (o instanceof ItemStack s) { if (v == null) s.remove(DataComponents.LORE); else s.set(DataComponents.LORE, new ItemLore(List.of(Mc.text(Types.str(v))))); } });
        Props.def("type|item type", o -> o instanceof ItemStack s ? s.getItem() : o instanceof Entity e ? e.getType() : o instanceof Blk b ? b.state().getBlock().asItem() : null, null);
    }

    private static void slotProp(String names, EquipmentSlot slot) {
        Props.def(names, o -> o instanceof LivingEntity l ? l.getItemBySlot(slot) : null,
                (o, v) -> { if (o instanceof LivingEntity l) l.setItemSlot(slot, v == null ? ItemStack.EMPTY : Mc.stackOf(v)); });
    }
    /** Parses a block state with optional [prop=value,...] properties, e.g. oak_stairs[facing=east,half=top]. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.world.level.block.state.BlockState parseBlockState(String raw) {
        if (raw == null) return null;
        String t = raw.trim(); if (t.isEmpty()) return null;
        String base = t, props = null;
        int br = t.indexOf('[');
        if (br >= 0 && t.endsWith("]")) { base = t.substring(0, br).trim(); props = t.substring(br + 1, t.length() - 1); }
        net.minecraft.world.level.block.state.BlockState st = null;
        List<String> aliasTargets = Aliases.resolveBlock(base);
        for (String target : aliasTargets) {
            net.minecraft.world.level.block.Block b = Mc.val(BuiltInRegistries.BLOCK, target);
            if (b != null) { st = b.defaultBlockState(); break; }
            try { Item item = Mc.itemOf(Mc.parseItem(target)); if (item instanceof net.minecraft.world.item.BlockItem bi) { st = bi.getBlock().defaultBlockState(); break; } } catch (RuntimeException ignored) { }
        }
        if (st == null) {
            net.minecraft.world.level.block.Block b = Mc.val(BuiltInRegistries.BLOCK, base);
            if (b != null) st = b.defaultBlockState();
            else try { Item item = Mc.itemOf(Mc.parseItem(base)); if (item instanceof net.minecraft.world.item.BlockItem bi) st = bi.getBlock().defaultBlockState(); } catch (RuntimeException ignored) { }
            if (st != null && !aliasTargets.isEmpty()) Mc.noteBlockAlias(st, raw);
        }
        if (st == null) return null;
        if (props != null && !props.isBlank()) {
            for (String pair : props.split(",")) {
                String[] kv = pair.split("=", 2); if (kv.length != 2) continue;
                var prop = st.getBlock().getStateDefinition().getProperty(kv[0].trim());
                if (prop == null) continue;
                Optional<?> val = prop.getValue(kv[1].trim());
                if (val.isPresent()) st = st.setValue((net.minecraft.world.level.block.state.properties.Property) prop, (Comparable) val.get());
            }
        }
        return st;
    }

    /** Coerces a script value (ParticleOptions or a particle name string) to ParticleOptions. */
    public static net.minecraft.core.particles.ParticleOptions particle(Object v) {
        if (v instanceof net.minecraft.core.particles.ParticleOptions p) return p;
        Object p = Mc.val(BuiltInRegistries.PARTICLE_TYPE, Types.str(v));
        if (p instanceof net.minecraft.core.particles.ParticleOptions po) return po;
        throw new SkriptException("Unknown particle: " + Types.str(v));
    }

}
