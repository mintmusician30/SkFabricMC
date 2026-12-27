package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.numbers.BlankFormat;
import net.minecraft.network.protocol.game.ClientboundResetScorePacket;
import net.minecraft.network.protocol.game.ClientboundSetDisplayObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetObjectivePacket;
import net.minecraft.network.protocol.game.ClientboundSetScorePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;
import java.util.UUID;

import static dev.skfabric.engine.Syntax.cond;
import static dev.skfabric.engine.Syntax.effect;
import static dev.skfabric.engine.Syntax.effectDetailed;
import static dev.skfabric.engine.Syntax.expr;

/**
 * Per-player sidebar boards drawn with packets only (no server scoreboard is touched, so each player can see a different board).
 * Lines 1..15 are shown top to bottom; numbers are hidden.
 */
public final class SkriptFastboardParity {
    private SkriptFastboardParity() {}

    private static final class Board {
        final Scoreboard sb = new Scoreboard(); Objective obj; Component title = Component.literal(" ");
        final TreeMap<Integer, Component> lines = new TreeMap<>(); boolean on = true, created;
        Board() { obj = sb.addObjective("skfb", ObjectiveCriteria.DUMMY, title, ObjectiveCriteria.RenderType.INTEGER, false, BlankFormat.INSTANCE); }
    }
    private static final Map<UUID, Board> BOARDS = new HashMap<>();

    private static String owner(int line) { return "\u00a7" + Integer.toHexString(line % 16) + (line >= 16 ? "\u00a7r" : "") + "\u00a7r"; }

