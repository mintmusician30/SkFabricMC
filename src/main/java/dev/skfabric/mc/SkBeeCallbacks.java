package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.protocol.cookie.ClientboundCookieRequestPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedDeque;
import java.util.concurrent.atomic.AtomicLong;

/** Cookie request and component click-callback sections for SkBee-compatible scripts. */
public final class SkBeeCallbacks {
    private SkBeeCallbacks() {}

    private record CookiePending(Ctx ctx, Block body, Runnable next) {}
    private static final class ClickPending {
        final Ctx ctx; final Block body; final Runnable next; final long expiresAt; int left;
        ClickPending(Ctx ctx, Block body, Runnable next, int uses, long expiresAt) {
            this.ctx = ctx; this.body = body; this.next = next; this.left = uses; this.expiresAt = expiresAt;
        }
    }

    private static final Map<String, Deque<CookiePending>> COOKIES = new ConcurrentHashMap<>();
    private static final Map<Identifier, Deque<ClickPending>> CLICKS = new ConcurrentHashMap<>();
    private static final AtomicLong CLICK_IDS = new AtomicLong();

    private static String listenerKey(ServerCommonPacketListenerImpl listener, ServerPlayer player) {
        if (player != null) return "p:" + player.getUUID();
        return "c:" + System.identityHashCode(listener);
    }

    private static Identifier keyId(Object value) {
        if (value instanceof Identifier id) return id;
        String raw = Types.str(value).trim();
        if (raw.startsWith("#")) raw = raw.substring(1);
        return Mc.id(raw);
    }

    public static void requestCookie(ServerCommonPacketListenerImpl listener, ServerPlayer player, Object keyValue,
                                     Ctx ctx, Block body, Runnable next) {
        Identifier key = keyId(keyValue);
        if (listener == null || key == null) { next.run(); return; }
        COOKIES.computeIfAbsent(listenerKey(listener, player) + "|" + key, k -> new ConcurrentLinkedDeque<>())
                .addLast(new CookiePending(ctx, body, next));
        listener.send(new ClientboundCookieRequestPacket(key));
    }

    public static void onCookieResponse(ServerCommonPacketListenerImpl listener, Identifier key, byte[] payload) {
        if (listener == null || key == null) return;
        ServerPlayer player = listener instanceof ServerGamePacketListenerImpl g ? g.player : null;
        String k = listenerKey(listener, player) + "|" + key;
        Deque<CookiePending> q = COOKIES.get(k);
        if (q == null) return;
        CookiePending p = q.pollFirst();
        if (q.isEmpty()) COOKIES.remove(k, q);
        if (p == null) return;
        String value = payload == null ? null : new String(payload, StandardCharsets.UTF_8);
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("transfer-cookie", value);
        values.put("cookie", value);
        if (player != null) { values.put("player", player); values.put("entity", player); }
        if (ctxGeneration(p.ctx)) {
            try {
                BodySections.runWith(p.ctx, values, p.body, p.next);
            } catch (RuntimeException e) {
                Bus.error("[cookie retrieve] " + e.getMessage(), e);
                p.next.run();
            }
        } else p.next.run();
    }

    private static boolean ctxGeneration(Ctx c) { return c.gen == Bus.generation; }

    /** Creates a callback component and returns the custom click event id to map to the child body. */
    public static final long DEFAULT_CLICK_LIFETIME_MS = 12L * 60L * 60L * 1000L;

    public static Identifier registerClick(Expr component, Ctx ctx, Block body, Runnable next, int uses, long lifetimeMillis) {
        Identifier id = Identifier.fromNamespaceAndPath("skfabric", "click_callback_" + CLICK_IDS.incrementAndGet());
        // SkBee/Adventure: uses defaults to 1, -1 means unlimited.
        int count = uses < 0 ? -1 : Math.max(1, uses);
        long expire = lifetimeMillis <= 0 ? DEFAULT_CLICK_LIFETIME_MS : Math.min(lifetimeMillis, Long.MAX_VALUE / 2);
        long expires = System.currentTimeMillis() + Math.max(1L, expire);
        CLICKS.computeIfAbsent(id, k -> new ConcurrentLinkedDeque<>())
                .addLast(new ClickPending(ctx, body, next, count, expires));
        ClickEvent.Custom ev = new ClickEvent.Custom(id, Optional.empty());
        try {
            List<Object> original = new ArrayList<>(component.all(ctx));
            List<Object> updated = new ArrayList<>();
            boolean changed = false;
            boolean allMutable = !original.isEmpty();
            for (Object o : original) {
                Component comp = SkriptTextComponentParity.toComponent(o);
                if (!(comp instanceof MutableComponent)) allMutable = false;
                MutableComponent mutable = comp instanceof MutableComponent m ? m : comp.copy();
                mutable.setStyle(mutable.getStyle().withClickEvent(ev));
                updated.add(mutable);
                changed = true;
            }
            if (changed && component.changeable()) {
                try { component.change(ctx, Expr.Mode.SET, updated); } catch (RuntimeException ignored) { }
            }
        } catch (RuntimeException e) {
            Bus.error("[click callback] " + e.getMessage(), e);
        }
        return id;
    }

    public static void onCustomClick(ServerPlayer player, Identifier id) {
        if (id == null) return;
        Deque<ClickPending> q = CLICKS.get(id);
        if (q == null) return;
        long now = System.currentTimeMillis();
        ClickPending chosen = null;
        synchronized (q) {
            while (!q.isEmpty()) {
                ClickPending head = q.peekFirst();
                if (head == null) break;
                if (head.expiresAt < now) { q.pollFirst(); continue; }
                chosen = head;
                if (head.left > 0) head.left--;
                if (head.left == 0) q.pollFirst();
                break;
            }
            if (q.isEmpty()) CLICKS.remove(id, q);
        }
        if (chosen == null) return;
        Map<String, Object> values = new LinkedHashMap<>();
        if (player != null) {
            values.put("player", player);
            values.put("event-player", player);
            values.put("clicker", player);
            values.put("audience", player);
            values.put("entity", player);
        }
        values.put("click-id", id.toString());
        if (!ctxGeneration(chosen.ctx)) return;
        try {
            BodySections.runWith(chosen.ctx, values, chosen.body, chosen.next == null ? () -> {} : chosen.next);
        } catch (RuntimeException e) {
            Bus.error("[click callback] " + e.getMessage(), e);
        }
    }
}
