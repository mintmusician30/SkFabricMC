package dev.skfabric.engine;

import java.util.Locale;
import java.util.Objects;

/**
 * Persistent, server-thread-owned player progression primitives used by gameplay syntaxes.
 * Balances are non-negative; quest rewards are granted exactly once per completion.
 * Skill progression uses a transparent quadratic curve: XP for level N is N*N*100.
 */
public final class PlayerProgression {
    private static final String ROOT = "skfabric::progression::";
    private final Vars.MapStore store;

    public PlayerProgression(Vars.MapStore store) {
        this.store = Objects.requireNonNull(store, "store");
    }

    private static String id(String value, String what) {
        if (value == null) throw new SkriptException(what + " cannot be empty");
        String s = value.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty() || s.length() > 96 || !s.matches("[a-z0-9_.-]+"))
            throw new SkriptException("Invalid " + what + ": " + value);
        return s;
    }
    private static String player(String value) { return id(value, "player id"); }
    private static String quest(String value) { return id(value, "quest id"); }
    private static String skill(String value) { return id(value, "skill id"); }
    private String key(String... parts) {
        StringBuilder b = new StringBuilder(ROOT);
        for (String part : parts) b.append(part).append("::");
        return b.toString();
    }
    private double number(Object raw) {
        if (!(raw instanceof Number n)) return 0;
        double d = n.doubleValue();
        return Double.isFinite(d) ? d : 0;
    }
    private static double amount(double value) {
        if (!Double.isFinite(value) || value < 0) throw new SkriptException("Amount must be a finite non-negative number");
        return value;
    }
    private static double addFinite(double left, double right) {
        double result = left + right;
        if (!Double.isFinite(result)) throw new SkriptException("Progression value would overflow");
        return result;
    }

    public synchronized double balance(String playerId) {
        return Math.max(0, number(store.get(key("players", player(playerId), "balance"))));
    }
    public synchronized void setBalance(String playerId, double value) {
        store.set(key("players", player(playerId), "balance"), amount(value));
    }
    public synchronized void deposit(String playerId, double value) {
        String p = player(playerId); double v = amount(value);
        store.set(key("players", p, "balance"), addFinite(balance(p), v));
    }
    public synchronized boolean withdraw(String playerId, double value) {
        String p = player(playerId); double v = amount(value), current = balance(p);
        if (current + 1.0e-9 < v) return false;
        store.set(key("players", p, "balance"), Math.max(0, current - v));
        return true;
    }

    public synchronized void registerQuest(String questId, String name, double reward) {
        String q = quest(questId);
        if (name == null || name.isBlank()) throw new SkriptException("Quest name cannot be empty");
        store.set(key("quest-definitions", q, "name"), name);
        store.set(key("quest-definitions", q, "reward"), amount(reward));
    }
    public synchronized boolean hasQuest(String questId) {
        return store.get(key("quest-definitions", quest(questId), "name")) != null;
    }
    public synchronized String questName(String questId) {
        Object v = store.get(key("quest-definitions", quest(questId), "name"));
        return v == null ? null : v.toString();
    }
    public synchronized String questStatus(String playerId, String questId) {
        Object v = store.get(key("players", player(playerId), "quests", quest(questId)));
        return v == null ? "not_started" : v.toString();
    }
    public synchronized boolean startQuest(String playerId, String questId) {
        String p = player(playerId), q = quest(questId);
        if (!hasQuest(q)) throw new SkriptException("Unknown quest: " + q);
        if ("completed".equals(questStatus(p, q))) return false;
        store.set(key("players", p, "quests", q), "active");
        return true;
    }
    /** Completes an active quest and grants its configured reward exactly once. */
    public synchronized double completeQuest(String playerId, String questId) {
        String p = player(playerId), q = quest(questId);
        if (!hasQuest(q)) throw new SkriptException("Unknown quest: " + q);
        if (!"active".equals(questStatus(p, q))) return 0;
        double reward = amount(number(store.get(key("quest-definitions", q, "reward"))));
        double newBalance = addFinite(balance(p), reward);
        store.set(key("players", p, "balance"), newBalance);
        store.set(key("players", p, "quests", q), "completed");
        return reward;
    }
    public synchronized void resetQuest(String playerId, String questId) {
        String p = player(playerId), q = quest(questId);
        store.set(key("players", p, "quests", q), null);
        store.clear(key("players", p, "quest-progress", q));
    }

    /** Register or replace a named, measurable objective for a quest. */
    public synchronized void registerQuestObjective(String questId, String objectiveId, double goal) {
        String q = quest(questId), o = skill(objectiveId);
        if (!hasQuest(q)) throw new SkriptException("Unknown quest: " + q);
        double target = amount(goal);
        if (target <= 0) throw new SkriptException("Quest objective goal must be greater than zero");
        store.set(key("quest-definitions", q, "objectives", o, "goal"), target);
    }

    public synchronized boolean hasQuestObjective(String questId, String objectiveId) {
        return store.get(key("quest-definitions", quest(questId), "objectives", skill(objectiveId), "goal")) != null;
    }

    public synchronized double questObjectiveGoal(String questId, String objectiveId) {
        return number(store.get(key("quest-definitions", quest(questId), "objectives", skill(objectiveId), "goal")));
    }

    public synchronized double questObjectiveProgress(String playerId, String questId, String objectiveId) {
        return Math.max(0, number(store.get(key("players", player(playerId), "quest-progress", quest(questId), skill(objectiveId)))));
    }

    /** Adds bounded progress and reports whether the objective has reached its goal. */
    public synchronized boolean addQuestObjectiveProgress(String playerId, String questId, String objectiveId, double amount) {
        String p = player(playerId), q = quest(questId), o = skill(objectiveId);
        if (!hasQuest(q)) throw new SkriptException("Unknown quest: " + q);
        if (!hasQuestObjective(q, o)) throw new SkriptException("Unknown objective " + o + " in quest " + q);
        if (!"active".equals(questStatus(p, q))) return false;
        double add = amount(amount);
        double goal = questObjectiveGoal(q, o);
        double next = Math.min(goal, addFinite(questObjectiveProgress(p, q, o), add));
        store.set(key("players", p, "quest-progress", q, o), next);
        return next >= goal;
    }

    public synchronized boolean questObjectiveComplete(String playerId, String questId, String objectiveId) {
        String q = quest(questId), o = skill(objectiveId);
        if (!hasQuestObjective(q, o)) return false;
        return questObjectiveProgress(playerId, q, o) >= questObjectiveGoal(q, o);
    }

    public synchronized double skillXp(String playerId, String skillId) {
        return Math.max(0, number(store.get(key("players", player(playerId), "skills", skill(skillId), "xp"))));
    }
    public synchronized void addSkillXp(String playerId, String skillId, double xp) {
        String p = player(playerId), s = skill(skillId); double add = amount(xp);
        store.set(key("players", p, "skills", s, "xp"), addFinite(skillXp(p, s), add));
    }
    public synchronized void setSkillLevel(String playerId, String skillId, int level) {
        if (level < 0 || level > 1_000_000) throw new SkriptException("Skill level must be between 0 and 1000000");
        double xp = (double) level * level * 100.0;
        store.set(key("players", player(playerId), "skills", skill(skillId), "xp"), xp);
    }
    public synchronized int skillLevel(String playerId, String skillId) {
        double xp = skillXp(playerId, skillId);
        return (int) Math.min(1_000_000, Math.floor(Math.sqrt(xp / 100.0)));
    }
    public synchronized void resetSkill(String playerId, String skillId) {
        store.set(key("players", player(playerId), "skills", skill(skillId), "xp"), null);
    }
}
