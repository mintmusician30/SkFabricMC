package dev.skfabric.engine;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Built-in cuboid region store backing Pumpkin records 563-569 (region contains / build / member / owner / members /
 * blocks / regions at / enter + leave). Pure Java: the Minecraft layer plugs in how locations, players and blocks are
 * recognised through the hooks below, so everything here is unit-tested without a game.
 */
public final class Regions {
    private Regions() {}

    /** A world-qualified position. Coordinates are real numbers; containment uses the block the point is in. */
    public record Point(String world, double x, double y, double z) {}

    public static final class Region {
        public final String name, world;
        public final int minX, minY, minZ, maxX, maxY, maxZ;
        public final Set<String> owners = new LinkedHashSet<>(), members = new LinkedHashSet<>();
        Region(String name, String world, int x1, int y1, int z1, int x2, int y2, int z2) {
            this.name = name; this.world = world;
            minX = Math.min(x1, x2); maxX = Math.max(x1, x2); minY = Math.min(y1, y2); maxY = Math.max(y1, y2); minZ = Math.min(z1, z2); maxZ = Math.max(z1, z2);
        }
        public boolean contains(Point p) {
            if (p == null || !world.equalsIgnoreCase(p.world())) return false;
            int bx = (int) Math.floor(p.x()), by = (int) Math.floor(p.y()), bz = (int) Math.floor(p.z());
            return bx >= minX && bx <= maxX && by >= minY && by <= maxY && bz >= minZ && bz <= maxZ;
        }
        public long volume() { return (long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1); }
        public boolean isOwner(String key) { return owners.contains(key); }
        public boolean isMember(String key) { return members.contains(key); }
        @Override public String toString() { return name; }
    }

    // ------------------------------------------------------------------ hooks (set by the Minecraft layer)
    /** Turns a script value (location, block, entity, ...) into a Point, or null if it is not a position. */
    public static volatile Function<Object, Point> locator = o -> o instanceof Point p ? p : null;
    /** Stable identity key for a player-ish value (UUID string for real players, lower-case name otherwise). */
    public static volatile Function<Object, String> playerKey = o -> o == null ? null : o instanceof UUID u ? u.toString() : Types.str(o).toLowerCase(Locale.ROOT);
    /** Turns a stored key back into a script value (an online player when possible). */
    public static volatile Function<String, Object> playerOf = k -> k;
    /** Builds the script value for one block of a region. */
    public static volatile BiFunction<String, int[], Object> blockOf = (w, xyz) -> w + ":" + xyz[0] + "," + xyz[1] + "," + xyz[2];
    /** Called after every change so the Minecraft layer can save asynchronously. */
    public static volatile Runnable onChange = () -> {};

    public static final int MAX_BLOCKS = 100_000;

    private static final Map<String, Region> ALL = new TreeMap<>();
    private static final Map<String, Set<String>> INSIDE = new HashMap<>();   // player key -> names of regions the player is in

    public static synchronized void clear() { ALL.clear(); INSIDE.clear(); }
    public static synchronized List<Region> all() { return new ArrayList<>(ALL.values()); }
    public static synchronized Region get(String name) { return name == null ? null : ALL.get(name.toLowerCase(Locale.ROOT)); }
    public static boolean validName(String n) { return n != null && n.matches("[A-Za-z0-9_.\\-]{1,64}"); }

    public static synchronized Region create(String name, Point a, Point b) {
        if (!validName(name)) throw new SkriptException("Region names may only use letters, digits, '_', '-' and '.' (max 64 characters): '" + name + "'");
        if (a == null || b == null) throw new SkriptException("A region needs two valid locations");
        if (!a.world().equalsIgnoreCase(b.world())) throw new SkriptException("Both region corners must be in the same world");
        Region r = new Region(name, a.world(), (int) Math.floor(a.x()), (int) Math.floor(a.y()), (int) Math.floor(a.z()),
                (int) Math.floor(b.x()), (int) Math.floor(b.y()), (int) Math.floor(b.z()));
        Region old = ALL.put(name.toLowerCase(Locale.ROOT), r);
        if (old != null) { r.owners.addAll(old.owners); r.members.addAll(old.members); }   // redefining the bounds keeps the people
        changed();
        return r;
    }
    public static synchronized boolean delete(String name) {
        boolean removed = name != null && ALL.remove(name.toLowerCase(Locale.ROOT)) != null;
        if (removed) { for (Set<String> s : INSIDE.values()) s.remove(name.toLowerCase(Locale.ROOT)); changed(); }
        return removed;
    }
    public static synchronized boolean addPerson(String region, String key, boolean owner) {
        Region r = get(region); if (r == null) throw new SkriptException("No region named '" + region + "'");
        boolean added = (owner ? r.owners : r.members).add(key); if (added) changed(); return added;
    }
    public static synchronized boolean removePerson(String region, String key, boolean owner) {
        Region r = get(region); if (r == null) throw new SkriptException("No region named '" + region + "'");
        boolean removed = (owner ? r.owners : r.members).remove(key); if (removed) changed(); return removed;
    }
    private static void changed() { try { onChange.run(); } catch (RuntimeException ignored) { } }

