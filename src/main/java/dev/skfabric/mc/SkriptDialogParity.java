package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ClientboundClearDialogPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.dialog.ActionButton;
import net.minecraft.server.dialog.CommonButtonData;
import net.minecraft.server.dialog.CommonDialogData;
import net.minecraft.server.dialog.ConfirmationDialog;
import net.minecraft.server.dialog.Dialog;
import net.minecraft.server.dialog.DialogAction;
import net.minecraft.server.dialog.MultiActionDialog;
import net.minecraft.server.dialog.NoticeDialog;
import net.minecraft.server.dialog.action.StaticAction;
import net.minecraft.server.dialog.body.DialogBody;
import net.minecraft.server.dialog.body.ItemBody;
import net.minecraft.server.dialog.body.PlainMessage;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static dev.skfabric.engine.Syntax.effect;

/**
 * Static dialogs. Sections: "open [new] notice|confirmation|multi action dialog to &lt;players&gt;:" with entries
 * title, external title, can close with escape, pause, after action (close|none|wait for response), columns (multi action),
 * and nested sections "add text body:" (text|message, width), "add item body:" (item, description, width, height, show decorations, show tooltip),
 * "add static action button:" (label, tooltip, width, run command | suggest command | open url | copy to clipboard),
 * "add dynamic run command action button:" (command template), "add dynamic action button:" / "add [dynamic] callback action button:"
 * (custom action id handled by the `dialog click` event), "add boolean input:", "add text input:", "add number range input:",
 * "add single option input:" with nested "add options entry:" sections.
 * Notice uses the first button (default "OK"), confirmation the first two (default "Yes"/"No"), multi action all of them.
 */
public final class SkriptDialogParity {
    private SkriptDialogParity() {}

    private static Component text(Object o) { return SkriptTextComponentParity.toComponent(o); }

    private static ActionButton button(EntrySections.Entries e, Ctx c, String dfltLabel) {
        Component label = e.expr("label") == null ? Mc.text(dfltLabel) : text(e.one("label", c));
        Optional<Component> tip = e.expr("tooltip") == null ? Optional.empty() : Optional.of(text(e.one("tooltip", c)));
        int width = (int) Math.max(1, Math.min(1024, e.num("width", c, 150)));
        ClickEvent ev = null;
        try {
            if (e.expr("run command") != null) ev = new ClickEvent.RunCommand(e.str("run command", c, ""));
            else if (e.expr("suggest command") != null) ev = new ClickEvent.SuggestCommand(e.str("suggest command", c, ""));
            else if (e.expr("open url") != null) ev = new ClickEvent.OpenUrl(java.net.URI.create(e.str("open url", c, "")));
            else if (e.expr("copy to clipboard") != null) ev = new ClickEvent.CopyToClipboard(e.str("copy to clipboard", c, ""));
        } catch (IllegalArgumentException ex) { ev = null; }
        return new ActionButton(new CommonButtonData(label, tip, width), ev == null ? Optional.empty() : Optional.of(new StaticAction(ev)));
    }

