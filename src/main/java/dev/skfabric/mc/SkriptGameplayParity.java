package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.monster.Strider;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BellBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.scores.TeamColor;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/** Boss bar, scoreboard team, sign line, breeding, text display and villager syntax. */
public final class SkriptGameplayParity {
    private SkriptGameplayParity() {}

    private static Object field(Object o, String name) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
            try { var f = k.getDeclaredField(name); f.setAccessible(true); return f.get(o); } catch (ReflectiveOperationException | RuntimeException e) { /* next */ }
        }
        return null;
    }
    private static Object call(Object o, String name, Class<?>[] types, Object... args) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) {
            try { var m = k.getDeclaredMethod(name, types); m.setAccessible(true); return m.invoke(o, args); } catch (ReflectiveOperationException | RuntimeException e) { /* next */ }
        }
        return null;
    }
    private static double num(Object v) { return Types.toNum(v); }
    private static boolean bool(Object v) { return v instanceof Boolean b ? b : "true".equalsIgnoreCase(Types.str(v)); }
    private static String enumName(Enum<?> e) { return e.name().toLowerCase(Locale.ROOT); }
    private static <E extends Enum<E>> E parseEnum(Class<E> k, Object v) {
        String s = Types.str(v).trim().toUpperCase(Locale.ROOT).replace(' ', '_');
        for (E e : k.getEnumConstants()) if (e.name().equals(s)) return e;
        return null;
    }

    private static void condBlocks(String suffix, Predicate<Blk> f) {
        cond("%blocks% (is|are) " + suffix, (c, a) -> { List<Object> l = a[0].all(c); for (Object o : l) if (!(o instanceof Blk b && f.test(b))) return false; return !l.isEmpty(); });
    }
    private static void condEntities(String suffix, Predicate<Entity> f) {
        cond("%entities% (is|are) " + suffix, (c, a) -> { List<Entity> l = Mc.entities(a[0], c); return !l.isEmpty() && l.stream().allMatch(f); });
    }

    /** Settable expression over a list of sign blocks. */
    private static Expr signLine(Expr blocks, Expr line, boolean front) {
        return new Expr() {
            @Override public List<Object> all(Ctx c) {
                List<Object> out = new ArrayList<>(); int i = (int) num(line.one(c)) - 1;
                for (Object o : blocks.all(c)) if (o instanceof Blk b && b.level().getBlockEntity(b.pos()) instanceof SignBlockEntity s && i >= 0 && i < 4) out.add(s.getText(slot(front)).getMessages(false).get(i).getString());
                return out;
            }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) {
                int i = (int) num(line.one(c)) - 1; String text = m == Mode.DELETE || v.isEmpty() ? "" : Types.str(v.get(0));
                if (i < 0 || i > 3) return;
                for (Object o : blocks.all(c)) if (o instanceof Blk b && b.level().getBlockEntity(b.pos()) instanceof SignBlockEntity s) {
                    s.setText(withLine(s.getText(slot(front)), i, Mc.text(text)), slot(front)); s.setChanged();
                    var st = b.level().getBlockState(b.pos()); b.level().sendBlockUpdated(b.pos(), st, st, 3);
                }
            }
        };
    }

    private static net.minecraft.world.level.block.entity.SignText withLine(net.minecraft.world.level.block.entity.SignText t, int i, Component line) {
        List<Component> msgs = new ArrayList<>(t.getMessages(false)); msgs.set(i, line);
        return new net.minecraft.world.level.block.entity.SignText(msgs, new ArrayList<>(msgs), t.getColor(), t.hasGlowingText());
    }
    private static SignTextSlot slot(boolean front) { return front ? SignTextSlot.FRONT : SignTextSlot.BACK; }

    private static void ageAll(Expr who, Ctx c, int age) { for (Entity e : Mc.entities(who, c)) if (e instanceof AgeableMob m) m.setAge(age); }

    public static void register() {
        // ---- boss bars
        expr("[a[n]] [new] boss[ ]bar with title %string%[ with (color|colour) %-string%][ with style %-string%][ with progress %-number%]", a -> Expr.fn(c -> {
            BossEvent.BossBarColor col = a[1] == null ? BossEvent.BossBarColor.WHITE : parseEnum(BossEvent.BossBarColor.class, a[1].one(c));
            BossEvent.BossBarOverlay st = a[2] == null ? BossEvent.BossBarOverlay.PROGRESS : parseEnum(BossEvent.BossBarOverlay.class, a[2].one(c));
            ServerBossEvent bar = new ServerBossEvent(java.util.UUID.randomUUID(), Mc.text(Types.str(a[0].one(c))), col == null ? BossEvent.BossBarColor.WHITE : col, st == null ? BossEvent.BossBarOverlay.PROGRESS : st);
            if (a[3] != null) { double p = num(a[3].one(c)); if (p > 1) p /= 100d; bar.setProgress((float) Math.max(0, Math.min(1, p))); }
            return bar; }));
        expr("all boss[ ]bars", a -> c -> SkBeeExtra.allBars());
        expr("boss[ ]bars of %players%", a -> c -> { List<Object> out = new ArrayList<>();
            for (Object o : SkBeeExtra.allBars()) if (o instanceof net.minecraft.server.level.ServerBossEvent ev) for (ServerPlayer p : Mc.players(a[0], c)) if (ev.getPlayers().contains(p) && !out.contains(ev)) out.add(ev);
            return out; });
        add("boss bar title|bossbar title|bar title", o -> o instanceof BossEvent b ? b.getName().getString() : null, (o, v) -> { if (o instanceof BossEvent b && v != null) b.setName(Mc.text(Types.str(v))); });
        add("boss bar progress|bossbar progress|bar progress", o -> o instanceof BossEvent b ? (Object) (double) (b.getProgress() * 100f) : null, (o, v) -> { if (o instanceof BossEvent b && v != null) { double p = num(v); if (p > 1) p /= 100d; b.setProgress((float) Math.max(0, Math.min(1, p))); } });
        add("boss bar color|bossbar color|bar color|boss bar colour|bossbar colour|bar colour", o -> o instanceof BossEvent b ? enumName(b.getColor()) : null,
                (o, v) -> { if (o instanceof BossEvent b) { var col = parseEnum(BossEvent.BossBarColor.class, v); if (col != null) b.setColor(col); } });
        add("boss bar style|bossbar style|bar style", o -> o instanceof BossEvent b ? enumName(b.getOverlay()) : null,
                (o, v) -> { if (o instanceof BossEvent b) { var st = parseEnum(BossEvent.BossBarOverlay.class, v); if (st != null) b.setOverlay(st); } });
        add("boss bar visibility|bossbar visibility|bar visibility", o -> o instanceof ServerBossEvent b ? (Object) b.isVisible() : null, (o, v) -> { if (o instanceof ServerBossEvent b) b.setVisible(bool(v)); });
        add("boss bar players|bossbar players|bar players", o -> o instanceof ServerBossEvent b ? new ArrayList<Object>(b.getPlayers()) : null,
                (o, v) -> { if (o instanceof ServerBossEvent b && v instanceof ServerPlayer p) b.addPlayer(p); });

        // ---- scoreboard teams
        add("scoreboard", o -> o instanceof ServerPlayer p && p.level().getServer() != null ? p.level().getServer().getScoreboard() : null, null);
        expr("create [a[n]] new team [for %-scoreboard%]", a -> Expr.fn(c -> Mc.server == null ? null : Mc.server.getScoreboard().addPlayerTeam("team_" + Long.toString(System.nanoTime(), 36))));
        expr("[a[n]] new team named %string%", a -> Expr.fn(c -> { if (Mc.server == null) return null; Scoreboard sb = Mc.server.getScoreboard(); String n = Types.str(a[0].one(c)); PlayerTeam t = sb.getPlayerTeam(n); return t != null ? t : sb.addPlayerTeam(n); }));
        add("team display name|team name", o -> o instanceof PlayerTeam t ? t.getDisplayName().getString() : null, (o, v) -> { if (o instanceof PlayerTeam t && v != null) t.setDisplayName(Mc.text(Types.str(v))); });
        add("team color|team colour", o -> o instanceof PlayerTeam t ? t.getColor().map(x -> x.name().toLowerCase(Locale.ROOT)).orElse("reset") : null, (o, v) -> { if (o instanceof PlayerTeam t) { TeamColor f = parseEnum(TeamColor.class, v); if (f != null) t.setColor(java.util.Optional.of(f)); } });
        add("team prefix", o -> o instanceof PlayerTeam t ? t.getPlayerPrefix().getString() : null, (o, v) -> { if (o instanceof PlayerTeam t && v != null) t.setPlayerPrefix(Mc.text(Types.str(v))); });
        add("team suffix", o -> o instanceof PlayerTeam t ? t.getPlayerSuffix().getString() : null, (o, v) -> { if (o instanceof PlayerTeam t && v != null) t.setPlayerSuffix(Mc.text(Types.str(v))); });
        add("allow friendly fire|friendly fire team state", o -> o instanceof PlayerTeam t ? (Object) t.isAllowFriendlyFire() : null, (o, v) -> { if (o instanceof PlayerTeam t) t.setAllowFriendlyFire(bool(v)); });
        add("can see friendly invisibles|friendly invisibles team state", o -> o instanceof PlayerTeam t ? (Object) t.canSeeFriendlyInvisibles() : null, (o, v) -> { if (o instanceof PlayerTeam t) t.setSeeFriendlyInvisibles(bool(v)); });

        // ---- sign lines
        expr("[the] sign line %number% of %blocks%", a -> signLine(a[1], a[0], true));
        expr("[the] front sign line %number% of %blocks%", a -> signLine(a[1], a[0], true));
        expr("[the] back sign line %number% of %blocks%", a -> signLine(a[1], a[0], false));
        expr("%blocks%'[s] sign line %number%", a -> signLine(a[0], a[1], true));
        expr("%blocks%'[s] front sign line %number%", a -> signLine(a[0], a[1], true));
        expr("%blocks%'[s] back sign line %number%", a -> signLine(a[0], a[1], false));

        // ---- breeding
        effect("make %livingentities% breedable", (c, a) -> ageAll(a[0], c, 0));
        effect("unsterilize %livingentities%", (c, a) -> ageAll(a[0], c, 0));
        effect("make %livingentities% (not |non(-| )|un)breedable", (c, a) -> ageAll(a[0], c, Integer.MAX_VALUE / 2));
        effect("sterilize %livingentities%", (c, a) -> ageAll(a[0], c, Integer.MAX_VALUE / 2));

        // ---- text displays (shadow / see-through are bits 1 and 2 of the style flags)
        for (String word : new String[]{"drop", "text"}) {
            effect("(apply|add) " + word + " shadow to [text of] %entities%", (c, a) -> displayFlag(a[0], c, 1, true));
            effect("(apply|add) " + word + " shadow to %entities%'[s] text", (c, a) -> displayFlag(a[0], c, 1, true));
            effect("(remove|clear) " + word + " shadow from [text of] %entities%", (c, a) -> displayFlag(a[0], c, 1, false));
            effect("(remove|clear) " + word + " shadow from %entities%'[s] text", (c, a) -> displayFlag(a[0], c, 1, false));
            cond("[text of] %entities% (has|have) [a[n]] " + word + " shadow", (c, a) -> displayHas(a[0], c, 1));
            cond("%entities%'[s] text (has|have) [a[n]] " + word + " shadow", (c, a) -> displayHas(a[0], c, 1));
        }
        effect("make %entities% visible through (blocks|walls)", (c, a) -> displayFlag(a[0], c, 2, true));
        effect("force %entities% to be visible through (blocks|walls)", (c, a) -> displayFlag(a[0], c, 2, true));
        effect("(prevent|block) %entities% from being (visible|seen) through (blocks|walls)", (c, a) -> displayFlag(a[0], c, 2, false));

        // ---- villagers
        effect("make %livingentities% shake [(his|their)] head[s]", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) if (e instanceof AbstractVillager v) v.setUnhappyCounter(40); });
        effect("wake[ ]up %livingentities%", (c, a) -> { for (Entity e : Mc.entities(a[0], c)) if (e instanceof LivingEntity l && l.isSleeping()) l.stopSleeping(); });
        effect("make %livingentities% sleep at %location%", (c, a) -> {
            Mc.Loc l = Mc.locOf(a[1].one(c)); if (l == null) return;
            for (Entity e : Mc.entities(a[0], c)) if (e instanceof LivingEntity le) le.startSleeping(net.minecraft.core.BlockPos.containing(l.x(), l.y(), l.z()));
        });

        // ---- extra conditions
        condEntities("dashing", e -> e instanceof Camel k && k.isDashing());
        condEntities("jumping", e -> e instanceof LivingEntity && Boolean.TRUE.equals(field(e, "jumping")));
        condEntities("shivering", e -> e instanceof Strider s && s.isSuffocating());
        condEntities("valid", e -> !e.isRemoved());
        condBlocks("resonating", b -> b.level().getBlockEntity(b.pos()) instanceof BellBlockEntity be && Boolean.TRUE.equals(field(be, "resonating")));
        condBlocks("ringing", b -> b.level().getBlockEntity(b.pos()) instanceof BellBlockEntity be && Boolean.TRUE.equals(field(be, "shaking")));
        cond("%itemtypes% (is|are) [the|a[n]] preferred tool[s] (for|of) %blocks%", (c, a) -> {
            List<Object> items = a[0].all(c), blocks = a[1].all(c); if (items.isEmpty() || blocks.isEmpty()) return false;
            for (Object i : items) { ItemStack s = Mc.stackOf(i); if (s == null) return false;
                for (Object b : blocks) if (!(b instanceof Blk bl && s.isCorrectToolForDrops(bl.level().getBlockState(bl.pos())))) return false; }
            return true; });
    }

    private static void displayFlag(Expr who, Ctx c, int bit, boolean on) {
        for (Entity e : Mc.entities(who, c)) {
            if (!(e instanceof net.minecraft.world.entity.Display.TextDisplay t)) continue;
            Object cur = call(t, "getFlags", new Class<?>[0]);
            int f = cur instanceof Byte b ? b : 0;
            call(t, "setFlags", new Class<?>[]{byte.class}, (byte) (on ? f | bit : f & ~bit));
        }
    }
    private static boolean displayHas(Expr who, Ctx c, int bit) {
        List<Entity> l = Mc.entities(who, c);
        return !l.isEmpty() && l.stream().allMatch(e -> e instanceof net.minecraft.world.entity.Display.TextDisplay t && call(t, "getFlags", new Class<?>[0]) instanceof Byte b && (b & bit) != 0);
    }
}
