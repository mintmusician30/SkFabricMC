package dev.skfabric.mc;

import dev.skfabric.engine.*;
import dev.skfabric.mc.Mc.*;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.Container;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;

import static dev.skfabric.engine.Syntax.*;

/** Source-derived Pumpkin syntax: 100 effects, 50 conditions, 50 event patterns. */
public final class PumpkinMinecraftSyntax {
    private PumpkinMinecraftSyntax() {}
    private record E(int group, String pattern) {}
    private record C(int group, String pattern) {}
    private record V(String event, String pattern) {}

    private static final E[] EFFECTS = {
        new E(0, "cancel [the] event"),
        new E(0, "uncancel [the] event"),
        new E(5, "make %players% see %locations% as %itemtype/blockdata%"),
        new E(5, "make %players% see %locations% as [the|its|their] (original|normal|actual) [block[s]]"),
        new E(6, "(cancel|interrupt) [the] us[ag]e of %livingentities%'[s] [active|current] item"),
        new E(7, "(push|thrust|pull) %entities% [along] %direction% [(at|with) [a[n]] (speed|velocity|force) [of] %-number%]"),
        new E(7, "(push|thrust|pull) %entities% (towards|away:away from) %location% [(at|with) [a[n]] (speed|velocity|force) [of] %-number%]"),
        new E(14, "save [[the] world[s]] %worlds%"),
        new E(20, "continue [this loop|[the] [current] loop]"),
        new E(20, "continue [the] <"),
        new E(20, ">(st|nd|rd|th) loop"),
        new E(23, "equip [%livingentities%] with %itemtypes%"),
        new E(23, "make %livingentities% wear %itemtypes%"),
        new E(23, "unequip %itemtypes% [from %livingentities%]"),
        new E(23, "unequip %livingentities%'[s] (armo[u]r|equipment)"),
        new E(26, "(ignite|set fire to) %entities% [for %-timespan%]"),
        new E(26, "(set|light) %entities% on fire [for %-timespan%]"),
        new E(27, "make [the] egg [:not] hatch"),
        new E(29, "break %blocks% [naturally] [using %-itemtype%]"),
        new E(33, "force %players% to [(start|1¦stop)] fly[ing]"),
        new E(33, "make %players% (start|1¦stop) flying"),
        new E(33, "make %players% fly"),
        new E(35, "return %objects%"),
        new E(38, "(allow|enable) (fly|flight) (for|to) %players%"),
        new E(38, "(disallow|disable) (fly|flight) (for|to) %players%"),
        new E(40, "[(create|make)] [a[n]] explosion (of|with) (force|strength|power) %number% [%directions% %locations%] [(1¦with fire)]"),
        new E(40, "[(create|make)] [a[n]] safe explosion (of|with) (force|strength|power) %number% [%directions% %locations%]"),
        new E(40, "[(create|make)] [a[n]] fake explosion [%directions% %locations%]"),
        new E(40, "[(create|make)] [a[n]] explosion[ ]effect [%directions% %locations%]"),
        new E(41, "make %livingentities% swing [their] [main] hand"),
        new E(41, "make %livingentities% swing [their] off[ ]hand"),
        new E(44, "(make|let|force) %entities% [to] (ride|mount) [(in|on)] %entity/entitydata%"),
        new E(44, "(make|let|force) %entities% [to] (dismount|(dismount|leave) (from|of|) (any|the[ir]|his|her|) vehicle[s])"),
        new E(44, "(eject|dismount) (any|the|) passenger[s] (of|from) %entities%"),
        new E(49, "replace [(all|every)|first:[the] first] %strings% in %strings% with %string% [case:with case sensitivity]"),
        new E(49, "replace [(all|every)|first:[the] first] %strings% with %string% in %strings% [case:with case sensitivity]"),
        new E(49, "(replace [with|using] regex|regex replace) %strings% in %strings% with %string%"),
        new E(49, "(replace [with|using] regex|regex replace) %strings% with %string% in %strings%"),
        new E(49, "replace [all|every] %itemtypes% in %inventories% with %itemtype%"),
        new E(49, "replace [all|every] %itemtypes% with %itemtype% in %inventories%"),
        new E(50, "(cancel|clear|delete) [the] drops [of (items:items|xp:[e]xp[erience][s])]"),
        new E(50, "(cancel|clear|delete) [the] (items:item|xp:[e]xp[erience]) drops"),
        new E(55, "sort %~objects% [in (:descending|ascending) order] [(by|based on) <.+>]"),
        new E(56, "drop %itemtypes/experiences% [%directions% %locations%] [(1¦without velocity)]"),
        new E(60, "make %players% (say|send [the] message[s]) %strings%"),
        new E(60, "force %players% to (say|send [the] message[s]) %strings%"),
        new E(63, "(exit|stop) [trigger]"),
        new E(63, "(exit|stop) [1|a[n]|the|this] (section|1:loop|2:conditional)"),
        new E(63, "(exit|stop) <"),
        new E(63, "> (section|1:loop|2:conditional)s"),
        new E(63, "(exit|stop) all (section|1:loop|2:conditional)s"),
        new E(65, "(apply knockback to|knock[back]) %livingentities% [%direction%] [with (strength|force) %-number%]"),
        new E(66, "detonate %entities%"),
        new E(67, "make %entities% [un:(un|not |non[-| ])](charged|powered)"),
        new E(67, "[:un](charge|power) %entities%"),
        new E(68, "make %livingentities% (invisible|not visible)"),
        new E(68, "make %livingentities% (visible|not invisible)"),
        new E(74, "feed [the] %players% [by %-number% [beef[s]]]"),
        new E(75, "stop (all:all sound[s]|sound[s] %-strings%) [(in [the]|from) %-soundcategory%] [(from playing to|for) %players%]"),
        new E(75, "stop playing sound[s] %strings% [(in [the]|from) %-soundcategory%] [(to|for) %players%]"),
        new E(77, "make %players% (start sprinting|sprint)"),
        new E(77, "force %players% to (start sprinting|sprint)"),
        new E(77, "make %players% (stop sprinting|not sprint)"),
        new E(77, "force %players% to (stop sprinting|not sprint)"),
        new E(80, "hide %entities% [(from|for) %-players%]"),
        new E(80, "reveal %entities% [(to|for|from) %-players%]"),
        new E(81, "silence %entities%"),
        new E(81, "unsilence %entities%"),
        new E(81, "make %entities% silent"),
        new E(81, "make %entities% not silent"),
        new E(83, "copy %~objects% [in]to %~objects%"),
        new E(85, "make %livingentities% (start sleeping|[go to] sleep) [%-direction% %-location%]"),
        new E(85, "force %livingentities% to (start sleeping|[go to] sleep) [%-direction% %-location%]"),
        new E(85, "make %players% (start sleeping|[go to] sleep) %direction% %location% (force:with force)"),
        new E(85, "force %players% to (start sleeping|[go to] sleep) %direction% %location% (force:with force)"),
        new E(85, "make %livingentities% (stop sleeping|wake up)"),
        new E(85, "force %livingentities% to (stop sleeping|wake up)"),
        new E(85, "make %players% (stop sleeping|wake up) (spawn:without spawn [location] update)"),
        new E(85, "force %players% to (stop sleeping|wake up) (spawn:without spawn [location] update)"),
        new E(86, "instantly explode [creeper[s]] %livingentities%"),
        new E(86, "explode [creeper[s]] %livingentities% instantly"),
        new E(86, "ignite creeper[s] %livingentities%"),
        new E(86, "start (ignition|explosion) [process] of [creeper[s]] %livingentities%"),
        new E(86, "stop (ignition|explosion) [process] of [creeper[s]] %livingentities%"),
        new E(89, "(create|strike) lightning(1¦[ ]effect|) %directions% %locations%"),
        new E(92, "allow %livingentities% to pick([ ]up items| items up)"),
        new E(92, "(forbid|disallow) %livingentities% (from|to) pick([ing | ]up items|[ing] items up)"),
        new E(93, "make %livingentities% attack %entities%"),
        new E(93, "force %livingentities% to attack %entities%"),
        new E(93, "make %livingentities% damage %entities% by %number% [heart[s]]"),
        new E(93, "force %livingentities% to damage %entities% by %number% [heart[s]]"),
        new E(96, "make %entities% (invulnerable|invincible)"),
        new E(96, "make %entities% (not (invulnerable|invincible)|vulnerable|vincible)"),
        new E(98, "[de[-]]op %offlineplayers%"),
        new E(59, "(:show|hide) [the] (custom|display)[ ]name of %entities%"),
        new E(59, "(:show|hide) %entities%'[s] (custom|display)[ ]name"),
        new E(62, "(open|:close) [the] lid[s] (of|for) %blocks%"),
        new E(62, "(open|:close) %blocks%'[s] lid[s]"),
        new E(43, "apply [%-number%] bone[ ]meal[s] [to %blocks%]"),
        new E(17, "make %livingentities% (start dancing|dance) [%-direction% %-location%] [timespan:for %-timespan%]"),
        new E(22, "[:un](tame|domesticate) %entities%"),
    };
    private static final C[] CONDITIONS = {
        new C(117, "%commandsenders% (has|have) [the] permission[s] %strings%"),
        new C(117, "%commandsenders% (doesn't|does not|do not|don't) have [the] permission[s] %strings%"),
        new C(120, "%inventories% (has|have) %itemtypes% [in [(the[ir]|his|her|its)] inventory]"),
        new C(120, "%inventories% (doesn't|does not|do not|don't) have %itemtypes% [in [(the[ir]|his|her|its)] inventory]"),
        new C(120, "%inventories/strings/objects% contain[(1¦s)] %itemtypes/strings/objects%"),
        new C(120, "%inventories/strings/objects% (doesn't|does not|do not|don't) contain %itemtypes/strings/objects%"),
        new C(121, "%dates% (is|are)[negated:(n't| not)] in the (past|:future)"),
        new C(121, "%dates% ha(s|ve)[negated:(n't| not)] passed"),
        new C(123, "[the] server (is|not:(isn't|is not)) (in white[ ]list mode|white[ ]listed)"),
        new C(123, "%offlineplayers% (is|are|not:(isn't|is not|aren't|are not)) white[ ]listed"),
        new C(123, "[the] server white[ ]list (is|not:(isn't|is not)) enforced"),
        new C(124, "%strings% (1¦match[es]|2¦do[es](n't| not) match) %strings%"),
        new C(124, "%strings% (1¦partially match[es]|2¦do[es](n't| not) partially match) %strings%"),
        new C(125, "%locations% (is|are) within %location% and %location%"),
        new C(125, "%locations% (isn't|is not|aren't|are not) within %location% and %location%"),
        new C(125, "%locations% (is|are) (within|in[side [of]]) %entities/chunks/worlds/worldborders/blocks%"),
        new C(125, "%locations% (isn't|is not|aren't|are not) (within|in[side [of]]) %entities/chunks/worlds/worldborders/blocks%"),
        new C(128, "%numbers% (is|are) evenly divisible by %number% [with [a[n]] tolerance [of] %-number%]"),
        new C(128, "%numbers% (isn't|is not|aren't|are not) evenly divisible by %number% [with [a[n]] tolerance [of] %-number%]"),
        new C(128, "%numbers% can be evenly divided by %number% [with [a[n]] tolerance [of] %-number%]"),
        new C(128, "%numbers% (can't|can[ ]not) be evenly divided by %number% [with [a[n]] tolerance [of] %-number%]"),
        new C(130, "chance of %number%(1:\\%|) [fail:(fails|failed)]"),
        new C(135, "%~objects% (exist[s]|(is|are) set)"),
        new C(135, "%~objects% (do[es](n't| not) exist|(is|are)(n't| not) set)"),
        new C(136, "%blocks% (is|are) redstone powered"),
        new C(136, "%blocks% (is|are) indirectly redstone powered"),
        new C(136, "%blocks% (is|are)(n't| not) redstone powered"),
        new C(136, "%blocks% (is|are)(n't| not) indirectly redstone powered"),
        new C(141, "[%livingentities%] ha(s|ve) %itemtypes% in [main] hand"),
        new C(141, "[%livingentities%] (is|are) holding %itemtypes% [in main hand]"),
        new C(141, "[%livingentities%] ha(s|ve) %itemtypes% in off[(-| )]hand"),
        new C(141, "[%livingentities%] (is|are) holding %itemtypes% in off[(-| )]hand"),
        new C(141, "[%livingentities%] (ha(s|ve) not|do[es]n't have) %itemtypes% in [main] hand"),
        new C(141, "[%livingentities%] (is not|isn't) holding %itemtypes% [in main hand]"),
        new C(141, "[%livingentities%] (ha(s|ve) not|do[es]n't have) %itemtypes% in off[(-| )]hand"),
        new C(141, "[%livingentities%] (is not|isn't) holding %itemtypes% in off[(-| )]hand"),
        new C(142, "%entities%'[s] custom name[s] (is|are) visible"),
        new C(142, "%entities%'[s] custom name[s] (isn't|is not|are not|aren't) visible"),
        new C(142, "custom name of %entities% (is|are) visible"),
        new C(142, "custom name of %entities% (isn't|is not|are not|aren't) visible"),
        new C(143, "%strings% (start|1¦end)[s] with %strings%"),
        new C(143, "%strings% (doesn't|does not|do not|don't) (start|1¦end) with %strings%"),
        new C(145, "[the] damage (was|is|has)(0¦|1¦n('|o)t) [been] (caused|done|made) by %damagecause%"),
        new C(147, "script[s] [%-strings%] (is|are) loaded"),
        new C(147, "script[s] [%-strings%] (isn't|is not|aren't|are not) loaded"),
        new C(150, "%players% (has|have) [([a[n]] item|a[n])] cooldown (on|for) %itemtypes%"),
        new C(153, "plugin[s] %strings% (is|are) enabled"),
        new C(153, "plugin[s] %strings% (is|are) disabled"),
        new C(154, "%date% (was|were)( more|(n't| not) less) than %timespan% [ago]"),
        new C(154, "%date% (was|were)((n't| not) more| less) than %timespan% [ago]"),
    };
    private static final V[] EVENTS = {
        new V("load", "[:async] [script] (load|init|enable)"),
        new V("unload", "[:async] [script] (unload|stop|disable)"),
        new V("move", "%entitydata% (move|walk|step|rotate:(turn[ing] around|rotate))"),
        new V("move", "%entitydata% (move|walk|step) or (turn[ing] around|rotate)"),
        new V("move", "%entitydata% (turn[ing] around|rotate) or (move|walk|step)"),
        new V("xp change", "[player] level (change|1¦up|-1¦down)"),
        new V("target", "attack attempt"),
        new V("break", "[block] (break[ing]|1¦min(e|ing)) [[of] %-itemtypes/blockdatas%]"),
        new V("xp change", "[player] (level progress|[e]xp|experience) (change|update|:increase|:decrease)"),
        new V("first join", "first (join|login)"),
        new V("sign change", "book sign[ing]"),
        new V("fluid flow", "[block] flow[ing]"),
        new V("fluid flow", "block mov(e|ing)"),
        new V("block physics", "[block] physics"),
        new V("redstone", "redstone [current] [chang(e|ing)]"),
        new V("chunk load", "chunk load[ing]"),
        new V("chunk unload", "chunk unload[ing]"),
        new V("combust", "combust[ing]"),
        new V("explosion", "explo(d(e|ing)|sion)"),
        new V("world change", "portal enter[ing]"),
        new V("world change", "entering [a[n]] portal"),
        new V("tame", "[entity] tam(e|ing)"),
        new V("food change", "(food|hunger) (level|met(er|re)|bar) chang(e|ing)"),
        new V("leaves decay", "leaves decay[ing]"),
        new V("bed enter", "bed enter[ing]"),
        new V("bed enter", "[player] enter[ing] [a[n]] bed"),
        new V("bed leave", "bed leav(e|ing)"),
        new V("bed leave", "[player] leav(e|ing) [a[n]] bed"),
        new V("join", "[player] (login|logging in|join[ing])"),
        new V("join", "[player] connect[ing]"),
        new V("kick", "[player] (kick|being kicked)"),
        new V("quit", "(quit[ting]|disconnect[ing]|log[ ]out|logging out|leav(e|ing))"),
        new V("respawn", "[player] respawn[ing]"),
        new V("toggle sneak", "[player] toggl(e|ing) sneak"),
        new V("toggle sneak", "[player] sneak toggl(e|ing)"),
        new V("toggle sprint", "[player] toggl(e|ing) sprint"),
        new V("toggle sprint", "[player] sprint toggl(e|ing)"),
        new V("shoot", "[projectile] (shoot|launch)"),
        new V("vehicle enter", "enter[ing] [a[n]] vehicle"),
        new V("vehicle exit", "exit[ing] [a[n]] vehicle"),
        new V("inventory open", "inventory open[ed]"),
        new V("inventory close", "inventory clos(ing|e[d])"),
        new V("world change", "[player] world chang(ing|e[d])"),
        new V("swap hands", "swap[ping of] [(hand|held)] item[s]"),
        new V("server list ping", "server [list] ping"),
        new V("item mend", "item mend[ing]"),
        new V("inventory drag", "inventory drag[ging]"),
        new V("inventory item move", "inventory item (move|transport)"),
        new V("inventory item move", "inventory (mov(e|ing)|transport[ing]) [a[n]] item"),
        new V("target", "[entity] target"),
    };

