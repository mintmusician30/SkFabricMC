package dev.skfabric.mc;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import dev.skfabric.engine.*;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

public final class SkMod implements ModInitializer {
    public static final Logger LOG = LoggerFactory.getLogger("skfabric");
    static Path scriptsDir, varsFile, configFile;
    static final Set<String> REGISTERED = new HashSet<>();
    static final Map<String, Long> COOLDOWNS = new HashMap<>();
    /** Virtual source paths: package.heavysk!/scripts/file.sk */
    static final Map<String, String> PACKAGE_SCRIPTS = new LinkedHashMap<>();
    static List<String> lastErrors = new ArrayList<>();

    @Override public void onInitialize() {
        Path root = FabricLoader.getInstance().getGameDir().resolve("skfabric").toAbsolutePath().normalize();
        scriptsDir = root.resolve("scripts").normalize();
        varsFile = root.resolve("variables.tsv").normalize();
        configFile = root.resolve("config.properties").normalize();
        try {
            Files.createDirectories(scriptsDir);
            if (!Files.exists(configFile)) Files.writeString(configFile, Config.defaultText());
            List<String> configProblems = Config.load(configFile);
            for (String problem : configProblems) LOG.warn("Config: {}", problem);
            seedStarterScript();
        } catch (IOException e) { LOG.error("Can't create {}", scriptsDir, e); }

        Parser.importResolver = SkMod::readScript;
        Vars.codec(new ItemStackVariableCodec());
        Bus.errorSink = (m, e) -> {
            if (Config.enableErrorLogging) { LOG.error(m); if (e != null && !(e instanceof SkriptException)) LOG.error("", e); }
        };

        // order matters: first registered match wins
        CoreSyntax.registerBasics();
        McTypes.register();
        // specific patterns first: catch-all registrations below must not swallow them
        EntityItemWorldGapSyntax.register();
        EvGapEvents.register();
        ItemComponentSections.register();
        TimespanBossbarBanSyntax.register();
        TagsTeamsMessageSyntax.register();
        EnchantmentLevelSyntax.register();
        ColorQuaternionSyntax.register();
        BlockStateAttributeScoreSyntax.register();
        RecipeSyntax.register();
        SkriptCoreGapSyntax.register();
        SkBeeGapSyntax.register();
        ResourcePackSection.register();
        McEffects.register();
        McConds.register();
        McExprs.register();
        McEvents.registerSyntax();
        McExtra.registerSyntax();
        McGameplay.register();
        McServerSystems.register();
        PumpkinMinecraftSyntax.register();
        PumpkinServerSyntax.register();
        PumpkinConditionSyntax.register();
        PumpkinWorldSyntax.register();
        PumpkinItemSyntax.register();
        PumpkinBatch9Minecraft.register();
        dev.skfabric.engine.PumpkinBatch10.registerEvents();
        PumpkinBatch11Minecraft.register();
        PumpkinBatch12Minecraft.register();
        PumpkinBatch13Minecraft.register();
        PumpkinBatch14Minecraft.register();
        PumpkinBatch15Minecraft.register();
        PumpkinBatch16Minecraft.register();
        PumpkinBatch16Minecraft.init(root);
        PumpkinBatch17Minecraft.register();
        PumpkinBatch18Minecraft.register();
        PumpkinBatch19Minecraft.register();
        PumpkinBatch20Minecraft.register();
        AdditionalMinecraft.register();
        NbtExtra.register();
        SkBeeExtra.register();
        ExtraMinecraftSyntax.register();
        GapListSyntaxPart1.register();
        GapListSyntaxPart2.register();
        GapListSyntaxPart3.register();
        GapListSyntaxPart4.register();
        GapListSyntaxPart5.register();
        GapListSyntaxPart6.register();
        GapListSyntaxPart7.register();
        GapListSyntaxPart8.register();
        dev.skfabric.engine.SkriptPropertyParity.register();
        dev.skfabric.engine.SkriptTextVectorParity.register();
        SkriptPropertyExpressionsMc.register();
        SkriptPropertyExpressionsMc2.register();
        SkriptConditionParity.register();
        SkriptEffectsEventsParity.register();
        SkriptEffectParity.register();
        dev.skfabric.engine.SkriptSplitNormalizeParity.register();
        SkriptGameplayParity.register();
        SkriptTextComponentParity.register();
        SkriptItemComponentParity.register();
        SkriptEventsExtraParity.register();
        SkriptEquippableParity.register();
        SkriptStructureNbtParity.register();
        SkriptCombatEntityParity.register();
        SkriptVirtualFurnaceParity.register();
        SkriptAgingPotionParity.register();
        SkriptTextExtraParity.register();
        SkriptMerchantParity.register();
        SkriptLootTableParity.register();
        SkriptServerMiscParity.register();
        SkriptFastboardParity.register();
        SkriptPlayerWorldParity.register();
        SkriptMixinEvents.register();
        SkriptItemInputParity.register();
        SkriptItemSectionParity.register();
        SkriptDialogParity.register();
        SkriptSkBeeStructureSections.register();
        SkriptSpawnLocateParity.register();
        SkriptFishingBrewingSyntax.register();
        dev.skfabric.engine.EventKeyExprs.register();
        DeadStubFixesMinecraft.register();
        NativeParityMinecraft.register();
        PumpkinRemainingMinecraft.register();
        PumpkinFinalMinecraft.register();
        SkBeeRemainingMinecraft.register();
        SkBeeRemainingPart2.register();
        Batch3Minecraft.register();
        SkriptGapFillSyntax.register();
        SkriptSkBeeCatalogParity.register();
        PumpkinFinalMinecraft.hooks();
        // wordings from Skript/SkBee that already exist under a different pattern (table generated from their sources)
        SkriptPropertyPatternRegistrations.register();
        SkriptRuntimeBehaviorParity.register();
        SyntaxAliases.register();
        CoreSyntax.registerFallbacks();
        int[] n = Syntax.counts();
        LOG.info("Registered {} events, {} effects, {} conditions, {} expressions", n[0], n[1], n[2], n[3]);

        McEvents.registerHooks();
        McExtra.registerHooks();
        NativeParityMinecraft.registerHooks();
        SkriptEffectsEventsParity.registerHooks();
        SkriptEventsExtraParity.registerHooks();
        SkriptVirtualFurnaceParity.registerHooks();
        SkriptAgingPotionParity.registerHooks();
        SkriptGapFillSyntax.registerHooks();
        SkriptServerMiscParity.registerHooks();
        loadAddons();

        CommandRegistrationCallback.EVENT.register((d, access, env) -> registerAdmin(d));
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            Mc.server = server;
            try { Vars.load(varsFile); } catch (IOException e) { LOG.error("Couldn't load variables", e); }
            McServerSystems.restorePersistentUi();
            reload(null);
        });
        ServerLifecycleEvents.SERVER_STOPPING.register(server -> { save(); Vars.flush(); for (String id : dev.skfabric.api.SkFabricAPI.addons()) dev.skfabric.api.SkFabricAPI.unloadAddon(id); });
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> Mc.server = null);
        // autosave: interval from config.properties (autosave-seconds); the disk write runs off the server thread
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(s -> {
            long every = Math.max(20L, Config.autosaveSeconds * 20L);
            if (s.getTickCount() % every == 0) saveAsync();
        });
    }

    /** Writes the bundled starter script only when the scripts folder has no scripts yet. */
    static void seedStarterScript() {
        try {
            Files.createDirectories(scriptsDir);
            boolean hasAnyScripts;
            try (Stream<Path> s = Files.walk(scriptsDir)) {
                hasAnyScripts = s.anyMatch(p -> Files.isRegularFile(p) && p.toString().endsWith(".sk"));
            }
            if (hasAnyScripts) return;
            Path starter = scriptsDir.resolve("example.sk");
            if (Files.exists(starter)) return;
            try (java.io.InputStream in = SkMod.class.getResourceAsStream("/skfabric/scripts/example.sk")) {
                if (in != null) Files.copy(in, starter);
                else Files.writeString(starter, "command /skfabric_help:\n    trigger:\n        send \"&6SkFabric &7is running. Scripts live in &fskfabric/scripts\" to sender\n");
            }
            LOG.info("Created starter script {}", starter);
        } catch (IOException e) { LOG.warn("Couldn't create starter script: {}", e.getMessage()); }
    }

    /** Loads every mod that declares a {@code skfabric:addon} entrypoint (see {@link dev.skfabric.api.SkAddon}). */
    static void loadAddons() {
        var containers = FabricLoader.getInstance().getEntrypointContainers("skfabric:addon", dev.skfabric.api.SkAddon.class);
        for (var container : containers) {
            String id = container.getProvider().getMetadata().getId();
            try {
                if (dev.skfabric.api.SkFabricAPI.loadAddon(id, container.getEntrypoint())) LOG.info("Loaded SkFabric addon {} ({} registrations)", id, dev.skfabric.api.SkFabricAPI.registrationCount(id));
            } catch (Throwable t) { LOG.error("SkFabric addon {} could not be created", id, t); }
        }
        int[] n = Syntax.counts();
        if (!containers.isEmpty()) LOG.info("Syntax after addons: {} events, {} effects, {} conditions, {} expressions", n[0], n[1], n[2], n[3]);
    }

    static void saveAsync() { try { Vars.saveAsync(varsFile); } catch (RuntimeException e) { LOG.error("Couldn't start variable save", e); } }
    static void save() { try { Vars.save(varsFile); } catch (IOException e) { LOG.error("Couldn't save variables", e); } }

    // ------------------------------------------------------------------ loading
    static List<String> reload(CommandSourceStack who) {
        Bus.fire("unload", c -> {});
        Bus.clear();
        SkBeeExtra.reset();
        List<String> errors = new ArrayList<>();
        try { Files.createDirectories(scriptsDir); seedStarterScript(); } catch (IOException e) { errors.add("Can't create scripts folder: " + e.getMessage()); }
        try { errors.addAll(Config.load(configFile)); } catch (IOException e) { errors.add("Can't read config.properties: " + e.getMessage()); }
        int files = 0;
        PACKAGE_SCRIPTS.clear();
        Map<String, HeavySkPackage.Loaded> loadedPackages = new LinkedHashMap<>();
        // Index every package first so imports can cross package boundaries regardless of file order.
        if (Config.enableHeavySk) {
            try (Stream<Path> s = Files.walk(scriptsDir)) {
                List<Path> packages = s.filter(p -> p.toString().endsWith(".heavysk") && !p.getFileName().toString().startsWith("-")).sorted().toList();
                for (Path pkg : packages) {
                    String packagePath = scriptsDir.relativize(pkg).toString().replace('\\', '/');
                    try {
                        HeavySkPackage.Loaded loaded = HeavySkPackage.read(pkg.toFile());
                        loadedPackages.put(packagePath, loaded);
                        for (var entry : loaded.scripts().entrySet()) PACKAGE_SCRIPTS.put(packagePath + "!/" + entry.getKey(), entry.getValue());
                    } catch (Exception e) { errors.add(packagePath + ": invalid HeavySK package: " + e.getMessage()); }
                }
            } catch (IOException e) { errors.add("Can't scan HeavySK packages: " + e.getMessage()); }
        }
        try (Stream<Path> s = Files.walk(scriptsDir)) {
            List<Path> sources = s.filter(p -> p.toString().endsWith(".sk") && !p.getFileName().toString().startsWith("-")).sorted().toList();
            for (Path p : sources) {
                files++;
                try { errors.addAll(Parser.load(scriptsDir.relativize(p).toString().replace('\\', '/'), Files.readString(p))); }
                catch (IOException e) { errors.add(p + ": " + e.getMessage()); }
            }
        } catch (IOException e) { errors.add("Can't read scripts folder: " + e.getMessage()); }
        for (var pkgEntry : loadedPackages.entrySet()) {
            HeavySkPackage.Loaded loaded = pkgEntry.getValue();
            for (var entry : loaded.scripts().entrySet()) {
                String virtualName = pkgEntry.getKey() + "!/" + entry.getKey();
                errors.addAll(Parser.load(virtualName, entry.getValue()));
                files++;
            }
            LOG.info("Loaded HeavySK package {} v{} ({} script(s))", loaded.packageId(), loaded.version(), loaded.scripts().size());
        }
        errors.addAll(Bus.validateDependencies());
        registerScriptCommands();
        Bus.fire("load", c -> {});
        dev.skfabric.api.SkFabricAPI.notifyScriptsLoaded();
        lastErrors = errors;
        LOG.info("Loaded {} script(s): {} trigger(s), {} command(s), {} function(s), {} error(s)",
                files, Bus.triggerCount(), Bus.COMMANDS.size(), Bus.FUNCS.size(), errors.size());
        if (Config.enableErrorLogging) for (String e : errors) LOG.error(e);
        return errors;
    }

    // ------------------------------------------------------------------ script commands
    static void registerScriptCommands() {
        if (Mc.server == null) return;
        CommandDispatcher<CommandSourceStack> d = Mc.server.getCommands().getDispatcher();
        boolean added = false;
        for (String label : Bus.COMMANDS.keySet()) {
            if (label.equals("skript") || label.equals("sk")) { LOG.warn("Script command '/{}' conflicts with a built-in command and was skipped", label); continue; }
            if (!REGISTERED.add(label)) continue;      // Brigadier nodes can't be cleanly removed; the table behind them is swapped on reload
            d.register(Commands.literal(label)
                    .executes(ctx -> runScriptCommand(ctx, label, ""))
                    .then(Commands.argument("args", StringArgumentType.greedyString())
                            .executes(ctx -> runScriptCommand(ctx, label, StringArgumentType.getString(ctx, "args")))));
            added = true;
        }
        if (added) for (ServerPlayer p : Mc.online()) Mc.server.getCommands().sendCommands(p);
    }

    static int runScriptCommand(CommandContext<CommandSourceStack> ctx, String label, String raw) {
        Bus.SkCommand cmd = Bus.command(label);
        Object sender = ctx.getSource().getEntity() instanceof ServerPlayer p ? p : Mc.CONSOLE;
        if (cmd == null) { Mc.send(sender, Component.literal("Unknown command.")); return 0; }
        boolean isPlayer = sender instanceof ServerPlayer;
        if (cmd.executableBy.startsWith("player") && !isPlayer) { Mc.send(sender, Component.literal("This command can only be used by players.")); return 0; }
        if (cmd.executableBy.startsWith("console") && isPlayer) { Mc.send(sender, Component.literal("This command can only be used from the console.")); return 0; }
        if (cmd.permission != null && sender instanceof ServerPlayer p && !Mc.hasPerm(p, cmd.permission)) {
            Mc.send(sender, Mc.text(cmd.permMessage != null ? cmd.permMessage : "&cYou don't have permission to do that.")); return 0;
        }
        if (cmd.cooldownTicks > 0 && sender instanceof ServerPlayer p) {
            String k = cmd.name + "/" + p.getUUID();
            long now = Mc.server.getTickCount(), until = COOLDOWNS.getOrDefault(k, 0L);
            if (now < until) { Mc.send(p, Mc.text("&cYou must wait " + new Types.Timespan(until - now) + " before using this again.")); return 0; }
            COOLDOWNS.put(k, now + cmd.cooldownTicks);
        }
        List<Object> args = Bus.parseArgs(cmd, raw);
        if (args == null) { Mc.send(sender, Mc.text(cmd.usage != null ? cmd.usage : defaultUsage(cmd))); return 0; }
        Bus.execute(cmd, args, raw, c -> {
            c.set("sender", sender);
            if (sender instanceof ServerPlayer p) c.set("player", p).set("world", Mc.lvl(p));
            c.set("command", cmd.name);
        });
        return 1;
    }

    static String defaultUsage(Bus.SkCommand c) {
        StringBuilder sb = new StringBuilder("&cUsage: /" + c.name);
        for (Bus.ArgSpec a : c.args) sb.append(a.optional ? " [<" : " <").append(a.type).append(a.optional ? ">]" : ">");
        return sb.toString();
    }

    // ------------------------------------------------------------------ script file helpers
    static String readScript(String name) {
        String packaged = PACKAGE_SCRIPTS.get(name);
        if (packaged != null) return packaged;
        try {
            Path p = scriptsDir.resolve(name).normalize();
            return p.startsWith(scriptsDir) && Files.isRegularFile(p) ? Files.readString(p) : null;
        } catch (IOException | RuntimeException e) { return null; }
    }
    /** Script names relative to the scripts folder, '/'-separated; disabled ones keep their '-' prefix. */
    static List<String> scriptFiles() {
        try (Stream<Path> s = Files.walk(scriptsDir)) {
            return s.filter(p -> p.toString().endsWith(".sk")).map(p -> scriptsDir.relativize(p).toString().replace('\\', '/')).sorted().toList();
        } catch (IOException e) { return List.of(); }
    }
    static boolean isDisabled(String name) { return name.substring(name.lastIndexOf('/') + 1).startsWith("-"); }
    static String enabledName(String name) { int i = name.lastIndexOf('/') + 1; return name.substring(0, i) + name.substring(i).replaceFirst("^-", ""); }
    static String disabledName(String name) { int i = name.lastIndexOf('/') + 1; return name.substring(0, i) + "-" + name.substring(i).replaceFirst("^-", ""); }

    /** (Re)loads one script: removes whatever it registered, then parses it again. */
    static List<String> loadOne(String name) {
        unloadOne(name);
        String src = readScript(name);
        if (src == null) return List.of(name + ": no such script file");
        List<String> errs = Parser.load(name, src);
        registerScriptCommands();
        Bus.fire("load", name, c -> {});
        lastErrors = new ArrayList<>(lastErrors);
        lastErrors.removeIf(e -> e.startsWith(name + ","));
        lastErrors.addAll(errs);
        return errs;
    }

    /** Runs one script's unload event, clears its boss bars, then removes what it registered. */
    static int unloadOne(String name) {
        Bus.fire("unload", name, c -> {});
        SkBeeExtra.resetScript(name);
        return Bus.removeScript(name);
    }

    private static final com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> ALL_FILES =
            (ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(scriptFiles(), b);
    private static final com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> LOADED_FILES =
            (ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(Bus.scripts(), b);
    private static final com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> ENABLED_FILES =
            (ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(scriptFiles().stream().filter(f -> !isDisabled(f)).toList(), b);
    private static final com.mojang.brigadier.suggestion.SuggestionProvider<CommandSourceStack> DISABLED_FILES =
            (ctx, b) -> net.minecraft.commands.SharedSuggestionProvider.suggest(scriptFiles().stream().filter(SkMod::isDisabled).map(SkMod::enabledName).toList(), b);

    private static void say(CommandContext<CommandSourceStack> ctx, String msg) { ctx.getSource().sendSuccess(() -> Component.literal(msg), false); }
    private static String file(CommandContext<CommandSourceStack> ctx) { return StringArgumentType.getString(ctx, "file"); }

    private static int report(CommandContext<CommandSourceStack> ctx, String what, List<String> errs) {
        if (errs.isEmpty()) say(ctx, what + " OK.");
        else {
            String label = what.replaceFirst("^(Reloaded|Loaded|Enabled) ", "");
            say(ctx, "There are " + errs.size() + " error(s) in " + label + ":");
            for (String e : errs) say(ctx, "  " + e);
            say(ctx, "Total errors: " + errs.size());
        }
        return errs.isEmpty() ? 1 : 0;
    }
    private static String resolveScriptName(String raw) {
        String f = raw.trim().replace('\\', '/');
        if (f.startsWith("/")) f = f.substring(1);
        if (scriptFiles().contains(f)) return f;
        if (!f.endsWith(".sk") && scriptFiles().contains(f + ".sk")) return f + ".sk";
        return f;
    }
    private static int info(CommandContext<CommandSourceStack> ctx, String script) {
        say(ctx, "SkFabric " + version() + " | scripts folder: " + scriptsDir);
        say(ctx, "Loaded scripts: " + Bus.scripts().size() + " | HeavySK packages: " + PACKAGE_SCRIPTS.keySet().stream().map(k -> k.substring(0, k.indexOf("!/"))).distinct().count() + " | autosave every " + Config.autosaveSeconds + "s");
        if (script != null) {
            boolean file = scriptFiles().contains(script);
            say(ctx, "Script " + script + ": " + (!file ? "missing" : isDisabled(script) ? "disabled" : Bus.scripts().contains(script) ? "loaded" : "not loaded"));
            Map<String, String> meta = Bus.META.get(script);
            if (meta != null && !meta.isEmpty()) say(ctx, "  metadata: " + meta);
            for (String e : lastErrors) if (e.startsWith(script + ",")) say(ctx, "  error: " + e);
        } else for (var e : Bus.META.entrySet()) say(ctx, "  " + e.getKey() + " " + e.getValue());
        return 1;
    }

    // ------------------------------------------------------------------ /skript
    static void registerAdmin(CommandDispatcher<CommandSourceStack> d) {
        var admin = Commands.literal("skript")
                .requires(src -> !(src.getEntity() instanceof ServerPlayer p) || Mc.isOp(p))
                .then(Commands.literal("help").executes(ctx -> {
                    say(ctx, "SkFabric commands: /skript reload [file], load <file>, unload <file>, enable <file>, disable <file>");
                    say(ctx, "  list, errors, info [file], packages, addons, docs, config, version, save, stats, timings [reset], debug [profiling <on|off>]");
                    say(ctx, "Alias: /sk works the same as /skript. Config: " + configFile + " | Scripts: " + scriptsDir);
                    return 1;
                }))
                .then(Commands.literal("config").executes(ctx -> {
                    say(ctx, "Config file: " + configFile);
                    for (var e : Config.snapshot().entrySet()) say(ctx, "  " + e.getKey() + "=" + e.getValue());
                    return 1;
                }))
                .then(Commands.literal("reload").executes(ctx -> {
                    List<String> errs = reload(ctx.getSource());
                    if (errs.isEmpty()) say(ctx, "Scripts reloaded.");
                    else {
                        say(ctx, "There are " + errs.size() + " error(s) in loaded scripts:");
                        for (String e : errs) say(ctx, "  " + e);
                        say(ctx, "Total errors: " + errs.size());
                    }
                    return 1;
                }).then(Commands.argument("file", StringArgumentType.greedyString()).suggests(ENABLED_FILES).executes(ctx -> {
                    String f = resolveScriptName(file(ctx));
                    if (isDisabled(f) || !scriptFiles().contains(f)) { say(ctx, "No enabled script '" + f + "'."); return 0; }
                    return report(ctx, "Reloaded " + f, loadOne(f));
                })))
                .then(Commands.literal("load").then(Commands.argument("file", StringArgumentType.greedyString()).suggests(ENABLED_FILES).executes(ctx -> {
                    String f = resolveScriptName(file(ctx));
                    if (isDisabled(f) || !scriptFiles().contains(f)) { say(ctx, "No enabled script '" + f + "'."); return 0; }
                    return report(ctx, "Loaded " + f, loadOne(f));
                })))
                .then(Commands.literal("unload").then(Commands.argument("file", StringArgumentType.greedyString()).suggests(LOADED_FILES).executes(ctx -> {
                    String f = resolveScriptName(file(ctx));
                    if (!Bus.scripts().contains(f)) { say(ctx, "'" + f + "' isn't loaded."); return 0; }
                    int n = unloadOne(f);
                    say(ctx, "Unloaded " + f + " (" + n + " triggers/commands/functions removed). Use /sk load to bring it back.");
                    return 1;
                })))
                .then(Commands.literal("disable").then(Commands.argument("file", StringArgumentType.greedyString()).suggests(ENABLED_FILES).executes(ctx -> {
                    String f = resolveScriptName(file(ctx));
                    Path from = scriptsDir.resolve(f).normalize();
                    if (isDisabled(f) || !from.startsWith(scriptsDir) || !Files.isRegularFile(from)) { say(ctx, "No enabled script '" + f + "'."); return 0; }
                    try { unloadOne(f); Files.move(from, scriptsDir.resolve(disabledName(f))); }
                    catch (IOException e) { say(ctx, "Couldn't rename " + f + ": " + e.getMessage()); return 0; }
                    say(ctx, "Disabled " + f + " (renamed to " + disabledName(f) + ").");
                    return 1;
                })))
                .then(Commands.literal("enable").then(Commands.argument("file", StringArgumentType.greedyString()).suggests(DISABLED_FILES).executes(ctx -> {
                    String f = enabledName(file(ctx).trim().replace((char) 92, '/').replaceFirst("^/", ""));
                    if (!f.endsWith(".sk") && scriptFiles().contains(disabledName(f) + ".sk")) f += ".sk";
                    Path from = scriptsDir.resolve(disabledName(f)).normalize(), to = scriptsDir.resolve(f).normalize();
                    if (!from.startsWith(scriptsDir) || !to.startsWith(scriptsDir) || !Files.isRegularFile(from)) { say(ctx, "No disabled script '" + f + "'."); return 0; }
                    try { Files.move(from, to); } catch (IOException e) { say(ctx, "Couldn't rename: " + e.getMessage()); return 0; }
                    return report(ctx, "Enabled " + f, loadOne(f));
                })))
                .then(Commands.literal("addons").executes(ctx -> {
                    var ids = dev.skfabric.api.SkFabricAPI.addons();
                    say(ctx, "SkFabric API level " + dev.skfabric.api.SkFabricAPI.API_LEVEL + " (" + dev.skfabric.api.SkFabricAPI.API_VERSION + ")");
                    if (ids.isEmpty()) say(ctx, "No addons loaded.");
                    for (String id : ids) say(ctx, "  " + id + ": " + dev.skfabric.api.SkFabricAPI.registrationCount(id) + " registrations");
                    var fns = JavaFunctions.names();
                    if (!fns.isEmpty()) say(ctx, "Java functions: " + String.join(", ", fns));
                    return ids.size();
                }))
                .then(Commands.literal("docs").executes(ctx -> {
                    Path out = scriptsDir.getParent().resolve("docs").resolve("addon-syntax.md");
                    try { Files.createDirectories(out.getParent()); Files.writeString(out, dev.skfabric.api.SkFabricAPI.docsMarkdown()); }
                    catch (IOException e) { say(ctx, "Couldn't write " + out + ": " + e.getMessage()); return 0; }
                    say(ctx, "Wrote addon syntax reference to " + out);
                    return 1;
                }))
                .then(Commands.literal("errors").executes(ctx -> {
                    if (lastErrors.isEmpty()) say(ctx, "No script errors.");
                    else say(ctx, "Total script errors: " + lastErrors.size());
                    for (String e : lastErrors) say(ctx, e);
                    return lastErrors.size();
                }))
                .then(Commands.literal("list").executes(ctx -> {
                    List<String> files = scriptFiles(); var loaded = Bus.scripts();
                    if (files.isEmpty()) say(ctx, "No scripts in " + scriptsDir);
                    for (String f : files) say(ctx, (isDisabled(f) ? "[disabled] " : loaded.contains(f) ? "[loaded]   " : "[not loaded] ") + f);
                    return files.size();
                }))
                .then(Commands.literal("info").executes(ctx -> info(ctx, null))
                        .then(Commands.argument("file", StringArgumentType.greedyString()).suggests(ALL_FILES)
                                .executes(ctx -> info(ctx, resolveScriptName(file(ctx))))))
                .then(Commands.literal("packages").executes(ctx -> {
                    Set<String> packages = new TreeSet<>();
                    for (String name : PACKAGE_SCRIPTS.keySet()) packages.add(name.substring(0, name.indexOf("!/")));
                    if (packages.isEmpty()) say(ctx, "No HeavySK packages loaded.");
                    for (String name : packages) say(ctx, name + " (" + PACKAGE_SCRIPTS.keySet().stream().filter(k -> k.startsWith(name + "!/")).count() + " script(s))");
                    return packages.size();
                }))
                .then(Commands.literal("version").executes(ctx -> { say(ctx, "SkFabric " + version() + " for Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().name()); return 1; }))
                .then(Commands.literal("save").executes(ctx -> { save(); say(ctx, "Variables saved to " + varsFile.getFileName() + "."); return 1; }))
                .then(Commands.literal("stats").executes(ctx -> {
                    int[] n = Syntax.counts();
                    say(ctx, "Syntax: " + n[0] + " events, " + n[1] + " effects, " + n[2] + " conditions, " + n[3] + " expressions.");
                    say(ctx, "Loaded: " + Bus.triggerCount() + " triggers, " + Bus.COMMANDS.size() + " command labels, " + Bus.FUNCS.size() + " functions, " + Sched.pending() + " pending waits.");
                    say(ctx, "Safety: " + Prof.totalAborts() + " script run(s) aborted by limits since the last timings reset.");
                    return 1;
                }))
                .then(Commands.literal("timings")
                        .executes(ctx -> { for (String l : Prof.report()) say(ctx, l); return 1; })
                        .then(Commands.literal("reset").executes(ctx -> { Prof.reset(); say(ctx, "Timings reset."); return 1; })))
                .then(Commands.literal("debug").executes(ctx -> {
                    say(ctx, "Limits: " + Limits.maxSteps + " statements / " + Limits.maxMillis + " ms per run, call depth " + Limits.maxCallDepth + ", pending tasks " + Sched.pending() + "/" + Limits.maxPendingTasks);
                    say(ctx, "Spawns/tick " + Limits.maxSpawnsPerTick + ", particles/tick " + Limits.maxParticlesPerTick + ", profiling " + (Prof.enabled ? "on" : "off") + ", reload generation " + Bus.generation);
                    return 1;
                }).then(Commands.literal("profiling").then(Commands.argument("on", com.mojang.brigadier.arguments.BoolArgumentType.bool()).executes(ctx -> {
                    Prof.enabled = com.mojang.brigadier.arguments.BoolArgumentType.getBool(ctx, "on");
                    say(ctx, "Profiling " + (Prof.enabled ? "enabled" : "disabled") + "."); return 1;
                }))));
        d.register(admin);
        d.register(Commands.literal("sk").redirect(admin.build()));
    }

    static String version() {
        return FabricLoader.getInstance().getModContainer("skfabric").map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("dev");
    }
}
