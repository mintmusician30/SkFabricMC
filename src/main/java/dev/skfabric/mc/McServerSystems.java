package dev.skfabric.mc;

import dev.skfabric.engine.SkriptException;
import dev.skfabric.engine.Syntax;
import dev.skfabric.engine.Vars;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import static dev.skfabric.engine.Syntax.*;
import static dev.skfabric.mc.Mc.*;

/**
 * Server-facing presentation systems implemented on top of vanilla commands.
 * Using the server command dispatcher keeps this layer insulated from scoreboard and
 * display-entity implementation changes between Minecraft minor releases.
 */
public final class McServerSystems {
    private static final String HOLO_ROOT = "skfabric::holograms::";
    private static final String BAR_ROOT = "skfabric::bossbars::";
    private static final Pattern ID = Pattern.compile("[a-z0-9_.-]{1,48}");
    private McServerSystems() {}

    public static void register() {
        // Scoreboards. Objective identifiers follow vanilla's 16-character restriction.
        effect("create scoreboard %string% named %string%", (c, a) -> {
            String id = objective(Mc.str(a[0], c));
            Object board = Mc.tryInvoke(Mc.server, "getScoreboard");
            Object existing = board == null ? null : Mc.tryInvoke(board, "getObjective", id);
            if (existing == null) runCommand(CONSOLE, "scoreboard objectives add " + id + " dummy " + jsonText(Mc.str(a[1], c)));
            else runCommand(CONSOLE, "scoreboard objectives modify " + id + " displayname " + jsonText(Mc.str(a[1], c)));
        });
        effect("remove scoreboard %string%", (c, a) ->
                runCommand(CONSOLE, "scoreboard objectives remove " + objective(Mc.str(a[0], c))));
        effect("set sidebar scoreboard %string%", (c, a) ->
                runCommand(CONSOLE, "scoreboard objectives setdisplay sidebar " + objective(Mc.str(a[0], c))));
        effect("clear sidebar scoreboard", (c, a) ->
                runCommand(CONSOLE, "scoreboard objectives setdisplay sidebar"));
        effect("set score of %players% in scoreboard %string% to %number%", (c, a) -> {
            String obj = objective(Mc.str(a[1], c));
            int value = safeScore(Mc.num(a[2], c, 0));
            for (ServerPlayer p : Mc.players(a[0], c))
                runCommand(CONSOLE, "scoreboard players set " + playerName(p) + " " + obj + " " + value);
        });
        effect("add %number% to score of %players% in scoreboard %string%", (c, a) -> {
            String obj = objective(Mc.str(a[2], c));
            int value = safeScore(Mc.num(a[0], c, 0));
            for (ServerPlayer p : Mc.players(a[1], c))
                runCommand(CONSOLE, "scoreboard players add " + playerName(p) + " " + obj + " " + value);
        });
        effect("remove %number% from score of %players% in scoreboard %string%", (c, a) -> {
            String obj = objective(Mc.str(a[2], c));
            int value = safeScore(Mc.num(a[0], c, 0));
            for (ServerPlayer p : Mc.players(a[1], c))
                runCommand(CONSOLE, "scoreboard players remove " + playerName(p) + " " + obj + " " + value);
        });
        expr("score of %player% in scoreboard %string%", a -> dev.skfabric.engine.Expr.fn(c -> {
            ServerPlayer p = Mc.players(a[0], c).stream().findFirst().orElse(null);
            if (p == null || Mc.server == null) return 0d;
            Object board = Mc.tryInvoke(Mc.server, "getScoreboard");
            if (board == null) return 0d;
            Object objective = Mc.tryInvoke(board, "getObjective", objective(Mc.str(a[1], c)));
            if (objective == null) return 0d;
            Object score = Mc.tryInvoke(board, "getPlayerScoreInfo", p.getScoreboardName(), objective);
            Object value = score == null ? null : Mc.tryInvoke(score, "value");
            if (!(value instanceof Number)) value = score == null ? null : Mc.tryInvoke(score, "getValue");
            return value instanceof Number n ? n.doubleValue() : 0d;
        }));

        // Teams share vanilla scoreboard state, so they interoperate with commands and other mods.
        effect("create team %string% named %string%", (c, a) -> {
            String id = teamId(Mc.str(a[0], c));
            Object board = Mc.tryInvoke(Mc.server, "getScoreboard");
            Object existing = board == null ? null : Mc.tryInvoke(board, "getPlayerTeam", id);
            if (existing == null) runCommand(CONSOLE, "team add " + id + " " + jsonText(Mc.str(a[1], c)));
            else runCommand(CONSOLE, "team modify " + id + " displayName " + jsonText(Mc.str(a[1], c)));
        });
        effect("remove team %string%", (c, a) -> runCommand(CONSOLE, "team remove " + teamId(Mc.str(a[0], c))));
        effect("add %players% to team %string%", (c, a) -> {
            String id = teamId(Mc.str(a[1], c));
            for (ServerPlayer p : Mc.players(a[0], c)) runCommand(CONSOLE, "team join " + id + " " + playerName(p));
        });
        effect("remove %players% from team %string%", (c, a) -> {
            String id = teamId(Mc.str(a[1], c));
            for (ServerPlayer p : Mc.players(a[0], c)) runCommand(CONSOLE, "team leave " + playerName(p));
        });
        effect("set team %string% color to %string%", (c, a) ->
                runCommand(CONSOLE, "team modify " + teamId(Mc.str(a[0], c)) + " color " + teamColor(Mc.str(a[1], c))));
        effect("set team %string% prefix to %string%", (c, a) ->
                runCommand(CONSOLE, "team modify " + teamId(Mc.str(a[0], c)) + " prefix " + jsonText(Mc.str(a[1], c))));
        effect("set team %string% friendly fire to %boolean%", (c, a) ->
                runCommand(CONSOLE, "team modify " + teamId(Mc.str(a[0], c)) + " friendlyFire " + Boolean.TRUE.equals(a[1].one(c))));
        cond("%player% is in team %string%", (c, a) -> {
            ServerPlayer p = Mc.players(a[0], c).stream().findFirst().orElse(null);
            if (p == null || Mc.server == null) return false;
            Object board = Mc.tryInvoke(Mc.server, "getScoreboard");
            Object team = board == null ? null : Mc.tryInvoke(board, "getPlayersTeam", p.getScoreboardName());
            Object name = team == null ? null : Mc.tryInvoke(team, "getName");
            return name != null && teamId(Mc.str(a[1], c)).equalsIgnoreCase(String.valueOf(name));
        });

        // Persistent named boss bars. Values are stored in the same atomic variable store as scripts.
        effect("create persistent bossbar %string% named %string%", (c, a) -> {
            String id = resourceId(Mc.str(a[0], c));
            String name = Mc.str(a[1], c);
            List<Object> data = List.of(name, 1000d, "purple", 1000d);
            Vars.GLOBAL.set(BAR_ROOT + id, data);
            createBossbar(id, data);
        });
        effect("set bossbar %string% progress to %number%", (c, a) -> {
            String id = resourceId(Mc.str(a[0], c));
            List<Object> data = list(BAR_ROOT + id);
            if (data == null) throw new SkriptException("Unknown SkFabric bossbar: " + id);
            double progress = Math.max(0, Math.min(1, Mc.num(a[1], c, 0)));
            int max = Math.max(1, ((Number) data.get(1)).intValue());
            data.set(3, (double) Math.round(max * progress));
            Vars.GLOBAL.set(BAR_ROOT + id, data);
            runCommand(CONSOLE, "bossbar set " + id + " value " + ((Number) data.get(3)).intValue());
        });
        effect("set bossbar %string% color to %string%", (c, a) -> {
            String id = resourceId(Mc.str(a[0], c));
            List<Object> data = list(BAR_ROOT + id);
            if (data == null) throw new SkriptException("Unknown SkFabric bossbar: " + id);
            String color = color(Mc.str(a[1], c));
            data.set(2, color);
            Vars.GLOBAL.set(BAR_ROOT + id, data);
            runCommand(CONSOLE, "bossbar set " + id + " color " + color);
        });
        effect("set bossbar %string% name to %string%", (c, a) -> {
            String id = resourceId(Mc.str(a[0], c));
            List<Object> data = list(BAR_ROOT + id);
            if (data == null) throw new SkriptException("Unknown SkFabric bossbar: " + id);
            data.set(0, Mc.str(a[1], c));
            Vars.GLOBAL.set(BAR_ROOT + id, data);
            runCommand(CONSOLE, "bossbar set " + id + " name " + jsonText(Mc.str(a[1], c)));
        });
        effect("show bossbar %string% to %players%", (c, a) -> {
            String id = resourceId(Mc.str(a[0], c));
            requireBossbar(id);
            Object bar = bossbarObject(id);
            if (bar == null) throw new SkriptException("Minecraft could not resolve bossbar: " + id);
            for (ServerPlayer p : Mc.players(a[1], c)) Mc.tryInvoke(bar, "addPlayer", p);
        });
        effect("hide bossbar %string% from %players%", (c, a) -> {
            String id = resourceId(Mc.str(a[0], c));
            requireBossbar(id);
            Object bar = bossbarObject(id);
            if (bar == null) throw new SkriptException("Minecraft could not resolve bossbar: " + id);
            for (ServerPlayer p : Mc.players(a[1], c)) Mc.tryInvoke(bar, "removePlayer", p);
        });
        effect("remove persistent bossbar %string%", (c, a) -> {
            String id = resourceId(Mc.str(a[0], c));
            Vars.GLOBAL.set(BAR_ROOT + id, null);
            runCommand(CONSOLE, "bossbar remove " + id);
        });

        // Text-display holograms. A saved record is recreated after a server restart.
        effect("create hologram %string% at %location% with text %string%", (c, a) -> {
            String id = id(Mc.str(a[0], c));
            Loc loc = Mc.needLoc(a[1], c);
            if (loc.level() == null) throw new SkriptException("Hologram location has no server world");
            String text = Mc.str(a[2], c);
            List<Object> data = new ArrayList<>(List.of(worldName(loc.level()), loc.x(), loc.y(), loc.z(), text));
            Vars.GLOBAL.set(HOLO_ROOT + id, data);
            spawnHologram(id, data);
        });
        effect("update hologram %string% to %string%", (c, a) -> {
            String id = id(Mc.str(a[0], c));
            List<Object> data = list(HOLO_ROOT + id);
            if (data == null) throw new SkriptException("Unknown SkFabric hologram: " + id);
            data.set(4, Mc.str(a[1], c));
            Vars.GLOBAL.set(HOLO_ROOT + id, data);
            spawnHologram(id, data);
        });
        effect("remove hologram %string%", (c, a) -> {
            String id = id(Mc.str(a[0], c));
            List<Object> data = list(HOLO_ROOT + id);
            if (data != null) killHologram(id, data);
            Vars.GLOBAL.set(HOLO_ROOT + id, null);
        });
    }

