package dev.skfabric.mc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Safe, in-memory loader for .heavysk ZIP script packages. */
final class HeavySkPackage {
    private static final int MAX_ENTRIES = 256;
    private static final long MAX_ENTRY_BYTES = 2L * 1024 * 1024;
    private static final long MAX_TOTAL_BYTES = 8L * 1024 * 1024;

    record Loaded(String packageId, String version, Map<String, String> scripts) {}

    static Loaded read(File file) throws IOException {
        try (ZipFile zip = new ZipFile(file, StandardCharsets.UTF_8)) {
            Map<String, String> all = new LinkedHashMap<>();
            long total = 0;
            Enumeration<? extends ZipEntry> entries = zip.entries();
            int count = 0;
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                if (++count > MAX_ENTRIES) throw new IOException("package has more than " + MAX_ENTRIES + " files");
                String name = safeName(entry.getName());
                if (!name.endsWith(".sk") && !name.equals("manifest.json") && !name.equals("heavysk.json")) continue;
                if (entry.getSize() > MAX_ENTRY_BYTES) throw new IOException("package entry is too large: " + name);
                byte[] bytes;
                try (InputStream in = zip.getInputStream(entry); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                    byte[] buf = new byte[8192]; int n; long size = 0;
                    while ((n = in.read(buf)) != -1) {
                        size += n; total += n;
                        if (size > MAX_ENTRY_BYTES || total > MAX_TOTAL_BYTES) throw new IOException("package exceeds uncompressed size limits");
                        out.write(buf, 0, n);
                    }
                    bytes = out.toByteArray();
                }
                if (all.putIfAbsent(name, new String(bytes, StandardCharsets.UTF_8)) != null)
                    throw new IOException("duplicate package entry: " + name);
            }
            String manifestText = all.getOrDefault("manifest.json", all.get("heavysk.json"));
            JsonObject manifest = new JsonObject();
            if (manifestText != null) {
                try { manifest = JsonParser.parseString(manifestText).getAsJsonObject(); }
                catch (RuntimeException e) { throw new IOException("invalid package manifest JSON", e); }
            }
            String id = string(manifest, "id", string(manifest, "name", stripExtension(file.getName())));
            String version = string(manifest, "version", "unspecified");
            LinkedHashSet<String> selected = new LinkedHashSet<>();
            JsonElement scriptsEl = manifest.get("scripts");
            if (scriptsEl != null && scriptsEl.isJsonArray()) {
                JsonArray scripts = scriptsEl.getAsJsonArray();
                for (JsonElement item : scripts) if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()) selected.add(safeName(item.getAsString()));
            }
            String main = string(manifest, "main", string(manifest, "entry", ""));
            if (!main.isBlank()) selected.add(safeName(main));
            if (selected.isEmpty()) for (String name : all.keySet()) if (name.endsWith(".sk")) selected.add(name);
            Map<String, String> result = new LinkedHashMap<>();
            for (String name : selected) {
                String source = all.get(name);
                if (source == null) throw new IOException("manifest references missing script: " + name);
                result.put(name, source);
            }
            if (result.isEmpty()) throw new IOException("package contains no .sk scripts");
            return new Loaded(id, version, Collections.unmodifiableMap(result));
        }
    }

    private static String safeName(String raw) throws IOException {
        String name = raw.replace('\\', '/');
        if (name.startsWith("/") || name.matches("^[A-Za-z]:.*")) throw new IOException("absolute package path rejected: " + raw);
        for (String part : name.split("/")) if (part.equals("..") || part.isBlank()) throw new IOException("unsafe package path rejected: " + raw);
        return name;
    }
    private static String string(JsonObject o, String key, String fallback) {
        JsonElement e = o.get(key); return e != null && e.isJsonPrimitive() ? e.getAsString() : fallback;
    }
    private static String stripExtension(String n) { int i = n.lastIndexOf('.'); return i < 0 ? n : n.substring(0, i); }
    private HeavySkPackage() {}
}
