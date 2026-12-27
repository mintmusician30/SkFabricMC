package dev.skfabric.engine;

import java.util.*;

/** Execution context of one trigger run: event values, local variables and control flags. */
public final class Ctx {
    public final Map<String, Object> ev = new HashMap<>();
    public final Vars.MapStore locals = new Vars.MapStore();
    public boolean cancelled, stopped, broke, cont, brk;
    public int exit;
    public final int gen = Bus.generation;
    public List<Object> ret = List.of();
    public String script = "?";

    public Ctx set(String k, Object v) { if (v != null) ev.put(k, v); return this; }
    public Object get(String k) {
        Object value = ev.get(k);
        if (value != null) return value;
        String alias = switch (k) {
            case "final-damage" -> "damage";
            case "source-block", "event-block" -> "block";
            case "target-block" -> "target";
            case "event-location" -> "location";
            case "event-initiator-inventory", "initiator-inventory" -> "inventory";
            case "consumed-item" -> "item";
            case "food-level", "hunger" -> "food";
            case "damager" -> "attacker";
            case "unleash-reason" -> "reason";
            case "whitelist" -> "white-list";
            case "portal-blocks", "moved-blocks" -> "blocks";
            case "hanging-entity" -> "entity";
            case "last-dropped-item" -> "dropped-item";
            case "last-firework" -> "firework";
            case "last-lightning" -> "lightning";
            case "last-spawned-entity" -> "entity";
            case "online-player-count" -> "online-count";
            case "server-icon" -> "icon";
            case "protocol-version" -> "protocol";
            case "break-speed" -> "break-speed";
            default -> null;
        };
        return alias == null ? null : ev.get(alias);
    }
}