    private static void sync(ServerPlayer p, Board b) {
        if (!b.on) { p.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, null)); return; }
        b.obj.setDisplayName(b.title);
        p.connection.send(new ClientboundSetObjectivePacket(b.obj, b.created ? ClientboundSetObjectivePacket.METHOD_CHANGE : ClientboundSetObjectivePacket.METHOD_ADD));
        b.created = true;
        p.connection.send(new ClientboundSetDisplayObjectivePacket(DisplaySlot.SIDEBAR, b.obj));
        for (int i = 1; i <= 15; i++) {
            Component line = b.lines.get(i);
            if (line == null) p.connection.send(new ClientboundResetScorePacket(owner(i), "skfb"));
            else p.connection.send(new ClientboundSetScorePacket(owner(i), "skfb", 16 - i, Optional.of(line), Optional.of(BlankFormat.INSTANCE)));
        }
    }
    private static void clear(ServerPlayer p) {
        Board b = BOARDS.remove(p.getUUID()); if (b == null) return;
        if (b.created) p.connection.send(new ClientboundSetObjectivePacket(b.obj, ClientboundSetObjectivePacket.METHOD_REMOVE));
    }
    private static Board board(ServerPlayer p) { return BOARDS.computeIfAbsent(p.getUUID(), k -> new Board()); }

    private static Expr lineExpr(Expr number, Expr players) {
        return new Expr() {
            @Override public List<Object> all(Ctx c) { List<Object> out = new ArrayList<>(); int i = (int) Types.toNum(number.one(c));
                for (ServerPlayer p : Mc.players(players, c)) { Board b = BOARDS.get(p.getUUID()); if (b != null && b.lines.get(i) != null) out.add(b.lines.get(i).getString()); } return out; }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) { int i = (int) Types.toNum(number.one(c)); if (i < 1 || i > 15) return;
                for (ServerPlayer p : Mc.players(players, c)) { Board b = board(p);
                    if (m == Mode.DELETE || v.isEmpty()) b.lines.remove(i); else b.lines.put(i, SkriptTextComponentParity.toComponent(v.get(0)));
                    sync(p, b); } }
        };
    }
    private static Expr titleExpr(Expr players) {
        return new Expr() {
            @Override public List<Object> all(Ctx c) { List<Object> out = new ArrayList<>(); for (ServerPlayer p : Mc.players(players, c)) { Board b = BOARDS.get(p.getUUID()); if (b != null) out.add(b.title.getString()); } return out; }
            @Override public boolean changeable() { return true; }
            @Override public void change(Ctx c, Mode m, List<Object> v) { for (ServerPlayer p : Mc.players(players, c)) { Board b = board(p); b.title = m == Mode.DELETE || v.isEmpty() ? Component.literal(" ") : SkriptTextComponentParity.toComponent(v.get(0)); sync(p, b); } }
        };
    }
    private static boolean allOn(Expr players, Ctx c, boolean want) {
        List<ServerPlayer> l = Mc.players(players, c); if (l.isEmpty()) return false;
        for (ServerPlayer p : l) { Board b = BOARDS.get(p.getUUID()); boolean on = b != null && b.on; if (on != want) return false; }
        return true;
    }
    private static void toggle(Expr players, Ctx c, Boolean to) {
        for (ServerPlayer p : Mc.players(players, c)) { Board b = board(p); b.on = to != null ? to : !b.on; sync(p, b); }
    }

    public static void register() {
        for (String word : new String[]{"scoreboard", "fastboard"}) {
            cond("[score|fast]board of %players% is (off|false)".replace("[score|fast]board", word), (c, a) -> allOn(a[0], c, false));
            cond("[score|fast]board of %players% is (on|true)".replace("[score|fast]board", word), (c, a) -> allOn(a[0], c, true));
            cond("[score|fast]board of %players% is(n't| not) on".replace("[score|fast]board", word), (c, a) -> allOn(a[0], c, false));
        }
        effect("clear %players%'[s] [score|fast]board[s]", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) clear(p); });
        effect("clear [score|fast]board[s] of %players%", (c, a) -> { for (ServerPlayer p : Mc.players(a[0], c)) clear(p); });
        effect("toggle %players%'[s] [score|fast]board[s]", (c, a) -> toggle(a[0], c, null));
        effect("toggle %players%'[s] [score|fast]board[s] [to ](on|true)", (c, a) -> toggle(a[0], c, true));
        effect("toggle %players%'[s] [score|fast]board[s] [to ](off|false)", (c, a) -> toggle(a[0], c, false));
        effect("toggle [score|fast]board[s] of %players%", (c, a) -> toggle(a[0], c, null));
        effect("toggle [score|fast]board[s] of %players% [to ](on|true)", (c, a) -> toggle(a[0], c, true));
        effect("toggle [score|fast]board[s] of %players% [to ](off|false)", (c, a) -> toggle(a[0], c, false));
        effectDetailed("toggle [score|:fast]board[s] of %players% [[to ](1:(on|true)|2:(off|false))]", (c, a, src) -> {
            String low = src.toLowerCase(java.util.Locale.ROOT);
            Boolean to = low.contains(" true") || low.contains(" on") || low.endsWith("on") || low.endsWith("true") ? Boolean.TRUE
                    : low.contains(" false") || low.contains(" off") || low.endsWith("off") || low.endsWith("false") ? Boolean.FALSE : null;
            toggle(a[0], c, to);
        });
        effectDetailed("toggle %players%'[s] [score|:fast]board[s] [[to ](1:(on|true)|2:(off|false))]", (c, a, src) -> {
            String low = src.toLowerCase(java.util.Locale.ROOT);
            Boolean to = low.contains(" true") || low.contains(" on") || low.endsWith("on") || low.endsWith("true") ? Boolean.TRUE
                    : low.contains(" false") || low.contains(" off") || low.endsWith("off") || low.endsWith("false") ? Boolean.FALSE : null;
            toggle(a[0], c, to);
        });
        expr("line %number% of %players%'[s] [score|fast]board[s]", a -> lineExpr(a[0], a[1]));
        expr("line %number% of [score|fast]board[s] of %players%", a -> lineExpr(a[0], a[1]));
        expr("title of %players%'[s] [score|fast]board[s]", a -> titleExpr(a[0]));
        expr("title of [score|fast]board of %players%", a -> titleExpr(a[0]));
    }

    /** Boards for players that disconnected are dropped on the next tick-less call site (cheap map, so no hook needed). */
    public static void forget(UUID id) { BOARDS.remove(id); }
}