    /** Called after Vars.load and before scripts are reloaded. */
    public static void restorePersistentUi() {
        if (Mc.server == null) return;
        for (String key : Vars.GLOBAL.keys(HOLO_ROOT)) {
            String id = key.substring(HOLO_ROOT.length());
            List<Object> data = list(key);
            if (data != null && data.size() >= 5) spawnHologram(id, data);
        }
        for (String key : Vars.GLOBAL.keys(BAR_ROOT)) {
            String id = key.substring(BAR_ROOT.length());
            List<Object> data = list(key);
            if (data != null && data.size() >= 4) createBossbar(id, data);
        }
    }

    private static Object bossbarObject(String id) {
        Object events = Mc.tryInvoke(Mc.server, "getCustomBossEvents");
        return events == null ? null : Mc.tryInvoke(events, "get", Mc.id(id));
    }

    private static void createBossbar(String id, List<Object> d) {
        String name = String.valueOf(d.get(0));
        int max = Math.max(1, ((Number) d.get(1)).intValue());
        int value = Math.max(0, Math.min(max, ((Number) d.get(3)).intValue()));
        runCommand(CONSOLE, "bossbar remove " + id);
        runCommand(CONSOLE, "bossbar add " + id + " " + jsonText(name));
        runCommand(CONSOLE, "bossbar set " + id + " max " + max);
        runCommand(CONSOLE, "bossbar set " + id + " value " + value);
        runCommand(CONSOLE, "bossbar set " + id + " color " + color(String.valueOf(d.get(2))));
    }