    /** Regions (smallest first, then by name) that contain the point. */
    public static synchronized List<Region> at(Point p) {
        List<Region> out = new ArrayList<>();
        if (p != null) for (Region r : ALL.values()) if (r.contains(p)) out.add(r);
        out.sort(Comparator.comparingLong(Region::volume).thenComparing(r -> r.name));
        return out;
    }
    /** Build permission: free where no region exists, otherwise the player must be an owner or member of every region there. */
    public static synchronized boolean canBuild(String playerKey, Point p) {
        for (Region r : at(p)) if (playerKey == null || !(r.isOwner(playerKey) || r.isMember(playerKey))) return false;
        return true;
    }
    /** Every block of the region, as hook-built values. Refuses very large regions instead of freezing the server. */
    public static List<Object> blocks(Region r) {
        if (r.volume() > MAX_BLOCKS) throw new SkriptException("Region '" + r.name + "' has " + r.volume() + " blocks; listing is limited to " + MAX_BLOCKS);
        List<Object> out = new ArrayList<>((int) r.volume());
        for (int x = r.minX; x <= r.maxX; x++) for (int y = r.minY; y <= r.maxY; y++) for (int z = r.minZ; z <= r.maxZ; z++)
            out.add(blockOf.apply(r.world, new int[]{x, y, z}));
        return out;
    }

    // ------------------------------------------------------------------ enter / leave tracking
    public record Move(List<Region> entered, List<Region> left) { public boolean isEmpty() { return entered.isEmpty() && left.isEmpty(); } }

    /** Feed the player's current position; returns which regions were entered/left since the previous call. */
    public static synchronized Move update(String playerKey, Point now) {
        Set<String> prev = INSIDE.computeIfAbsent(playerKey, k -> new LinkedHashSet<>());
        Set<String> cur = new LinkedHashSet<>();
        for (Region r : at(now)) cur.add(r.name.toLowerCase(Locale.ROOT));
        List<Region> entered = new ArrayList<>(), left = new ArrayList<>();
        for (String n : cur) if (!prev.contains(n)) { Region r = ALL.get(n); if (r != null) entered.add(r); }
        for (String n : prev) if (!cur.contains(n)) { Region r = ALL.get(n); if (r != null) left.add(r); }
        INSIDE.put(playerKey, cur);
        return new Move(entered, left);
    }
    public static synchronized void forget(String playerKey) { INSIDE.remove(playerKey); }

    // ------------------------------------------------------------------ persistence (tab separated, atomic)
    public static synchronized void save(Path file) throws IOException {
        StringBuilder sb = new StringBuilder();
        for (Region r : ALL.values())
            sb.append(r.name).append('\t').append(r.world.replace('\t', ' ')).append('\t').append(r.minX).append('\t').append(r.minY).append('\t').append(r.minZ)
              .append('\t').append(r.maxX).append('\t').append(r.maxY).append('\t').append(r.maxZ)
              .append('\t').append(String.join(",", r.owners)).append('\t').append(String.join(",", r.members)).append('\n');
        Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.writeString(tmp, sb.toString(), StandardCharsets.UTF_8);
        try { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
        catch (AtomicMoveNotSupportedException e) { Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING); }
    }
    /** Tolerant load: bad lines are skipped and counted, never fatal. @return number of regions loaded */
    public static synchronized int load(Path file) throws IOException {
        ALL.clear(); INSIDE.clear();
        if (!Files.exists(file)) return 0;
        int n = 0;
        for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
            String[] t = line.split("\t", -1);
            if (t.length < 10 || !validName(t[0])) continue;
            try {
                Region r = new Region(t[0], t[1], Integer.parseInt(t[2]), Integer.parseInt(t[3]), Integer.parseInt(t[4]), Integer.parseInt(t[5]), Integer.parseInt(t[6]), Integer.parseInt(t[7]));
                for (String o : t[8].split(",")) if (!o.isBlank()) r.owners.add(o);
                for (String m : t[9].split(",")) if (!m.isBlank()) r.members.add(m);
                ALL.put(r.name.toLowerCase(Locale.ROOT), r); n++;
            } catch (NumberFormatException ignored) { }
        }
        return n;
    }
}
