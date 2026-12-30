package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.Blk;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/** MiniMessage-style parsing, component titles, component block names and indexed component lore. */
public final class SkriptTextExtraParity {
    private SkriptTextExtraParity() {}

    private static final Pattern TAG = Pattern.compile("<(/?)([^<>]+)>");

    /** Splits "a:'b:c':d" on colons that are outside quotes; strips the quotes. */
    static List<String> args(String s) {
        List<String> out = new ArrayList<>(); StringBuilder cur = new StringBuilder(); char q = 0;
        for (char ch : s.toCharArray()) {
            if (q != 0) { if (ch == q) q = 0; else cur.append(ch); }
            else if (ch == '\'' || ch == '"') q = ch;
            else if (ch == ':') { out.add(cur.toString()); cur.setLength(0); }
            else cur.append(ch);
        }
        out.add(cur.toString());
        return out;
    }

    private static Style apply(Style st, String name, List<String> a) {
        String lname = name.toLowerCase(Locale.ROOT);
        if (lname.equals("link")) { try { return a.size() > 1 ? st.withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create(a.get(1)))) : st; } catch (IllegalArgumentException e) { return st; } }
        if (lname.equals("cmd")) return a.size() > 1 ? st.withClickEvent(new ClickEvent.RunCommand(a.get(1))) : st;
        if (lname.equals("sgt")) return a.size() > 1 ? st.withClickEvent(new ClickEvent.SuggestCommand(a.get(1))) : st;
        if (lname.equals("tooltip")) return a.size() > 1 ? st.withHoverEvent(new HoverEvent.ShowText(parseMini(a.get(1)))) : st;
        switch (lname) {
            case "bold", "b": return st.withBold(true);
            case "italic", "i", "em": return st.withItalic(true);
            case "underlined", "u": return st.withUnderlined(true);
            case "strikethrough", "st": return st.withStrikethrough(true);
            case "obfuscated", "obf": return st.withObfuscated(true);
            case "color", "colour", "c": { TextColor t = a.size() > 1 ? colorOf(a.get(1)) : null; return t == null ? st : st.withColor(t); }
            case "click": {
                if (a.size() < 3) return st; String v = a.get(2);
                try {
                    return switch (a.get(1).toLowerCase(Locale.ROOT)) {
                        case "open_url" -> st.withClickEvent(new ClickEvent.OpenUrl(java.net.URI.create(v)));
                        case "run_command" -> st.withClickEvent(new ClickEvent.RunCommand(v));
                        case "suggest_command" -> st.withClickEvent(new ClickEvent.SuggestCommand(v));
                        case "copy_to_clipboard" -> st.withClickEvent(new ClickEvent.CopyToClipboard(v));
                        case "change_page" -> st.withClickEvent(new ClickEvent.ChangePage(Integer.parseInt(v.trim())));
                        default -> st;
                    };
                } catch (IllegalArgumentException e) { return st; }
            }
            case "hover": return a.size() >= 3 && a.get(1).equalsIgnoreCase("show_text") ? st.withHoverEvent(new HoverEvent.ShowText(parseMini(a.get(2)))) : st;
            case "insertion": return a.size() > 1 ? st.withInsertion(a.get(1)) : st;
            default: {
                TextColor t = colorOf(name);
                return t == null ? null : st.withColor(t);
            }
        }
    }

    private static TextColor colorOf(String raw) {
        String n = raw.trim().toLowerCase(Locale.ROOT);
        switch (n) {
            case "light red": case "light_red": n = "red"; break;
            case "light blue": case "light_blue": n = "aqua"; break;
            case "light green": case "light_green": n = "green"; break;
            case "grey": case "light gray": case "light_grey": case "light_gray": n = "gray"; break;
            case "dark grey": case "dark_grey": n = "dark_gray"; break;
            case "light purple": case "light_purple": n = "light_purple"; break;
            case "dark purple": case "dark_purple": n = "dark_purple"; break;
            default: n = n.replace(' ', '_');
        }
        return TextColor.parseColor(n).result().orElse(null);
    }

    /** Converts legacy & codes to MiniMessage tags so both styles work in one pass. */
    private static String legacyToTags(String s) {
        if (s.indexOf('&') < 0) return s;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            if (ch == '&' && i + 1 < s.length()) {
                char c = Character.toLowerCase(s.charAt(i + 1));
                String tag = switch (c) {
                    case '0' -> "black"; case '1' -> "dark_blue"; case '2' -> "dark_green"; case '3' -> "dark_aqua";
                    case '4' -> "dark_red"; case '5' -> "dark_purple"; case '6' -> "gold"; case '7' -> "gray";
                    case '8' -> "dark_gray"; case '9' -> "blue"; case 'a' -> "green"; case 'b' -> "aqua";
                    case 'c' -> "red"; case 'd' -> "light_purple"; case 'e' -> "yellow"; case 'f' -> "white";
                    case 'l' -> "bold"; case 'o' -> "italic"; case 'n' -> "underlined"; case 'm' -> "strikethrough";
                    case 'k' -> "obfuscated"; case 'r' -> "/reset"; default -> null;
                };
                if (tag != null) { b.append('<').append(tag).append('>'); i++; continue; }
            }
            b.append(ch);
        }
        return b.toString();
    }

    private record Seg(String text, Style style) {}

    private static int[] findMatchingClose(String s, int from, String name) {
        int depth = 0, i = from;
        while (true) {
            int[] t = nextTag(s, i); if (t == null) return null;
            String inner = s.substring(t[0] + 1, t[1] - 1); boolean close = inner.startsWith("/"); if (close) inner = inner.substring(1);
            List<String> a = args(inner); String n = a.get(0).toLowerCase(Locale.ROOT);
            if (n.equals(name)) {
                if (close) { if (depth == 0) return t; depth--; }
                else if (!inner.endsWith("/")) depth++;
            }
            i = t[1];
        }
    }

    private static int[] gradientColors(List<String> a) {
        List<Integer> cs = new ArrayList<>();
        for (int i = 1; i < a.size(); i++) {
            String raw = a.get(i).trim();
            if (i == a.size() - 1 && i > 1 && raw.matches("-?\\d+(\\.\\d+)?")) break;
            TextColor tc = colorOf(raw); if (tc == null) continue; cs.add(tc.getValue());
        }
        if (cs.size() == 1) cs.add(cs.get(0));
        int[] out = new int[cs.size()]; for (int i = 0; i < out.length; i++) out[i] = cs.get(i);
        return out.length == 0 ? null : out;
    }

    private static double gradientPhase(List<String> a) {
        if (a.size() < 2) return 0;
        String last = a.get(a.size() - 1).trim();
        if (a.size() >= 3 && last.matches("-?\\d+(\\.\\d+)?")) { try { return Double.parseDouble(last); } catch (NumberFormatException ignored) { } }
        return 0;
    }

    private static int[] rainbowColors(Object unused, List<Seg> segs) {
        return new int[]{0xFF5555, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x55FFFF, 0x5555FF, 0xFF55FF};
    }

    private static List<Seg> applyGradient(List<Seg> segs, int[] colors, double phase) {
        int total = 0; for (Seg s : segs) total += s.text().length();
        List<Seg> out = new ArrayList<>();
        int idx = 0; double ph = phase % 1.0; if (ph < 0) ph += 1.0;
        for (Seg seg : segs) {
            Style st = seg.style();
            StringBuilder run = new StringBuilder(); int runColor = -1;
            for (int k = 0; k < seg.text().length(); k++) {
                char ch = seg.text().charAt(k);
                double t = total <= 1 ? 0 : (double) idx / (total - 1);
                double u = (t + ph) % 1.0; if (u < 0) u += 1.0;
                double pos = u * (colors.length - 1);
                int i0 = (int) Math.floor(pos); if (i0 >= colors.length - 1) i0 = colors.length - 2; if (i0 < 0) i0 = 0;
                double f = pos - i0;
                int c1 = colors[i0], c2 = colors[Math.min(i0 + 1, colors.length - 1)];
                int r = (int) Math.round(((c1 >> 16) & 255) * (1 - f) + ((c2 >> 16) & 255) * f);
                int g = (int) Math.round(((c1 >> 8) & 255) * (1 - f) + ((c2 >> 8) & 255) * f);
                int b = (int) Math.round((c1 & 255) * (1 - f) + (c2 & 255) * f);
                int rgb = (r << 16) | (g << 8) | b;
                if (runColor != -1 && rgb != runColor) { out.add(new Seg(run.toString(), st.withColor(TextColor.fromRgb(runColor)))); run.setLength(0); }
                runColor = rgb; run.append(ch); idx++;
            }
            if (run.length() > 0) out.add(new Seg(run.toString(), st.withColor(TextColor.fromRgb(runColor))));
        }
        return out;
    }

    private static List<Seg> parseSegs(String in, Style base) {
        List<Seg> out = new ArrayList<>();
        List<Style> stack = new ArrayList<>(); stack.add(base);
        List<String> names = new ArrayList<>(); names.add("");
        int pos = 0, from = 0;
        while (true) {
            int[] t = nextTag(in, from); if (t == null) break;
            String raw = in.substring(t[0], t[1]); from = t[1];
            String inner = raw.substring(1, raw.length() - 1); boolean close = inner.startsWith("/"); if (close) inner = inner.substring(1);
            List<String> a = args(inner); String name = a.get(0).toLowerCase(Locale.ROOT);
            String text = in.substring(pos, t[0]);
            if (!text.isEmpty()) out.add(new Seg(text, stack.get(stack.size() - 1)));
            pos = t[1];
            if (close) { for (int i = names.size() - 1; i > 0; i--) if (names.get(i).equals(name) || (name.equals("c") && names.get(i).equals("color"))) { while (names.size() > i) { names.remove(names.size() - 1); stack.remove(stack.size() - 1); } break; } continue; }
            if (name.equals("br") || name.equals("newline")) { out.add(new Seg("\n", stack.get(stack.size() - 1))); continue; }
            if (name.equals("reset")) { stack.subList(1, stack.size()).clear(); names.subList(1, names.size()).clear(); continue; }
            if (name.equals("gradient") || name.equals("rainbow")) {
                int[] cl = findMatchingClose(in, t[1], name);
                if (cl != null) {
                    List<Seg> innerSegs = parseSegs(in.substring(t[1], cl[0]), stack.get(stack.size() - 1));
                    int[] colors = name.equals("rainbow") ? rainbowColors(null, innerSegs) : gradientColors(a);
                    if (colors != null && colors.length > 0) out.addAll(applyGradient(innerSegs, colors, gradientPhase(a)));
                    else out.addAll(innerSegs);
                    pos = cl[1]; from = pos; continue;
                }
            }
            Style b = stack.get(stack.size() - 1); Style next = apply(b, name, a);
            if (next == null) { out.add(new Seg(raw, b)); continue; }
            stack.add(next); names.add(name.startsWith("#") ? "color" : name);
        }
        if (pos < in.length()) out.add(new Seg(in.substring(pos), stack.get(stack.size() - 1)));
        return out;
    }

    /** Parses the common MiniMessage tags: colours, #hex, gradients, rainbow, decorations, reset, br, click, hover, insertion. Unknown tags stay as text. */
    public static MutableComponent parseMini(String in) {
        MutableComponent out = Component.empty();
        for (Seg seg : parseSegs(legacyToTags(in), Style.EMPTY)) out.append(Component.literal(seg.text()).withStyle(seg.style()));
        return out;
    }

    /** Finds the next "<...>" tag at or after from, treating '<' and '>' inside quotes as ordinary text. */
    private static int[] nextTag(String s, int from) {
        int i = s.indexOf('<', from);
        while (i >= 0) {
            char q = 0;
            for (int j = i + 1; j < s.length(); j++) {
                char ch = s.charAt(j);
                if (q != 0) { if (ch == q) q = 0; continue; }
                if (ch == '\'' || ch == '"') { q = ch; continue; }
                if (ch == '<') break;
                if (ch == '>') return j > i + 1 ? new int[]{i, j + 1} : null;
            }
            i = s.indexOf('<', i + 1);
        }
        return null;
    }

    private static List<ServerPlayer> targets(Expr players, Ctx c) {
        if (players != null) return Mc.players(players, c);
        Object p = c.get("player"); return p instanceof ServerPlayer sp ? List.of(sp) : List.of();
    }
    private static Object field(Object o, String n) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) { try { var f = k.getDeclaredField(n); f.setAccessible(true); return f.get(o); } catch (ReflectiveOperationException | RuntimeException e) { /* next */ } }
        return null;
    }

    public static void register() {
        expr("mini[ ]message from %strings%[ with [resolver[s]] %-objects%]", a -> c -> { List<Object> out = new ArrayList<>(); for (Object s : a[0].all(c)) out.add(parseMini(Types.str(s))); return out; });

        effect("send title %objects%[ with subtitle %-objects%][ to %-players%][ for %-timespan%][ with fadein %-timespan%][ and fadeout %-timespan%]", (c, a) -> {
            int stay = a[3] == null ? 70 : (int) Mc.ticksOf(a[3].one(c), 0), in = a[4] == null ? 10 : (int) Mc.ticksOf(a[4].one(c), 0), out = a[5] == null ? 20 : (int) Mc.ticksOf(a[5].one(c), 0);
            for (ServerPlayer p : targets(a[2], c)) {
                p.connection.send(new ClientboundSetTitlesAnimationPacket(in, stay, out));
                if (a[1] != null) p.connection.send(new ClientboundSetSubtitleTextPacket(SkriptTextComponentParity.compose(a[1].all(c))));
                p.connection.send(new ClientboundSetTitleTextPacket(SkriptTextComponentParity.compose(a[0].all(c))));
            }
        });
        effect("send subtitle %objects%[ to %-players%]", (c, a) -> { for (ServerPlayer p : targets(a[1], c)) p.connection.send(new ClientboundSetSubtitleTextPacket(SkriptTextComponentParity.compose(a[0].all(c)))); });

        add("component custom block name|component block name", o -> o instanceof Blk b && b.level().getBlockEntity(b.pos()) != null && field(b.level().getBlockEntity(b.pos()), "name") instanceof Component n ? n : null,
                (o, v) -> { if (o instanceof Blk b && b.level().getBlockEntity(b.pos()) instanceof net.minecraft.world.level.block.entity.BaseContainerBlockEntity be) {
                    try { var f = net.minecraft.world.level.block.entity.BaseContainerBlockEntity.class.getDeclaredField("name"); f.setAccessible(true); f.set(be, v == null ? null : SkriptTextComponentParity.toComponent(v)); be.setChanged(); } catch (ReflectiveOperationException e) { /* field not present */ } } });

        expr("line %integer% of [the] component [item] lore of %objects%", a -> new Expr() {
            @Override public List<Object> all(Ctx c) { List<Object> out = new ArrayList<>(); int i = (int) Types.toNum(a[0].one(c)) - 1;
                for (Object o : a[1].all(c)) { ItemStack s = Mc.stackOf(o); ItemLore l = s == null ? null : s.get(DataComponents.LORE); if (l != null && i >= 0 && i < l.lines().size()) out.add(l.lines().get(i)); } return out; }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) { int i = (int) Types.toNum(a[0].one(c)) - 1; if (i < 0) return;
                for (Object o : a[1].all(c)) { ItemStack s = Mc.stackOf(o); if (s == null) continue; ItemLore l = s.get(DataComponents.LORE); List<Component> lines = l == null ? new ArrayList<>() : new ArrayList<>(l.lines());
                    while (lines.size() <= i) lines.add(Component.empty());
                    if (m == Mode.DELETE || v.isEmpty()) lines.set(i, Component.empty()); else lines.set(i, SkriptTextComponentParity.toComponent(v.get(0)));
                    s.set(DataComponents.LORE, new ItemLore(lines)); } }
        });
    }
}