    private static void spawnHologram(String id, List<Object> d) {
        if (d.size() < 5) return;
        ServerLevel world = Mc.world(String.valueOf(d.get(0)));
        if (world == null) return;
        String tag = "skfabric_holo_" + id;
        String dim = world.dimension().identifier().toString();
        String x = Double.toString(((Number) d.get(1)).doubleValue());
        String y = Double.toString(((Number) d.get(2)).doubleValue());
        String z = Double.toString(((Number) d.get(3)).doubleValue());
        String component = jsonText(String.valueOf(d.get(4))).replace("'", "\\'");
        runCommand(CONSOLE, "execute in " + dim + " run kill @e[type=minecraft:text_display,tag=" + tag + "]");
        runCommand(CONSOLE, "execute in " + dim + " run summon minecraft:text_display " + x + " " + y + " " + z
                + " {text:'" + component + "',billboard:\"center\",see_through:1b,shadow:1b,Tags:[\"" + tag + "\"]}");
    }

    private static void killHologram(String id, List<Object> d) {
        if (d.isEmpty()) return;
        ServerLevel world = Mc.world(String.valueOf(d.get(0)));
        if (world == null) return;
        runCommand(CONSOLE, "execute in " + world.dimension().identifier() + " run kill @e[type=minecraft:text_display,tag=skfabric_holo_" + id + "]");
    }