    private static String key(EntrySections.Entries x, Ctx c) { String k = x.str("key", c, ""); if (k.isEmpty()) throw new SkriptException("Dialog inputs need a 'key' entry"); return k; }
    private static Component label(EntrySections.Entries x, Ctx c) { return text(x.expr("label") == null ? x.str("key", c, "") : x.one("label", c)); }
    /** Button that runs a command template; `$(key)` macros are filled from the dialog's inputs by the client. */
    private static ActionButton templateButton(EntrySections.Entries x, Ctx c) {
        var tpl = net.minecraft.server.dialog.action.ParsedTemplate.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, new com.google.gson.JsonPrimitive(x.str("command", c, "")))
                .getOrThrow(m -> new SkriptException("Bad command template: " + m));
        ActionButton b = button(x, c, "Run");
        return new ActionButton(b.button(), Optional.of(new net.minecraft.server.dialog.action.CommandTemplate(tpl)));
    }
    /** Button whose click is sent back to the server as a custom action; handle it with the `dialog click` event. */
    private static ActionButton callbackButton(EntrySections.Entries x, Ctx c) {
        String id = x.str("id", c, "skfabric:dialog_click");
        ActionButton b = button(x, c, "Button");
        return new ActionButton(b.button(), Optional.of(new net.minecraft.server.dialog.action.CustomAll(Mc.id(id), Optional.empty())));
    }

    private static Dialog build(String kind, EntrySections.Entries e, Ctx c) {
        List<DialogBody> body = new ArrayList<>(); List<ActionButton> buttons = new ArrayList<>(); List<net.minecraft.server.dialog.Input> inputs = new ArrayList<>();
        for (EntrySections.Sub s : e.subs()) {
            String h = s.head().toLowerCase(Locale.ROOT); EntrySections.Entries x = s.entries();
            if ((h.equals("add text body") || h.equals("add plain message body")) || h.equals("add plain message body") || h.equals("add plain message")) {
                Object t = x.expr("text") != null ? x.one("text", c) : x.expr("message") != null ? x.one("message", c) : x.one("content", c);
                body.add(new PlainMessage(text(t == null ? "" : t), (int) Math.max(1, Math.min(1024, x.num("width", c, 200)))));
            } else if (h.equals("add item body")) {
                ItemStack st = Mc.stackOf(x.one("item", c)); if (st == null || st.isEmpty()) continue;
                Optional<PlainMessage> desc = x.expr("description") == null ? Optional.empty() : Optional.of(new PlainMessage(text(x.one("description", c)), 200));
                body.add(new ItemBody(new ItemStackTemplate(st.getItem(), st.getComponentsPatch()), desc, x.bool("show decorations", c, true), x.bool("show tooltip", c, true),
                        (int) x.num("width", c, 16), (int) x.num("height", c, 16)));
            } else if (h.equals("add static action button")) buttons.add(button(x, c, "Button"));
            else if (h.equals("add dynamic run command action button")) buttons.add(templateButton(x, c));
            else if (h.equals("add dynamic action button") || h.equals("add dynamic callback action button") || h.equals("add callback action button")) buttons.add(callbackButton(x, c));
            else if (h.equals("add boolean input")) inputs.add(new net.minecraft.server.dialog.Input(key(x, c), new net.minecraft.server.dialog.input.BooleanInput(label(x, c), x.bool("initial", c, false), x.str("on true", c, "true"), x.str("on false", c, "false"))));
            else if (h.equals("add number range input")) {
                float start = (float) x.num("start", c, 0), end = (float) x.num("end", c, 10);
                inputs.add(new net.minecraft.server.dialog.Input(key(x, c), new net.minecraft.server.dialog.input.NumberRangeInput((int) Math.max(1, Math.min(1024, x.num("width", c, 200))), label(x, c), x.str("label format", c, "options.generic_value"),
                        new net.minecraft.server.dialog.input.NumberRangeInput.RangeInfo(start, end, x.expr("initial") == null ? Optional.empty() : Optional.of((float) x.num("initial", c, start)), x.expr("step") == null ? Optional.empty() : Optional.of((float) x.num("step", c, 1))))));
            } else if (h.equals("add text input")) {
                Optional<net.minecraft.server.dialog.input.TextInput.MultilineOptions> ml = x.expr("max lines") == null && x.expr("height") == null ? Optional.empty()
                        : Optional.of(new net.minecraft.server.dialog.input.TextInput.MultilineOptions(x.expr("max lines") == null ? Optional.empty() : Optional.of((int) x.num("max lines", c, 1)), x.expr("height") == null ? Optional.empty() : Optional.of((int) x.num("height", c, 32))));
                inputs.add(new net.minecraft.server.dialog.Input(key(x, c), new net.minecraft.server.dialog.input.TextInput((int) Math.max(1, Math.min(1024, x.num("width", c, 200))), label(x, c), x.bool("label visible", c, true), x.str("initial", c, ""), (int) Math.max(1, x.num("max length", c, 32)), ml)));
            } else if (h.equals("add single option input")) {
                List<net.minecraft.server.dialog.input.SingleOptionInput.Entry> opts = new ArrayList<>();
                for (EntrySections.Sub o : x.subs()) if (o.head().toLowerCase(Locale.ROOT).equals("add options entry")) {
                    EntrySections.Entries oe = o.entries();
                    opts.add(new net.minecraft.server.dialog.input.SingleOptionInput.Entry(oe.str("id", c, ""), oe.expr("display") == null ? Optional.empty() : Optional.of(text(oe.one("display", c))), oe.bool("initial", c, false)));
                }
                if (opts.isEmpty()) throw new SkriptException("add single option input needs at least one 'add options entry' section");
                inputs.add(new net.minecraft.server.dialog.Input(key(x, c), new net.minecraft.server.dialog.input.SingleOptionInput((int) Math.max(1, Math.min(1024, x.num("width", c, 200))), opts, label(x, c), x.bool("label visible", c, true))));
            }
        }
        Component title = text(e.expr("title") == null ? "Dialog" : e.one("title", c));
        Optional<Component> external = e.expr("external title") == null ? Optional.empty() : Optional.of(text(e.one("external title", c)));
        String after = e.str("after action", c, "close").toLowerCase(Locale.ROOT);
        DialogAction act = after.startsWith("none") ? DialogAction.NONE : after.startsWith("wait") ? DialogAction.WAIT_FOR_RESPONSE : DialogAction.CLOSE;
        CommonDialogData data = new CommonDialogData(title, external, e.bool("can close with escape", c, true), e.bool("pause", c, false), act, body, inputs);
        return switch (kind) {
            case "notice" -> new NoticeDialog(data, buttons.isEmpty() ? button(emptyEntries(), c, "OK") : buttons.get(0));
            case "confirmation" -> new ConfirmationDialog(data, buttons.size() > 0 ? buttons.get(0) : button(emptyEntries(), c, "Yes"), buttons.size() > 1 ? buttons.get(1) : button(emptyEntries(), c, "No"));
            case "list" -> {
                var reg = Mc.server == null ? null : Mc.server.registryAccess().lookupOrThrow(Registries.DIALOG);
                if (reg == null) throw new SkriptException("The server is not running; can't look up dialogs");
                List<Holder<Dialog>> hs = new ArrayList<>();
                for (Object id : e.all("dialogs", c)) { Identifier k = Mc.id(Types.str(id)); hs.add(reg.get(ResourceKey.create(Registries.DIALOG, k)).orElseThrow(() -> new SkriptException("Unknown dialog '" + Types.str(id) + "'"))); }
                yield new net.minecraft.server.dialog.DialogListDialog(data, net.minecraft.core.HolderSet.direct(hs), buttons.isEmpty() ? Optional.empty() : Optional.of(buttons.get(0)), (int) Math.max(1, e.num("columns", c, 1)), (int) Math.max(1, Math.min(1024, e.num("button width", c, 150))));
            }
            default -> new MultiActionDialog(data, buttons.isEmpty() ? List.of(button(emptyEntries(), c, "OK")) : buttons, Optional.empty(), (int) Math.max(1, e.num("columns", c, 1)));
        };
    }
    private static EntrySections.Entries emptyEntries() { return EntrySections.empty(); }

    private static void open(String kind, Expr players, EntrySections.Entries e, Ctx c) {
        Dialog d = build(kind, e, c);
        for (ServerPlayer p : Mc.players(players, c)) p.openDialog(Holder.direct(d));
    }

    public static void register() {
        EntrySections.register("open [new] notice dialog to %audiences%", (c, a, e) -> open("notice", a[0], e, c));
        EntrySections.register("open [new] dialog list dialog to %audiences%", (c, a, e) -> open("list", a[0], e, c));
        EntrySections.register("open [new] confirmation dialog to %audiences%", (c, a, e) -> open("confirmation", a[0], e, c));
        EntrySections.register("open [new] multi action dialog to %audiences%", (c, a, e) -> open("multi", a[0], e, c));
        effect("close dialog[s] of %audiences%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) p.connection.send(ClientboundClearDialogPacket.INSTANCE); });
        effect("open dialog with id %string/namespacedkey% to %audiences%", (c, a) -> {
            if (Mc.server == null) throw new SkriptException("The server is not running; can't open a dialog by id");
            String s = Types.str(a[0].one(c)).trim(); Identifier id = Identifier.tryParse(s.contains(":") ? s : "minecraft:" + s);
            if (id == null) throw new SkriptException("Invalid dialog id '" + s + "'");
            var h = Mc.server.registryAccess().lookupOrThrow(Registries.DIALOG).get(ResourceKey.create(Registries.DIALOG, id)).orElse(null);
            if (h == null) throw new SkriptException("Unknown dialog '" + s + "'");
            for (ServerPlayer p : Mc.players(a[1], c)) p.openDialog(h);
        });
        // Dialog child headers are consumed inside the dialog structures above. Keep their exact wordings in the
        // syntax catalog only, so an accidental top-level use reports an unknown section instead of silently doing nothing.
        for (String sub : List.of(
                "add [dynamic] callback action button", "add dynamic action button", "add static action button",
                "add dynamic run command action button", "add item body", "add (text|plain message) body",
                "add boolean input", "add options entry", "add text input", "add number range input",
                "add single option input"))
            Syntax.catalogOnly(sub);

    }
}
