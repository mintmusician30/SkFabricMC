package dev.skfabric.mc;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import dev.skfabric.engine.*;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.scores.PlayerTeam;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static dev.skfabric.engine.Syntax.expr;
import static dev.skfabric.engine.Syntax.exprDetailed;
import static dev.skfabric.engine.SkriptPropertyParity.add;

/** SkBee-style text components: builders, click/hover events, formatting properties and component-valued names/lore. */
public final class SkriptTextComponentParity {
    private SkriptTextComponentParity() {}

    /** A component from any value: components pass through, everything else goes through the &-code parser. */
    public static Component toComponent(Object o) { return o instanceof Component c ? c : Mc.text(Types.str(o)); }

    /** Combines send arguments; keeps real components (and their events) when any argument is one. */
    public static Component compose(List<Object> values) {
        boolean any = false;
        for (Object o : values) if (o instanceof Component) { any = true; break; }
        if (!any) return Mc.text(Types.join(values));
        if (values.size() == 1) return (Component) values.get(0);
        MutableComponent out = Component.empty();
        for (Object o : values) out.append(toComponent(o));
        return out;
    }

    /** Legacy &-coded text for a component, so it survives string-based syntax (colours and formatting are kept, events are not). */
    static String legacy(Component c) {
        StringBuilder sb = new StringBuilder();
        c.visit((style, text) -> {
            if (text.isEmpty()) return Optional.empty();
            sb.append("&r");
            TextColor col = style.getColor();
            if (col != null) for (ChatFormatting f : ChatFormatting.values()) if (f.ordinal() < 16 && TextColor.fromLegacyFormat(f) != null && TextColor.fromLegacyFormat(f).getValue() == col.getValue()) { sb.append('&').append(f.toString().charAt(1)); break; }
            if (style.isBold()) sb.append("&l");
            if (style.isItalic()) sb.append("&o");
            if (style.isUnderlined()) sb.append("&n");
            if (style.isStrikethrough()) sb.append("&m");
            if (style.isObfuscated()) sb.append("&k");
            sb.append(text);
            return Optional.empty();
        }, Style.EMPTY);
        String s = sb.toString();
        return s.startsWith("&r") ? s.substring(2) : s;
    }

    private static MutableComponent mut(Object o) { return o instanceof MutableComponent m ? m : o instanceof Component c ? c.copy() : null; }
    private static void restyle(Object o, java.util.function.UnaryOperator<Style> f) { if (o instanceof MutableComponent m) m.setStyle(f.apply(m.getStyle())); }
    private static boolean bool(Object v) { return v instanceof Boolean b ? b : "true".equalsIgnoreCase(Types.str(v)); }
    private static Object field(Object o, String n) {
        for (Class<?> k = o.getClass(); k != null; k = k.getSuperclass()) { try { var f = k.getDeclaredField(n); f.setAccessible(true); return f.get(o); } catch (ReflectiveOperationException | RuntimeException e) { /* next */ } }
        return null;
    }