    private static List<Object> list(String key) {
        Object value = Vars.GLOBAL.get(key);
        if (!(value instanceof List<?> raw)) return null;
        return new ArrayList<>(raw);
    }
    private static void requireBossbar(String id) {
        if (list(BAR_ROOT + id) == null) throw new SkriptException("Unknown SkFabric bossbar: " + id);
    }
    private static String teamId(String raw) {
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (!s.matches("[a-z0-9_.+-]{1,16}")) throw new SkriptException("Invalid team id (1-16 letters, digits, _, ., + or -): " + raw);
        return s;
    }
    private static String teamColor(String raw) {
        String c = raw.trim().toLowerCase(Locale.ROOT);
        if (!List.of("black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white", "reset").contains(c))
            throw new SkriptException("Invalid team color: " + raw);
        return c;
    }
    private static String objective(String raw) {
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (!s.matches("[a-z0-9_.+-]{1,16}")) throw new SkriptException("Invalid scoreboard objective (1-16 letters, digits, _, ., + or -): " + raw);
        return s;
    }
    private static String resourceId(String raw) {
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (!s.contains(":")) s = "skfabric:" + s;
        if (!s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) throw new SkriptException("Invalid bossbar id: " + raw);
        return s;
    }
    private static String id(String raw) {
        String s = raw.trim().toLowerCase(Locale.ROOT).replace(' ', '_');
        if (!ID.matcher(s).matches()) throw new SkriptException("Invalid id: " + raw);
        return s;
    }
    private static String playerName(ServerPlayer p) {
        String n = Mc.name(p);
        if (!n.matches("[A-Za-z0-9_]{1,16}")) throw new SkriptException("Unsafe player name for scoreboard command");
        return n;
    }
    private static int safeScore(double n) {
        if (!Double.isFinite(n)) throw new SkriptException("Score must be finite");
        return (int) Math.max(Integer.MIN_VALUE, Math.min(Integer.MAX_VALUE, Math.round(n)));
    }
    private static String color(String raw) {
        String c = raw.trim().toLowerCase(Locale.ROOT);
        if (!List.of("pink", "blue", "red", "green", "yellow", "purple", "white").contains(c))
            throw new SkriptException("Bossbar color must be pink, blue, red, green, yellow, purple or white");
        return c;
    }
    private static String jsonText(String text) {
        List<String> parts = new ArrayList<>();
        StringBuilder segment = new StringBuilder();
        String color = null;
        boolean bold = false, italic = false, underlined = false, strikethrough = false, obfuscated = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '&' && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                String nextColor = legacyColor(code);
                boolean formatting = "klmnor".indexOf(code) >= 0;
                if (nextColor != null || formatting) {
                    appendTextPart(parts, segment, color, bold, italic, underlined, strikethrough, obfuscated);
                    i++;
                    if (nextColor != null) {
                        color = nextColor;
                        bold = italic = underlined = strikethrough = obfuscated = false;
                    } else switch (code) {
                        case 'k' -> obfuscated = true;
                        case 'l' -> bold = true;
                        case 'm' -> strikethrough = true;
                        case 'n' -> underlined = true;
                        case 'o' -> italic = true;
                        case 'r' -> { color = null; bold = italic = underlined = strikethrough = obfuscated = false; }
                    }
                    continue;
                }
            }
            segment.append(ch);
        }
        appendTextPart(parts, segment, color, bold, italic, underlined, strikethrough, obfuscated);
        return "{\"text\":\"\",\"extra\":[" + String.join(",", parts) + "]}";
    }

    private static void appendTextPart(List<String> parts, StringBuilder segment, String color,
                                       boolean bold, boolean italic, boolean underlined,
                                       boolean strikethrough, boolean obfuscated) {
        if (segment.length() == 0) return;
        StringBuilder part = new StringBuilder("{\"text\":\"").append(jsonEscape(segment.toString())).append('"');
        if (color != null) part.append(",\"color\":\"").append(color).append('"');
        if (bold) part.append(",\"bold\":true");
        if (italic) part.append(",\"italic\":true");
        if (underlined) part.append(",\"underlined\":true");
        if (strikethrough) part.append(",\"strikethrough\":true");
        if (obfuscated) part.append(",\"obfuscated\":true");
        parts.add(part.append('}').toString());
        segment.setLength(0);
    }

    private static String legacyColor(char code) {
        return switch (code) {
            case '0' -> "black"; case '1' -> "dark_blue"; case '2' -> "dark_green"; case '3' -> "dark_aqua";
            case '4' -> "dark_red"; case '5' -> "dark_purple"; case '6' -> "gold"; case '7' -> "gray";
            case '8' -> "dark_gray"; case '9' -> "blue"; case 'a' -> "green"; case 'b' -> "aqua";
            case 'c' -> "red"; case 'd' -> "light_purple"; case 'e' -> "yellow"; case 'f' -> "white";
            default -> null;
        };
    }

    private static String jsonEscape(String text) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            switch (ch) {
                case '\\' -> b.append("\\\\");
                case '"' -> b.append("\\\"");
                case '\n' -> b.append("\\n");
                case '\r' -> b.append("\\r");
                case '\t' -> b.append("\\t");
                default -> { if (ch >= 0x20) b.append(ch); }
            }
        }
        return b.toString();
    }
}
