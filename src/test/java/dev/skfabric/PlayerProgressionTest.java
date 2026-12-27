package dev.skfabric;

import dev.skfabric.engine.PlayerProgression;
import dev.skfabric.engine.Ctx;
import dev.skfabric.engine.PlaceholderRegistry;
import dev.skfabric.engine.SkriptException;
import dev.skfabric.engine.Vars;

public final class PlayerProgressionTest {
    private static int checks;
    private static void check(String name, boolean ok, Object detail) {
        checks++;
        if (!ok) throw new AssertionError(name + ": " + detail);
        System.out.println("ok   " + name);
    }
    public static void main(String[] args) {
        PlayerProgression p = new PlayerProgression(new Vars.MapStore());
        p.setBalance("Player-A", 50);
        p.deposit("player-a", 25);
        check("balance set and deposit", p.balance("PLAYER-A") == 75, p.balance("player-a"));
        check("withdraw succeeds", p.withdraw("player-a", 20) && p.balance("player-a") == 55, p.balance("player-a"));
        check("withdraw prevents overdraft", !p.withdraw("player-a", 100) && p.balance("player-a") == 55, p.balance("player-a"));
        boolean rejected = false;
        try { p.deposit("player-a", Double.NaN); } catch (SkriptException expected) { rejected = true; }
        check("rejects non-finite currency", rejected, "NaN rejected");

        p.registerQuest("first_login", "First Login", 100);
        check("quest starts", p.startQuest("player-a", "first_login"), p.questStatus("player-a", "first_login"));
        check("quest is active", "active".equals(p.questStatus("player-a", "first_login")), p.questStatus("player-a", "first_login"));
        check("quest reward granted once", p.completeQuest("player-a", "first_login") == 100
                && p.balance("player-a") == 155, p.balance("player-a"));
        check("duplicate completion grants no reward", p.completeQuest("player-a", "first_login") == 0
                && p.balance("player-a") == 155, p.balance("player-a"));
        check("completed quest cannot restart", !p.startQuest("player-a", "first_login"), p.questStatus("player-a", "first_login"));
        p.resetQuest("player-a", "first_login");
        check("quest reset", "not_started".equals(p.questStatus("player-a", "first_login")), p.questStatus("player-a", "first_login"));
        p.registerQuestObjective("first_login", "mine_stone", 3);
        check("quest objective registered", p.hasQuestObjective("first_login", "mine_stone"), "objective exists");
        p.startQuest("player-a", "first_login");
        check("quest objective progress bounded", !p.addQuestObjectiveProgress("player-a", "first_login", "mine_stone", 2)
                && p.questObjectiveProgress("player-a", "first_login", "mine_stone") == 2, p.questObjectiveProgress("player-a", "first_login", "mine_stone"));
        check("quest objective completes at goal", p.addQuestObjectiveProgress("player-a", "first_login", "mine_stone", 20)
                && p.questObjectiveComplete("player-a", "first_login", "mine_stone")
                && p.questObjectiveProgress("player-a", "first_login", "mine_stone") == 3, p.questObjectiveProgress("player-a", "first_login", "mine_stone"));
        p.resetQuest("player-a", "first_login");
        check("quest reset clears objective progress", p.questObjectiveProgress("player-a", "first_login", "mine_stone") == 0,
                p.questObjectiveProgress("player-a", "first_login", "mine_stone"));

        p.addSkillXp("player-a", "mining", 399);
        check("skill xp accumulates", p.skillXp("player-a", "mining") == 399, p.skillXp("player-a", "mining"));
        check("quadratic skill level", p.skillLevel("player-a", "mining") == 1, p.skillLevel("player-a", "mining"));
        p.setSkillLevel("player-a", "mining", 12);
        check("set skill level", p.skillLevel("player-a", "mining") == 12, p.skillXp("player-a", "mining"));
        p.resetSkill("player-a", "mining");
        check("skill reset", p.skillLevel("player-a", "mining") == 0, p.skillXp("player-a", "mining"));

        Ctx context = new Ctx().set("player", "Ada");
        AutoCloseable placeholder = PlaceholderRegistry.register("test.player", c -> c.get("player"));
        check("custom placeholder resolves", "Ada".equals(PlaceholderRegistry.resolve("TEST.PLAYER", context)),
                PlaceholderRegistry.resolve("test.player", context));
        boolean duplicateRejected = false;
        try { PlaceholderRegistry.register("test.player", c -> "duplicate"); }
        catch (IllegalArgumentException expected) { duplicateRejected = true; }
        check("duplicate placeholder rejected", duplicateRejected, "duplicate registration rejected");
        try { placeholder.close(); } catch (Exception e) { throw new AssertionError(e); }
        check("placeholder handle unregisters", !PlaceholderRegistry.contains("test.player"), PlaceholderRegistry.size());

        System.out.println("ALL PASSED (" + checks + " checks)");
    }
}
