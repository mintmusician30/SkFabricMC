package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.entity.player.Input;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/** Input keys, book pages, items with lore/glint, sign lines of a block, and the breeding mother/father of the current event. */
public final class SkriptItemInputParity {
    private SkriptItemInputParity() {}

    private static final String[] KEYS = {"forward", "backward", "left", "right", "jump", "sneak", "sprint"};

    private static boolean pressed(Input in, String key) {
        return switch (key.toLowerCase(Locale.ROOT).replace(" key", "").trim()) {
            case "forward" -> in.forward(); case "backward" -> in.backward(); case "left" -> in.left(); case "right" -> in.right();
            case "jump" -> in.jump(); case "sneak", "shift" -> in.shift(); case "sprint" -> in.sprint(); default -> false;
        };
    }
    private static boolean allPressing(Expr players, Expr keys, Ctx c, boolean want) {
        List<ServerPlayer> ps = Mc.players(players, c); List<Object> ks = keys.all(c); if (ps.isEmpty() || ks.isEmpty()) return false;
        for (ServerPlayer p : ps) for (Object k : ks) if (pressed(p.getLastClientInput(), Types.str(k)) != want) return false;
        return true;
    }
    private static ItemStack copy(Object o) { ItemStack s = Mc.stackOf(o); return s == null ? null : s.copy(); }

    public static void register() {
        // ---- input keys: "forward key", "jump key", ... are plain values usable with the conditions
        for (String k : KEYS) expr("[the] " + k + " key", a -> Expr.fn(c -> k + " key"));
        cond("%players% (was|were|is|are) pressing %objects%", (c, a) -> allPressing(a[0], a[1], c, true));
        cond("%players% (wasn't|was not|weren't|were not|isn't|is not|aren't|are not) pressing %objects%", (c, a) -> allPressing(a[0], a[1], c, false));

        // ---- breeding (values of the current "breed" event)
        expr("[the] breeding mother", a -> Expr.fn(c -> c.get("entity")));
        expr("[the] breeding father", a -> Expr.fn(c -> c.get("partner")));

        // ---- items
        expr("%itemtype% with [a[n]|the] lore %objects%", a -> Expr.fn(c -> { ItemStack s = copy(a[0].one(c)); if (s == null) return null;
            List<Component> lines = new ArrayList<>(); for (Object o : a[1].all(c)) lines.add(SkriptTextComponentParity.toComponent(o)); s.set(DataComponents.LORE, new ItemLore(lines)); return s; }));
        expr("%itemtypes% with[:out] [enchant[ment]] glint", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { ItemStack s = copy(o); if (s != null) { s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, true); out.add(s); } } return out; });
        expr("%itemtypes% without [enchant[ment]] glint", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) { ItemStack s = copy(o); if (s != null) { s.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, false); out.add(s); } } return out; });

        add("book pages|book content|pages", o -> {
            if (!(o instanceof ItemStack s)) return null; List<Object> out = new ArrayList<>();
            WritableBookContent w = s.get(DataComponents.WRITABLE_BOOK_CONTENT); if (w != null) { w.getPages(false).forEach(out::add); return out; }
            WrittenBookContent b = s.get(DataComponents.WRITTEN_BOOK_CONTENT); if (b != null) { for (Component p : b.getPages(false)) out.add(p.getString()); return out; }
            return null; },
                (o, v) -> { if (o instanceof ItemStack s && s.get(DataComponents.WRITABLE_BOOK_CONTENT) != null) { List<Filterable<String>> pages = new ArrayList<>();
                    if (v instanceof List<?> l) for (Object x : l) pages.add(Filterable.passThrough(Types.str(x))); else if (v != null) pages.add(Filterable.passThrough(Types.str(v)));
                    s.set(DataComponents.WRITABLE_BOOK_CONTENT, new WritableBookContent(pages)); } });
        expr("[book] page %integer% of %itemtypes%", a -> c -> { List<Object> out = new ArrayList<>(); int i = (int) Types.toNum(a[0].one(c)) - 1;
            for (Object o : a[1].all(c)) { ItemStack s = Mc.stackOf(o); if (s == null) continue; List<String> pages = new ArrayList<>();
                if (s.get(DataComponents.WRITABLE_BOOK_CONTENT) != null) s.get(DataComponents.WRITABLE_BOOK_CONTENT).getPages(false).forEach(pages::add);
                else if (s.get(DataComponents.WRITTEN_BOOK_CONTENT) != null) for (Component p : s.get(DataComponents.WRITTEN_BOOK_CONTENT).getPages(false)) pages.add(p.getString());
                if (i >= 0 && i < pages.size()) out.add(pages.get(i)); } return out; });

        // ---- sign lines of a block
        expr("[all [[of] the]|the] lines [of [the] (front|back) [side]] of %blocks%", a -> c -> signLines(a[0].all(c), true));
        expr("[all [[of] the]|the] lines of [the] back [side] of %blocks%", a -> c -> signLines(a[0].all(c), false));
    }

    private static List<Object> signLines(List<Object> blocks, boolean front) {
        List<Object> out = new ArrayList<>();
        for (Object o : blocks) if (o instanceof Blk b && b.level().getBlockEntity(b.pos()) instanceof SignBlockEntity s)
            for (Component line : s.getText(front ? SignTextSlot.FRONT : SignTextSlot.BACK).getMessages(false)) out.add(line.getString());
        return out;
    }
}