    public static void register() {
        Types.stringifier(o -> o instanceof Component c ? legacy(c) : null);

        // ---- builders
        expr("[a[n]] [new] empty [text] component", a -> Expr.fn(c -> Component.empty()));
        exprDetailed("[a[n]] [new] (text|:rawtext) component[s] (from|of) %strings%", (a, src) -> {
            boolean raw = src.toLowerCase(java.util.Locale.ROOT).contains("rawtext");
            return Expr.fn(c -> {
                List<Object> out = new ArrayList<>();
                for (Object o : a[0].all(c)) { String s = Types.str(o); out.add(raw ? Component.literal(s) : Mc.text(s)); }
                return out;
            });
        });
        expr("[a[n]] [new] json component (from|of) %strings%", a -> c -> { List<Object> out = new ArrayList<>();
            for (Object s : a[0].all(c)) { JsonElement j = JsonParser.parseString(Types.str(s)); ComponentSerialization.CODEC.parse(JsonOps.INSTANCE, j).result().ifPresent(out::add); } return out; });
        expr("[a[n]] [new] key[ ]bind component[s] (from|of) %strings%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object s : a[0].all(c)) out.add(Component.keybind(Types.str(s))); return out; });
        expr("[a[n]] [new] translate component[s] (from|of) %objects%[ (with|using) arg[ument]s %-objects%]", a -> c -> { List<Object> out = new ArrayList<>();
            Object[] args = a[1] == null ? new Object[0] : a[1].all(c).stream().map(x -> x instanceof Component ? x : (Object) Types.str(x)).toArray();
            for (Object k : a[0].all(c)) out.add(Component.translatable(Types.str(k), args)); return out; });
        expr("[a[n]] [new] translate component[s] (from|of) %objects% [args:(with|using) arg[ument]s %-objects%] [fallback:with fallback %-string%]", a -> c -> { List<Object> out = new ArrayList<>();
            Object[] args = a[1] == null ? new Object[0] : a[1].all(c).stream().map(x -> x instanceof Component ? x : (Object) Types.str(x)).toArray();
            String fallback = a[2] == null ? null : Types.str(a[2].one(c));
            for (Object k : a[0].all(c)) out.add(fallback == null ? Component.translatable(Types.str(k), args) : Component.translatableWithFallback(Types.str(k), fallback, args)); return out; });
        expr("merge components %objects%[ [join[ed]] (with|using) %-object%]", a -> Expr.fn(c -> { MutableComponent out = Component.empty(); Component sep = a[1] == null ? null : toComponent(a[1].one(c)); boolean first = true;
            for (Object o : a[0].all(c)) { if (!first && sep != null) out.append(sep); out.append(toComponent(o)); first = false; } return out; }));
        expr("[text] component children of %objects%", a -> c -> { List<Object> out = new ArrayList<>(); for (Object o : a[0].all(c)) if (o instanceof Component x) out.addAll(x.getSiblings()); return out; });
        add("serialized json string|json string", o -> o instanceof Component x ? ComponentSerialization.CODEC.encodeStart(JsonOps.INSTANCE, x).result().map(JsonElement::toString).orElse(null) : null, null);

        // ---- click and hover events
        expr("[a[n]] [new] click event to open (link|url) %string%", a -> Expr.fn(c -> { try { return new ClickEvent.OpenUrl(java.net.URI.create(Types.str(a[0].one(c)))); } catch (IllegalArgumentException e) { return null; } }));
        expr("[a[n]] [new] click event to run command %string%", a -> Expr.fn(c -> new ClickEvent.RunCommand(Types.str(a[0].one(c)))));
        expr("[a[n]] [new] click event to suggest command %string%", a -> Expr.fn(c -> new ClickEvent.SuggestCommand(Types.str(a[0].one(c)))));
        expr("[a[n]] [new] click event to copy %string% to clipboard", a -> Expr.fn(c -> new ClickEvent.CopyToClipboard(Types.str(a[0].one(c)))));
        expr("[a[n]] [new] click event to change to page %number%", a -> Expr.fn(c -> new ClickEvent.ChangePage((int) Types.toNum(a[0].one(c)))));
        expr("[a[n]] [new] hover event showing %objects%", a -> Expr.fn(c -> { Object o = a[0].one(c); ItemStack s = o instanceof ItemStack i ? i : null;
            return s != null && !s.isEmpty() ? new HoverEvent.ShowItem(new net.minecraft.world.item.ItemStackTemplate(s.getItem(), s.getComponentsPatch())) : new HoverEvent.ShowText(toComponent(o)); }));
        add("click event", o -> o instanceof Component x ? x.getStyle().getClickEvent() : null, (o, v) -> restyle(o, st -> st.withClickEvent(v instanceof ClickEvent e ? e : null)));
        add("hover event", o -> o instanceof Component x ? x.getStyle().getHoverEvent() : null, (o, v) -> restyle(o, st -> st.withHoverEvent(v instanceof HoverEvent e ? e : null)));

        // ---- formatting
        add("color|colour", o -> o instanceof Component x && x.getStyle().getColor() != null ? x.getStyle().getColor().serialize() : null,
                (o, v) -> restyle(o, st -> { TextColor t = TextColor.parseColor(Types.str(v).trim().toLowerCase(java.util.Locale.ROOT).replace(' ', '_')).result().orElse(null); return t == null ? st : st.withColor(t); }));
        add("bold", o -> o instanceof Component x ? (Object) x.getStyle().isBold() : null, (o, v) -> restyle(o, st -> st.withBold(bool(v))));
        add("italic", o -> o instanceof Component x ? (Object) x.getStyle().isItalic() : null, (o, v) -> restyle(o, st -> st.withItalic(bool(v))));
        add("obfuscated|obfuscate|magic", o -> o instanceof Component x ? (Object) x.getStyle().isObfuscated() : null, (o, v) -> restyle(o, st -> st.withObfuscated(bool(v))));
        add("strikethrough", o -> o instanceof Component x ? (Object) x.getStyle().isStrikethrough() : null, (o, v) -> restyle(o, st -> st.withStrikethrough(bool(v))));
        add("underlined|underline", o -> o instanceof Component x ? (Object) x.getStyle().isUnderlined() : null, (o, v) -> restyle(o, st -> st.withUnderlined(bool(v))));
        add("insertion", o -> o instanceof Component x ? x.getStyle().getInsertion() : null, (o, v) -> restyle(o, st -> st.withInsertion(v == null ? null : Types.str(v))));

        // ---- component-valued names and lore
        add("component custom name|component display name|component name", o -> o instanceof ItemStack s ? s.get(DataComponents.CUSTOM_NAME) : o instanceof Entity e ? e.getCustomName() : null,
                (o, v) -> { if (o instanceof ItemStack s) s.set(DataComponents.CUSTOM_NAME, v == null ? null : toComponent(v)); else if (o instanceof Entity e) e.setCustomName(v == null ? null : toComponent(v)); });
        add("component item name", o -> o instanceof ItemStack s ? s.get(DataComponents.ITEM_NAME) : null, (o, v) -> { if (o instanceof ItemStack s && v != null) s.set(DataComponents.ITEM_NAME, toComponent(v)); });
        add("component effective name", o -> o instanceof ItemStack s ? s.getHoverName() : null, null);
        add("effective name|effective names", o -> o instanceof ItemStack s ? s.getHoverName() : null, null);
        add("component entity custom name|component entity display name|component entity name", o -> o instanceof Entity e ? e.getCustomName() : null, (o, v) -> { if (o instanceof Entity e) e.setCustomName(v == null ? null : toComponent(v)); });
        add("component item lore|component lore", o -> { if (!(o instanceof ItemStack s)) return null; ItemLore l = s.get(DataComponents.LORE); return l == null ? new ArrayList<Object>() : new ArrayList<Object>(l.lines()); },
                (o, v) -> { if (o instanceof ItemStack s) { List<Component> lines = new ArrayList<>(); if (v instanceof List<?> l) for (Object x : l) lines.add(toComponent(x)); else if (v != null) lines.add(toComponent(v)); s.set(DataComponents.LORE, new ItemLore(lines)); } });
        add("component team prefix", o -> o instanceof PlayerTeam t ? t.getPlayerPrefix() : null, (o, v) -> { if (o instanceof PlayerTeam t && v != null) t.setPlayerPrefix(toComponent(v)); });
        add("component team suffix", o -> o instanceof PlayerTeam t ? t.getPlayerSuffix() : null, (o, v) -> { if (o instanceof PlayerTeam t && v != null) t.setPlayerSuffix(toComponent(v)); });
        add("component player list name|component tab list name|component playerlist name|component tablist name", o -> o instanceof ServerPlayer p ? TimespanBossbarBanSyntax.tabName(p) : null,
                (o, v) -> { if (o instanceof ServerPlayer p) TimespanBossbarBanSyntax.setTabName(p, v == null ? null : toComponent(v)); });
        add("component tab list header", o -> o instanceof ServerPlayer p ? (Object) java.util.Arrays.stream(TimespanBossbarBanSyntax.TAB.getOrDefault(p.getUUID(), new Component[]{Component.empty(), Component.empty()})).findFirst().orElse(Component.empty()) : null, null);
        add("component tab list footer", o -> o instanceof ServerPlayer p ? (Object) (TimespanBossbarBanSyntax.TAB.containsKey(p.getUUID()) ? TimespanBossbarBanSyntax.TAB.get(p.getUUID())[1] : Component.empty()) : null, null);
        add("display text component|display component", o -> o instanceof net.minecraft.world.entity.Display.TextDisplay t && Mc.tryInvoke(t, "getText") instanceof Component x ? x : null, null);
    }
}