    public static void register() {
        for (E e : EFFECTS) effectDetailed(e.pattern(), (c, a, source) -> runEffect(e.group(), c, a, source));
        for (C e : CONDITIONS) condDetailed(e.pattern(), (c, a, source) -> testCondition(e.group(), c, a, source));
        for (V e : EVENTS) event(e.event(), e.pattern(), a -> eventFilter(e.event(), a));
    }

    private static void runEffect(int group, Ctx c, Expr[] a, String source) {
        String s = source.toLowerCase(Locale.ROOT);
        switch (group) {
            case 0 -> c.cancelled = !s.startsWith("uncancel");
            case 5 -> {
                List<ServerPlayer> viewers = Mc.players(a[0], c);
                for (Object raw : a[1].all(c)) {
                    Loc loc = Mc.locOf(raw); if (loc == null) continue;
                    Blk block = new Blk(loc.level(), loc.pos());
                    for (ServerPlayer p : viewers) {
                        BlockState state = s.contains("original") || s.contains("normal") || s.contains("actual")
                                ? block.state() : McEffects.blockState(a[2].one(c));
                        p.connection.send(new ClientboundBlockUpdatePacket(block.pos(), state));
                    }
                }
            }
            case 6 -> { c.cancelled = true; }
            case 7 -> {
                List<Entity> entities = Mc.entities(a[0], c);
                double strength = Mc.num(a[2], c, 1);
                Object direction = a[1] == null ? null : a[1].one(c);
                for (Entity e : entities) {
                    Vec3 v;
                    if (direction instanceof Loc target) {
                        Vec3 delta = new Vec3(target.x() - e.getX(), target.y() - e.getY(), target.z() - e.getZ());
                        v = delta.lengthSqr() == 0 ? Vec3.ZERO : delta.normalize();
                    } else v = vector(direction, e);
                    if (s.contains("pull") || s.contains("away")) v = v.scale(-1);
                    e.setDeltaMovement(e.getDeltaMovement().add(v.scale(strength))); e.needsSync = true; e.syncVelocity = true;
                }
            }
            case 14 -> {
                for (Object w : a[0].all(c)) if (w instanceof ServerLevel level) level.save(null, true, false);
            }
            case 17 -> {
                for (Entity e : Mc.entities(a[0], c)) {
                    Object result = Mc.tryInvoke(e, "setDancing", true);
                    if (result == null && !e.getClass().getSimpleName().toLowerCase(Locale.ROOT).contains("piglin"))
                        throw new SkriptException("Dancing is only supported by Piglin entities");
                }
            }
            case 20 -> c.cont = true;
            case 22 -> {
                boolean tame = !s.contains("un") && !s.contains("untame");
                for (Entity e : Mc.entities(a[0], c)) if (e instanceof TamableAnimal t) Mc.invoke(t, "setTame", tame, true);
            }
            case 23 -> {
                if (s.startsWith("unequip")) {
                    Expr target = s.contains("armo") || s.contains("equipment") ? a[0]
                            : (a.length > 1 && a[1] != null ? a[1] : Expr.constant(c.get("player")));
                    for (Entity e : Mc.entities(target, c)) if (e instanceof LivingEntity l) {
                        EquipmentSlot[] slots = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET, EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND};
                        for (EquipmentSlot slot : slots) {
                            if (a.length > 0 && a[0] != null && !s.contains("armo") && !s.contains("equipment")) {
                                if (Mc.itemMatches(l.getItemBySlot(slot), a[0].all(c))) l.setItemSlot(slot, ItemStack.EMPTY);
                            } else l.setItemSlot(slot, ItemStack.EMPTY);
                        }
                    }
                } else {
                    Expr targets = a[0] == null ? Expr.constant(c.get("player")) : a[0];
                    ItemStack stack = Mc.stackOf(a[1].one(c));
                    for (Entity e : Mc.entities(targets, c)) if (e instanceof LivingEntity l && !stack.isEmpty())
                        l.setItemSlot(l.getEquipmentSlotForItem(stack), stack.copy());
                }
            }
            case 26 -> {
                float seconds = a.length > 1 && a[1] != null ? Mc.ticksOf(a[1].one(c), 0) / 20f : 5f;
                for (Entity e : Mc.entities(a[0], c)) Mc.invoke(e, "igniteForSeconds", seconds);
            }
            case 27 -> {
                if (!(c.get("projectile") instanceof net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEgg))
                    throw new SkriptException("'make egg hatch' can only be used in an egg projectile-hit event");
                if (s.contains("not")) c.cancelled = true;
            }
            case 28 -> {
                for (Entity e : Mc.entities(a[0], c)) Mc.invoke(e, "setLeftHanded", s.contains("left"));
            }
            case 29 -> {
                for (Object o : a[0].all(c)) if (o instanceof Blk b) {
                    if (a.length > 1 && a[1] != null) {
                        BlockState state = b.state();
                        Block.dropResources(state, b.level(), b.pos(), b.level().getBlockEntity(b.pos()), null, Mc.stackOf(a[1].one(c)));
                        b.level().removeBlock(b.pos(), false);
                    } else b.level().destroyBlock(b.pos(), true);
                }
            }
            case 33, 38 -> {
                boolean enable = !(s.contains("stop") || s.contains("disable") || s.contains("disallow"));
                for (ServerPlayer p : Mc.players(a[a.length - 1], c)) {
                    p.getAbilities().mayfly = enable;
                    if (!enable) p.getAbilities().flying = false;
                    p.onUpdateAbilities();
                }
            }
            case 35 -> { c.ret = a[0].all(c); c.stopped = true; }
            case 40 -> {
                double power = s.contains("fake") || s.contains("effect") ? 0 : (a.length > 0 ? Mc.num(a[0], c, 0) : 0);
                Loc loc = lastLocation(a, c);
                if (loc == null) loc = Mc.locOf(c.get("location"));
                if (loc == null) loc = Mc.locOf(c.get("event-location"));
                if (loc == null) loc = Mc.locOf(c.get("player"));
                if (loc == null) throw new SkriptException("Explosion requires a location");
                boolean safe = s.contains("safe") || s.contains("fake");
                boolean fire = s.contains("with fire");
                loc.level().explode(null, loc.x(), loc.y(), loc.z(), (float) Math.max(0, Math.min(32, power)), fire,
                        safe ? Level.ExplosionInteraction.NONE : Level.ExplosionInteraction.TNT);
            }
            case 41 -> {
                InteractionHand hand = s.contains("off") ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
                for (Entity e : Mc.entities(a[0], c)) if (e instanceof LivingEntity l) l.swing(hand, l.getItemInHand(hand).getOrDefault(net.minecraft.core.component.DataComponents.INTERACT_ANIMATION, net.minecraft.world.item.component.SwingAnimation.DEFAULT), true);
            }
            case 43 -> {
                Expr target = a.length > 1 && a[1] != null ? a[1] : (a.length > 0 ? a[0] : null);
                if (target == null) throw new SkriptException("Apply bonemeal needs a block");
                for (Object o : target.all(c)) if (o instanceof Blk b)
                    BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL), b.level(), b.pos());
            }
            case 44 -> {
                if (s.contains("eject") || s.contains("passenger")) {
                    for (Entity vehicle : Mc.entities(a[0], c)) for (Entity passenger : new ArrayList<>(vehicle.getPassengers())) passenger.stopRiding();
                } else if (s.contains("dismount") || s.contains("leave")) {
                    for (Entity e : Mc.entities(a[0], c)) e.stopRiding();
                } else {
                    Entity vehicle = (Entity) a[1].one(c);
                    for (Entity e : Mc.entities(a[0], c)) { if (vehicle == null || e == vehicle || e.isPassenger()) continue; boolean cycle = false; for (Entity v = vehicle; v != null; v = v.getVehicle()) if (v == e) { cycle = true; break; } if (!cycle) try { e.startRiding(vehicle); } catch (RuntimeException ignored) { } }
                }
            }
            case 49 -> replaceEffect(c, a, s);
            case 50 -> {
                c.set("drops", List.of()); c.set("item-drops", List.of()); c.set("xp-drops", List.of());
            }
            case 55 -> {
                if (!a[0].changeable()) throw new SkriptException("Sort requires a changeable variable/list");
                List<Object> values = new ArrayList<>(a[0].all(c));
                values.sort((x,y) -> { Integer n = Types.compare(x,y); return n != null ? n : Types.str(x).compareToIgnoreCase(Types.str(y)); });
                if (s.contains("descending")) Collections.reverse(values);
                a[0].change(c, Expr.Mode.SET, values);
            }
            case 56 -> {
                Loc loc = lastLocation(a, c); if (loc == null) loc = Mc.locOf(c.get("player"));
                if (loc == null) throw new SkriptException("Drop requires a location or player context");
                for (Object o : a[0].all(c)) {
                    if (o instanceof Number xp) {
                        int amount = Math.max(0, Math.min(1_000_000, xp.intValue()));
                        if (amount > 0) ExperienceOrb.award(loc.level(), new Vec3(loc.x(), loc.y(), loc.z()), amount);
                    } else {
                        ItemStack stack = Mc.stackOf(o); if (!stack.isEmpty()) McEffects.drop(loc, stack, !s.contains("without velocity"));
                    }
                }
            }
            case 60 -> {
                String message = String.join(" ", a[1].all(c).stream().map(Types::str).toList());
                // This effect targets the selected players; broadcasting here leaked a private
                // targeted message to every online player and duplicated the sender's name.
                for (ServerPlayer p : Mc.players(a[0], c)) p.sendSystemMessage(Mc.text(message));
            }
            case 63 -> { c.stopped = true; c.exit = s.contains("all") ? Integer.MAX_VALUE : 1; }
            case 65 -> {
                double strength = Mc.num(a[2], c, 1); Object d = a[1] == null ? null : a[1].one(c);
                for (Entity e : Mc.entities(a[0], c)) { Vec3 v = vector(d, e); e.setDeltaMovement(e.getDeltaMovement().add(v.scale(strength))); e.needsSync = true; e.syncVelocity = true; }
            }
            case 66 -> {
                for (Entity e : Mc.entities(a[0], c)) { ServerLevel w = Mc.lvl(e); if (w != null) w.explode(e, e.getX(), e.getY(), e.getZ(), 3f, Level.ExplosionInteraction.TNT); }
            }
            case 67 -> {
                boolean charged = !(s.contains("un") || s.contains("not ") || s.contains("non"));
                for (Entity e : Mc.entities(a[0], c)) if (e instanceof Creeper cr) chargeCreeper(cr, charged);
            }
            case 68 -> {
                boolean invisible = s.contains("invisible") || s.contains("not visible");
                if (s.contains("not invisible")) invisible = false;
                for (Entity e : Mc.entities(a[0], c)) e.setInvisible(invisible);
            }
            case 74 -> {
                int amount = a.length > 1 && a[1] != null ? (int) Mc.num(a[1], c, 20) : 20;
                for (ServerPlayer p : Mc.players(a[0], c)) p.getFoodData().setFoodLevel(Math.min(20, p.getFoodData().getFoodLevel() + amount));
            }
            case 75 -> {
                Expr names = a[0]; Expr targets = a[a.length - 1];
                List<ServerPlayer> players = targets == null ? (c.get("player") instanceof ServerPlayer p ? List.of(p) : Mc.online()) : Mc.players(targets, c);
                for (ServerPlayer p : players) {
                    if (p.connection == null) continue;
                    if (names == null || names.all(c).isEmpty()) p.connection.send(new ClientboundStopSoundPacket(null, null));
                    else for (Object name : names.all(c)) p.connection.send(new ClientboundStopSoundPacket(Mc.id(Types.str(name)), null));
                }
            }
            case 77 -> {
                boolean sprint = !(s.contains("stop") || s.contains("not sprint"));
                for (ServerPlayer p : Mc.players(a[0], c)) p.setSprinting(sprint);
            }
            case 80 -> {
                boolean hide = s.startsWith("hide");
                Expr viewersExpr = a.length > 1 ? a[1] : null;
                List<ServerPlayer> viewers = viewersExpr == null ? Mc.online() : Mc.players(viewersExpr, c);
                for (Entity target : Mc.entities(a[0], c)) {
                    if (target instanceof ServerPlayer tp) for (ServerPlayer viewer : viewers) {
                        if (hide) McExtra.hide(tp, viewer); else McExtra.reveal(tp, viewer);
                    } else target.setInvisible(hide);
                }
            }
            case 81 -> {
                boolean silent = !(s.startsWith("unsilence") || s.contains("not silent"));
                for (Entity e : Mc.entities(a[0], c)) e.setSilent(silent);
            }
            case 83 -> {
                if (!a[1].changeable()) throw new SkriptException("Copy target must be a changeable variable/list");
                a[1].change(c, Expr.Mode.SET, new ArrayList<>(a[0].all(c)));
            }
            case 85 -> {
                boolean wake = s.contains("stop sleeping") || s.contains("wake up");
                Expr targets = a[0];
                Loc loc = lastLocation(a, c);
                for (Entity e : Mc.entities(targets, c)) if (e instanceof LivingEntity l) {
                    if (wake) Mc.invoke(l, "stopSleeping");
                    else Mc.invoke(l, "startSleeping", loc == null ? e.blockPosition() : loc.pos());
                }
            }
            case 86 -> {
                for (Entity e : Mc.entities(a[0], c)) if (e instanceof Creeper cr) {
                    if (s.contains("stop")) Mc.invoke(cr, "setSwell", 0); else if (s.contains("ignite") || s.contains("explosion process")) cr.ignite();
                    else { ServerLevel w = Mc.lvl(cr); if (w != null) w.explode(cr, cr.getX(), cr.getY(), cr.getZ(), 3f, Level.ExplosionInteraction.MOB); }
                }
            }
            case 89 -> {
                Loc loc = lastLocation(a, c); if (loc == null) throw new SkriptException("Lightning requires a location");
                Entity bolt = Mc.createEntity(net.minecraft.world.entity.EntityTypes.LIGHTNING_BOLT, loc.level(), EntitySpawnReason.COMMAND);
                if (bolt != null) { bolt.setPos(loc.x(), loc.y(), loc.z()); loc.level().addFreshEntity(bolt); }
            }
            case 92 -> {
                boolean allow = s.startsWith("allow");
                for (Entity e : Mc.entities(a[0], c)) if (e instanceof Mob m) m.setCanPickUpLoot(allow);
            }
            case 93 -> {
                List<Entity> actors = Mc.entities(a[0], c);
                if (s.contains("damage")) {
                    List<Entity> victims = Mc.entities(a[1], c); float amount = (float) (Mc.num(a[2], c, 1) * (s.contains("heart") ? 2 : 1));
                    for (Entity victim : victims) if (victim instanceof LivingEntity l && !actors.isEmpty()) l.hurt(l.damageSources().generic(), amount);
                } else {
                    List<Entity> targets = Mc.entities(a[1], c);
                    for (Entity actor : actors) if (actor instanceof Mob m) m.setTarget(targets.isEmpty() ? null : targets.get(0) instanceof LivingEntity l ? l : null);
                }
            }
            case 96 -> {
                boolean invulnerable = s.contains("invulnerable") || s.contains("invincible");
                if (s.contains("not invulnerable") || s.contains("not invincible") || (s.contains("vulnerable") && !s.contains("invulnerable"))) invulnerable = false;
                for (Entity e : Mc.entities(a[0], c)) e.setPermanentlyInvulnerable(invulnerable);
            }
            case 98 -> {
                String command = s.startsWith("deop") ? "deop " : "op ";
                for (Object o : a[0].all(c)) Mc.runCommand(Mc.CONSOLE, command + Types.str(o).replaceAll("[^A-Za-z0-9_].*", ""));
            }
            case 59 -> {
                boolean show = s.startsWith("show");
                for (Entity e : Mc.entities(a[0], c)) e.setCustomNameVisible(show);
            }
            case 62 -> {
                boolean open = s.startsWith("open");
                for (Object o : a[0].all(c)) if (o instanceof Blk b) {
                    BlockState st = b.state();
                    if (st.hasProperty(BlockStateProperties.OPEN)) b.level().setBlock(b.pos(), st.setValue(BlockStateProperties.OPEN, open), 3);
                }
            }
            default -> throw new SkriptException("Unimplemented Pumpkin effect group " + group);
        }
    }

    private static void replaceEffect(Ctx c, Expr[] a, String s) {
        if (a.length < 3) throw new SkriptException("Replace requires three arguments");
        boolean textOrder = s.indexOf(" in ") >= 0 && s.indexOf(" in ") < s.indexOf(" with ");
        if (s.contains("inventor")) {
            Expr inventoriesExpr = textOrder ? a[1] : a[2];
            Expr replacementExpr = textOrder ? a[2] : a[1];
            List<Container> inventories = McEffects.containers(inventoriesExpr, c);
            Item replacement = Mc.itemOf(replacementExpr.one(c));
            if (replacement == null) throw new SkriptException("Replacement must be an item type");
            for (Container inv : inventories) for (int i=0;i<inv.getContainerSize();i++) {
                ItemStack stack = inv.getItem(i);
                if (!stack.isEmpty() && Mc.itemMatches(stack, a[0].all(c))) inv.setItem(i, new ItemStack(replacement, stack.getCount()));
            }
            return;
        }
        Expr textExpr = textOrder ? a[1] : a[2];
        Expr replacementExpr = textOrder ? a[2] : a[1];
        if (!textExpr.changeable()) throw new SkriptException("Replace target must be a changeable variable/list");
        String replacement = Types.str(replacementExpr.one(c));
        List<Object> out = new ArrayList<>();
        for (Object o : textExpr.all(c)) {
            String text = Types.str(o);
            for (Object needle : a[0].all(c)) {
                String find = Types.str(needle);
                if (s.contains("regex")) text = text.replaceAll(find, java.util.regex.Matcher.quoteReplacement(replacement));
                else if (s.contains("case sensitivity")) text = text.replace(find, replacement);
                else text = text.replaceAll("(?i)" + Pattern.quote(find), java.util.regex.Matcher.quoteReplacement(replacement));
            }
            out.add(text);
        }
        textExpr.change(c, Expr.Mode.SET, out);
    }

    private static Vec3 vector(Object direction, Entity relative) {
        if (direction instanceof Vec3 v) return v.normalize();
        if (direction instanceof Types.Vector v) return new Vec3(v.x(), v.y(), v.z()).normalize();
        if (direction instanceof Direction d) return Vec3.atLowerCornerOf(d.getUnitVec3i());
        String s = direction == null ? "up" : Types.str(direction).toLowerCase(Locale.ROOT);
        return switch (s) {
            case "down" -> new Vec3(0,-1,0); case "north" -> new Vec3(0,0,-1); case "south" -> new Vec3(0,0,1);
            case "east" -> new Vec3(1,0,0); case "west" -> new Vec3(-1,0,0);
            case "forward" -> relative == null ? new Vec3(0,0,1) : relative.getLookAngle();
            default -> new Vec3(0,1,0);
        };
    }
    private static Loc lastLocation(Expr[] a, Ctx c) {
        for (int i=a.length-1;i>=0;i--) if (a[i]!=null) { Loc l=Mc.locOf(a[i].one(c)); if (l!=null) return l; }
        return null;
    }

    private static boolean testCondition(int group, Ctx c, Expr[] a, String source) {
        String s=source.toLowerCase(Locale.ROOT);
        return switch (group) {
            case 117 -> {
                boolean ok=true; List<Object> senders=a[0].all(c), perms=a[1].all(c);
                for(Object sender:senders) for(Object perm:perms) {
                    boolean has=sender instanceof ServerPlayer p ? Mc.hasPerm(p,Types.str(perm)) : Boolean.TRUE.equals(Mc.tryInvoke(sender,"hasPermission",2));
                    ok &= has;
                }
                yield s.contains("doesn't") || s.contains("does not") || s.contains("don't") || s.contains("do not") ? !ok : ok;
            }
            case 120 -> {
                boolean has=true;
                if (a[0].one(c) instanceof String text) {
                    has=true; for(Object needle:a[1].all(c)) has &= text.contains(Types.str(needle));
                } else if (a[0].one(c) instanceof Collection<?>) {
                    List<Object> left=a[0].all(c), right=a[1].all(c);
                    has=left.containsAll(right);
                } else {
                    List<Container> inventories=McEffects.containers(a[0],c);
                    has=!inventories.isEmpty();
                    for(Container inv:inventories) for(Object want:a[1].all(c)) {
                        Item item=Mc.itemOf(want); int count=0;
                        if(item!=null) for(int i=0;i<inv.getContainerSize();i++) if(inv.getItem(i).getItem()==item) count+=inv.getItem(i).getCount();
                        if(count<=0) has=false;
                    }
                }
                yield s.contains("doesn't") || s.contains("does not") || s.contains("don't") || s.contains("do not") ? !has : has;
            }
            case 121 -> {
                long now=System.currentTimeMillis(); boolean past=true;
                for(Object o:a[0].all(c)) if(o instanceof Types.Date d) past &= d.millis()<=now;
                boolean future=s.contains("future"); boolean result=future?!past:past;
                if(s.contains("n't")||s.contains(" not")) result=!result;
                yield result;
            }
            case 123 -> {
                boolean enabled=Mc.server!=null && Boolean.TRUE.equals(Mc.tryInvoke(Mc.server.getPlayerList(),"isUsingWhitelist"));
                if(s.contains("offlineplayers")) {
                    enabled=true;
                    Object list=Mc.server==null?null:Mc.tryInvoke(Mc.server.getPlayerList(),"getWhiteList");
                    for(Object p:a[0].all(c)) {
                        Object profile=Mc.tryInvoke(p,"getGameProfile");
                        boolean listed=profile!=null && list!=null && Boolean.TRUE.equals(Mc.tryInvoke(list,"isWhiteListed",profile));
                        enabled &= listed;
                    }
                }
                if(s.contains("isn't")||s.contains("is not")||s.contains("aren't")||s.contains("are not")) enabled=!enabled;
                yield enabled;
            }
            case 124 -> {
                boolean partial=s.contains("partially"); boolean positive=!(s.contains("doesn't")||s.contains("does not")||s.contains("do not")||s.contains("don't"));
                boolean matched=false;
                try { for(Object text:a[0].all(c)) for(Object regex:a[1].all(c)) {
                    Pattern p=Pattern.compile(Types.str(regex)); matched |= partial?p.matcher(Types.str(text)).find():p.matcher(Types.str(text)).matches();
                }} catch(RuntimeException ex) { throw new SkriptException("Invalid regular expression: "+ex.getMessage()); }
                yield positive?matched:!matched;
            }
            case 125 -> {
                boolean inside=false;
                for(Object raw:a[0].all(c)) {
                    Loc p=Mc.locOf(raw); if(p==null) continue;
                    if(a.length>=3 && a[1]!=null && a[2]!=null) {
                        Loc x=Mc.needLoc(a[1],c), y=Mc.needLoc(a[2],c);
                        inside |= p.level()==x.level() && p.x()>=Math.min(x.x(),y.x())&&p.x()<=Math.max(x.x(),y.x())
                                &&p.y()>=Math.min(x.y(),y.y())&&p.y()<=Math.max(x.y(),y.y())&&p.z()>=Math.min(x.z(),y.z())&&p.z()<=Math.max(x.z(),y.z());
                    } else if(a.length>=2 && a[1]!=null) {
                        Object target=a[1].one(c);
                        if(target instanceof ServerLevel w) inside |= p.level()==w;
                        else if(target instanceof Blk b) inside |= p.level()==b.level()&&p.pos().equals(b.pos());
                        else if(target instanceof Entity e) inside |= p.level()==Mc.lvl(e)&&e.getBoundingBox().contains(p.x(),p.y(),p.z());
                    }
                }
                yield s.contains("isn't")||s.contains("is not")||s.contains("aren't")||s.contains("are not") ? !inside : inside;
            }
            case 128 -> {
                double divisor=Mc.num(a[1],c,0), tolerance=Mc.num(a[2],c,1e-9); boolean divisible=divisor!=0;
                if(divisible) for(Object n:a[0].all(c)) { double r=Math.abs(Types.toNum(n)%divisor); if(Math.min(r,Math.abs(divisor)-r)>Math.max(0,tolerance)) divisible=false; }
                yield s.contains("isn't")||s.contains("is not")||s.contains("aren't")||s.contains("are not")||s.contains("can't")||s.contains("can not") ? !divisible : divisible;
            }
            case 130 -> { double chance=Mc.num(a[0],c,0); if(chance>1) chance/=100.0; yield ThreadLocalRandom.current().nextDouble()<Math.max(0,Math.min(1,chance)); }
            case 135 -> { boolean exists=a[0]!=null && !a[0].all(c).isEmpty() && a[0].one(c)!=null; yield s.contains("doesn't")||s.contains("does not")||s.contains("isn't")||s.contains("is not") ? !exists : exists; }
            case 136 -> {
                boolean powered=true;
                for(Object o:a[0].all(c)) if(o instanceof Blk b) powered &= b.level().hasNeighborSignal(b.pos()); else powered=false;
                yield s.contains("isn't")||s.contains("is not") ? !powered : powered;
            }
            case 141 -> {
                Expr target=a[0]==null?Expr.constant(c.get("player")):a[0]; boolean off=s.contains("off-hand")||s.contains("off hand"); boolean match=true;
                for(Entity e:Mc.entities(target,c)) if(e instanceof LivingEntity l) {
                    ItemStack hand=off?l.getOffhandItem():l.getMainHandItem(); match &= Mc.itemMatches(hand,a[1].all(c));
                } else match=false;
                yield s.contains("do not")||s.contains("doesn't")||s.contains("isn't")||s.contains("is not") ? !match : match;
            }
            case 142 -> {
                boolean visible=true; for(Entity e:Mc.entities(a[0],c)) visible &= e.isCustomNameVisible();
                yield s.contains("isn't")||s.contains("is not")||s.contains("aren't")||s.contains("are not") ? !visible : visible;
            }
            case 143 -> {
                boolean end=s.contains("end"); boolean match=true;
                for(Object left:a[0].all(c)) for(Object right:a[1].all(c)) {
                    String x=Types.str(left).toLowerCase(Locale.ROOT), y=Types.str(right).toLowerCase(Locale.ROOT);
                    match &= end?x.endsWith(y):x.startsWith(y);
                }
                yield s.contains("doesn't")||s.contains("does not")||s.contains("do not")||s.contains("don't") ? !match : match;
            }
            case 145 -> Objects.equals(Types.str(c.get("cause")),Types.str(a[0].one(c)));
            case 147 -> {
                Set<String> loaded=Bus.scripts(); boolean match=true;
                if(a[0]==null) match=!loaded.isEmpty(); else for(Object name:a[0].all(c)) match &= loaded.contains(Types.str(name));
                yield s.contains("isn't")||s.contains("is not")||s.contains("aren't")||s.contains("are not") ? !match : match;
            }
            case 150 -> {
                boolean cooldown=false; ItemStack item=Mc.stackOf(a[1].one(c));
                for(ServerPlayer p:Mc.players(a[0],c)) cooldown |= p.getCooldowns().isOnCooldown(item);
                yield cooldown;
            }
            case 153 -> {
                boolean enabled=false; for(Object id:a[0].all(c)) enabled |= FabricLoader.getInstance().isModLoaded(Types.str(id));
                yield s.contains("disabled") ? !enabled : enabled;
            }
            case 154 -> {
                Object date=a[0].one(c); if(!(date instanceof Types.Date d)) yield false;
                long age=System.currentTimeMillis()-d.millis(); long span=Mc.ticksOf(a[1].one(c), 0)*50L;
                boolean more=age>span;
                if (s.contains("not less") || s.contains("n't less")) yield more;
                if (s.contains("not more") || s.contains("n't more") || s.contains("less")) yield !more;
                yield more;
            }
            default -> false;
        };
    }

    private static java.util.function.Predicate<Ctx> eventFilter(String event, Expr[] args) {
        if (args.length==0 || args[0]==null) return null;
        if (event.equals("break")) return c -> Mc.itemMatches(c.get("block"),args[0].all(c));
        if (event.equals("move")) return c -> {
            Object subject=c.get("player"); Object spec=args[0].one(c);
            if (!(subject instanceof Entity e)) return false;
            if (spec instanceof Entity entity) return entity == e;
            if (spec instanceof net.minecraft.world.entity.EntityType<?> t) return e.getType()==t;
            return true; // unsupported entity-data filters must not suppress the underlying Fabric move event
        };
        return null;
    }

    /** Sets the creeper's synced "powered" flag (the accessor is private in vanilla). */
    static void chargeCreeper(Creeper cr, boolean charged) {
        try {
            var f = Creeper.class.getDeclaredField("DATA_IS_POWERED"); f.setAccessible(true);
            @SuppressWarnings("unchecked") var acc = (net.minecraft.network.syncher.EntityDataAccessor<Boolean>) f.get(null);
            cr.getEntityData().set(acc, charged);
        } catch (ReflectiveOperationException | RuntimeException ex) { throw new SkriptException("Cannot change creeper charge on this version"); }
    }
}
