package dev.skfabric.mc;

import dev.skfabric.engine.*;
import net.minecraft.server.level.ServerPlayer;

import static dev.skfabric.engine.Syntax.*;

/**
 * Script-facing economy, quest, skill and placeholder APIs.
 * All state is stored in Vars.GLOBAL, so it follows SkFabric's normal persistence/backup rules.
 */
public final class McGameplay {
    private McGameplay() {}
    private static final PlayerProgression DATA = new PlayerProgression(Vars.GLOBAL);

    private static String playerId(ServerPlayer p) { return p.getUUID().toString(); }
    private static ServerPlayer one(Expr e, Ctx c) {
        return Mc.players(e, c).stream().findFirst().orElse(null);
    }

    public static void register() {
        // Economy
        effect("set balance of %players% to %number%", (c, a) -> {
            double value = Mc.num(a[1], c, 0);
            for (ServerPlayer p : Mc.players(a[0], c)) DATA.setBalance(playerId(p), value);
        });
        effect("add %number% to balance of %players%", (c, a) -> {
            double value = Mc.num(a[0], c, 0);
            for (ServerPlayer p : Mc.players(a[1], c)) DATA.deposit(playerId(p), value);
        });
        effect("take %number% from balance of %players%", (c, a) -> {
            double value = Mc.num(a[0], c, 0);
            for (ServerPlayer p : Mc.players(a[1], c)) {
                if (!DATA.withdraw(playerId(p), value))
                    Mc.send(p, Mc.text("&cYou don't have enough money."));
            }
        });
        expr("balance of %player%", a -> Expr.fn(c -> {
            ServerPlayer p = one(a[0], c);
            return p == null ? 0d : DATA.balance(playerId(p));
        }));
        cond("balance of %player% is at least %number%", (c, a) -> {
            ServerPlayer p = one(a[0], c);
            return p != null && DATA.balance(playerId(p)) >= Mc.num(a[1], c, 0);
        });

        // Quest definitions and player quest state
        effect("register quest %string% named %string% with reward %number%", (c, a) ->
                DATA.registerQuest(Mc.str(a[0], c), Mc.str(a[1], c), Mc.num(a[2], c, 0)));
        effect("start quest %string% for %players%", (c, a) -> {
            String quest = Mc.str(a[0], c);
            for (ServerPlayer p : Mc.players(a[1], c)) DATA.startQuest(playerId(p), quest);
        });
        effect("complete quest %string% for %players%", (c, a) -> {
            String quest = Mc.str(a[0], c);
            for (ServerPlayer p : Mc.players(a[1], c)) {
                double reward = DATA.completeQuest(playerId(p), quest);
                if (reward > 0) Mc.send(p, Mc.text("&aQuest completed! &e+" + reward));
            }
        });
        effect("reset quest %string% for %players%", (c, a) -> {
            String quest = Mc.str(a[0], c);
            for (ServerPlayer p : Mc.players(a[1], c)) DATA.resetQuest(playerId(p), quest);
        });
        cond("quest %string% is completed for %player%", (c, a) -> {
            ServerPlayer p = one(a[1], c);
            return p != null && "completed".equals(DATA.questStatus(playerId(p), Mc.str(a[0], c)));
        });
        cond("quest %string% is active for %player%", (c, a) -> {
            ServerPlayer p = one(a[1], c);
            return p != null && "active".equals(DATA.questStatus(playerId(p), Mc.str(a[0], c)));
        });
        expr("quest status of %string% for %player%", a -> Expr.fn(c -> {
            ServerPlayer p = one(a[1], c);
            return p == null ? "not_started" : DATA.questStatus(playerId(p), Mc.str(a[0], c));
        }));
        effect("register quest objective %string% in quest %string% with goal %number%", (c, a) ->
                DATA.registerQuestObjective(Mc.str(a[1], c), Mc.str(a[0], c), Mc.num(a[2], c, 0)));
        effect("add %number% progress to objective %string% in quest %string% for %players%", (c, a) -> {
            double amount = Mc.num(a[0], c, 0);
            String objective = Mc.str(a[1], c), quest = Mc.str(a[2], c);
            for (ServerPlayer p : Mc.players(a[3], c))
                DATA.addQuestObjectiveProgress(playerId(p), quest, objective, amount);
        });
        expr("quest progress of objective %string% in quest %string% for %player%", a -> Expr.fn(c -> {
            ServerPlayer p = one(a[2], c);
            return p == null ? 0d : DATA.questObjectiveProgress(playerId(p), Mc.str(a[1], c), Mc.str(a[0], c));
        }));
        cond("objective %string% in quest %string% is complete for %player%", (c, a) -> {
            ServerPlayer p = one(a[2], c);
            return p != null && DATA.questObjectiveComplete(playerId(p), Mc.str(a[1], c), Mc.str(a[0], c));
        });

        // Skill progression: XP needed for level N is N² * 100.
        effect("add %number% experience to skill %string% of %players%", (c, a) -> {
            double xp = Mc.num(a[0], c, 0); String skill = Mc.str(a[1], c);
            for (ServerPlayer p : Mc.players(a[2], c)) DATA.addSkillXp(playerId(p), skill, xp);
        });
        effect("set skill %string% of %players% to level %number%", (c, a) -> {
            int level = (int) Math.max(0, Math.min(1_000_000, Mc.num(a[2], c, 0)));
            String skill = Mc.str(a[0], c);
            for (ServerPlayer p : Mc.players(a[1], c)) DATA.setSkillLevel(playerId(p), skill, level);
        });
        effect("reset skill %string% of %players%", (c, a) -> {
            String skill = Mc.str(a[0], c);
            for (ServerPlayer p : Mc.players(a[1], c)) DATA.resetSkill(playerId(p), skill);
        });
        expr("skill level of %string% for %player%", a -> Expr.fn(c -> {
            ServerPlayer p = one(a[1], c);
            return p == null ? 0d : (double) DATA.skillLevel(playerId(p), Mc.str(a[0], c));
        }));
        expr("skill experience of %string% for %player%", a -> Expr.fn(c -> {
            ServerPlayer p = one(a[1], c);
            return p == null ? 0d : DATA.skillXp(playerId(p), Mc.str(a[0], c));
        }));
        cond("skill %string% of %player% is at least level %number%", (c, a) -> {
            ServerPlayer p = one(a[1], c);
            return p != null && DATA.skillLevel(playerId(p), Mc.str(a[0], c)) >= Mc.num(a[2], c, 0);
        });

        // Lightweight placeholder resolver for messages, scoreboards and GUI text.
        expr("placeholder %string% for %player%", a -> Expr.fn(c -> {
            ServerPlayer p = one(a[1], c);
            if (p == null) return "";
            String name = Mc.str(a[0], c);
            String extensionValue = PlaceholderRegistry.resolve(name, c);
            return extensionValue != null ? extensionValue : placeholder(name, p);
        }));
    }

    private static String placeholder(String raw, ServerPlayer p) {
        String key = raw == null ? "" : raw.trim().toLowerCase(java.util.Locale.ROOT);
        return switch (key) {
            case "player", "player_name", "name" -> p.getName().getString();
            case "uuid", "player_uuid" -> p.getUUID().toString();
            case "balance", "money" -> Double.toString(DATA.balance(playerId(p)));
            case "world" -> p.level().dimension().identifier().toString();
            case "health" -> Float.toString(p.getHealth());
            case "max_health" -> Float.toString(p.getMaxHealth());
            case "food", "hunger" -> Integer.toString(p.getFoodData().getFoodLevel());
            case "level", "vanilla_level" -> Integer.toString(p.experienceLevel);
            default -> {
                if (key.startsWith("skill:")) yield Integer.toString(DATA.skillLevel(playerId(p), key.substring(6)));
                if (key.startsWith("skill_xp:")) yield Double.toString(DATA.skillXp(playerId(p), key.substring(9)));
                if (key.startsWith("quest:")) yield DATA.questStatus(playerId(p), key.substring(6));
                yield "";
            }
        };
    }
}
