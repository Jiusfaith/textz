package dev.retexture;

import com.google.gson.*;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;
import java.util.zip.*;

public final class PackIO {
    public record Asset(String path, byte[] icon, boolean model) {}
    public record Pack(Map<String, byte[]> files, List<Asset> assets) {}
    private static final String RUNTIME = "retexture_studio_runtime.zip";

    public static List<String> packs() {
        List<String> out = new ArrayList<>(List.of("vanilla"));
        try (Stream<Path> s = Files.list(Minecraft.getInstance().getResourcePackDirectory())) {
            s.filter(p -> Files.isDirectory(p) || p.toString().endsWith(".zip"))
             .map(p -> p.getFileName().toString()).filter(n -> !n.equals(RUNTIME)).sorted().forEach(out::add);
        } catch (IOException e) { e.printStackTrace(); }
        return out;
    }

    /** The files already saved for a rule, so editing can preview them. */
    public static Pack stored(Rules.Rule r) {
        Map<String, byte[]> files = new TreeMap<>();
        try { walk(Rules.files(r), files); } catch (IOException e) { /* nothing saved yet */ }
        return new Pack(files, List.of());
    }

    private static boolean wanted(String p) {
        return p.startsWith("assets/") && (p.contains("/textures/") || p.contains("/models/"));
    }

    /** Disabled packs are read straight from disk. */
    public static Pack read(String name) {
        Map<String, byte[]> files = new TreeMap<>();
        try {
            if (name.equals("vanilla")) {
                var v = Minecraft.getInstance().getVanillaPackResources();
                for (String dir : new String[]{"textures/item", "models/item"})
                    v.listResources(PackType.CLIENT_RESOURCES, "minecraft", dir, (id, io) -> {
                        try (InputStream in = io.get()) { files.put("assets/minecraft/" + id.getPath(), in.readAllBytes()); }
                        catch (IOException e) { e.printStackTrace(); }
                    });
            } else {
                Path p = Minecraft.getInstance().getResourcePackDirectory().resolve(name);
                if (Files.isDirectory(p)) walk(p, files);
                else try (FileSystem fs = FileSystems.newFileSystem(p)) { walk(fs.getPath("/"), files); }
            }
        } catch (Exception e) { e.printStackTrace(); }
        List<Asset> assets = new ArrayList<>();
        files.forEach((path, data) -> {
            if (path.contains("/textures/") && path.endsWith(".png")) assets.add(new Asset(path, data, false));
            else if (path.contains("/models/") && path.endsWith(".json")) assets.add(new Asset(path, firstTexture(files, data), true));
        });
        return new Pack(files, assets);
    }

    private static void walk(Path root, Map<String, byte[]> files) throws IOException {
        try (Stream<Path> s = Files.walk(root)) {
            for (Path f : s.filter(Files::isRegularFile).toList()) {
                String rel = root.relativize(f).toString().replace('\\', '/');
                if (wanted(rel)) files.put(rel, Files.readAllBytes(f));
            }
        }
    }

    static String path(String ref, String dir, String ext) {
        String[] p = ref.contains(":") ? ref.split(":", 2) : new String[]{"minecraft", ref};
        return "assets/" + p[0] + "/" + dir + "/" + p[1] + ext;
    }

    private static JsonObject json(byte[] data) {
        return JsonParser.parseString(new String(data, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static byte[] firstTexture(Map<String, byte[]> files, byte[] model) {
        try {
            for (var t : json(model).getAsJsonObject("textures").entrySet()) {
                byte[] png = files.get(path(t.getValue().getAsString(), "textures", ".png"));
                if (png != null) return png;
            }
        } catch (Exception e) { /* broken or parent-only model: no icon */ }
        return null;
    }

    /** Copies the picked texture or model, plus everything it needs from the pack, into the rule's folder. */
    public static void store(Rules.Rule r, Pack pack, Asset a) throws IOException {
        Path dir = Rules.files(r);
        if (Files.exists(dir)) try (Stream<Path> s = Files.walk(dir)) {
            for (Path f : s.sorted(Comparator.reverseOrder()).toList()) Files.delete(f);
        }
        String top = "assets/retexture/models/item/" + r.id + ".json";
        if (a.model()) copyModel(dir, pack, json(pack.files().get(a.path())), top, r.id, new int[1]);
        else {
            copyTexture(dir, pack, a.path(), r.id + "/0");
            save(dir, top, obj("parent", "minecraft:item/generated", "textures", obj("layer0", "retexture:item/" + r.id + "/0"))
                    .toString().getBytes(StandardCharsets.UTF_8));
        }
    }

    private static void copyModel(Path dir, Pack pack, JsonObject m, String target, String id, int[] n) throws IOException {
        if (n[0] > 64) throw new IOException("Model has too many parts or loops");
        if (m.has("parent")) {
            byte[] parent = pack.files().get(path(m.get("parent").getAsString(), "models", ".json"));
            if (parent != null) {
                String name = id + "/p" + n[0]++;
                copyModel(dir, pack, json(parent), "assets/retexture/models/item/" + name + ".json", id, n);
                m.addProperty("parent", "retexture:item/" + name);
            }
        }
        if (m.has("textures")) for (var t : m.getAsJsonObject("textures").entrySet()) {
            if (!t.getValue().isJsonPrimitive()) continue;
            String src = path(t.getValue().getAsString(), "textures", ".png");
            if (!pack.files().containsKey(src)) continue; // "#variable" or a vanilla texture
            String name = id + "/" + n[0]++;
            copyTexture(dir, pack, src, name);
            t.setValue(new JsonPrimitive("retexture:item/" + name));
        }
        save(dir, target, m.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void copyTexture(Path dir, Pack pack, String src, String name) throws IOException {
        String target = "assets/retexture/textures/item/" + name + ".png";
        save(dir, target, pack.files().get(src));
        byte[] meta = pack.files().get(src + ".mcmeta");
        if (meta != null) save(dir, target + ".mcmeta", meta);
    }

    private static void save(Path dir, String name, byte[] data) throws IOException {
        Path f = dir.resolve(name);
        Files.createDirectories(f.getParent());
        Files.write(f, data);
    }

    private static JsonObject obj(Object... kv) {
        JsonObject o = new JsonObject();
        for (int i = 0; i < kv.length; i += 2) o.add((String) kv[i], new Gson().toJsonTree(kv[i + 1]));
        return o;
    }

    private static JsonElement originalModel(String item) throws IOException {
        String[] p = item.split(":", 2);
        var io = Minecraft.getInstance().getVanillaPackResources().getResource(PackType.CLIENT_RESOURCES,
                Identifier.fromNamespaceAndPath(p[0], "items/" + p[1] + ".json"));
        if (io == null) throw new IOException("No vanilla item definition for " + item);
        try (var in = new InputStreamReader(io.get(), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(in).getAsJsonObject().get("model");
        }
    }

    private static void put(ZipOutputStream z, String name, byte[] data) throws IOException {
        z.putNextEntry(new ZipEntry(name)); z.write(data); z.closeEntry();
    }
    private static void put(ZipOutputStream z, String name, JsonObject json) throws IOException {
        put(z, name, json.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** vanilla=true: standalone pack using select. false: in-game pack, the mixin does the matching. */
    public static void write(Path file, boolean vanilla) throws IOException {
        Files.createDirectories(file.getParent());
        Map<String, List<Rules.Rule>> byItem = new LinkedHashMap<>();
        try (ZipOutputStream z = new ZipOutputStream(Files.newOutputStream(file))) {
            put(z, "pack.mcmeta", obj("pack", obj("description", "Retexture Studio", "min_format", 75, "max_format", 75)));
            for (Rules.Rule r : Rules.list) {
                Path dir = Rules.files(r);
                if (!r.enabled || !Files.exists(dir)) continue;
                try (Stream<Path> s = Files.walk(dir)) {
                    for (Path f : s.filter(Files::isRegularFile).toList())
                        put(z, dir.relativize(f).toString().replace('\\', '/'), Files.readAllBytes(f));
                }
                if (!vanilla) put(z, "assets/retexture/items/" + r.id + ".json",
                        obj("model", obj("type", "minecraft:model", "model", "retexture:item/" + r.id)));
                byItem.computeIfAbsent(r.item, k -> new ArrayList<>()).add(r);
            }
            if (vanilla) for (var e : byItem.entrySet()) {
                JsonElement fallback = originalModel(e.getKey());
                for (Rules.Rule r : e.getValue())
                    if (!r.onlyNamed) { fallback = obj("type", "minecraft:model", "model", "retexture:item/" + r.id); break; }
                JsonArray cases = new JsonArray();
                Set<String> used = new HashSet<>();
                for (Rules.Rule r : e.getValue())
                    if (r.onlyNamed && used.add(r.name))
                        cases.add(obj("when", r.name, "model", obj("type", "minecraft:model", "model", "retexture:item/" + r.id)));
                JsonElement model = cases.isEmpty() ? fallback : obj("type", "minecraft:select",
                        "property", "minecraft:component", "component", "minecraft:custom_name",
                        "cases", cases, "fallback", fallback);
                String[] p = e.getKey().split(":", 2);
                put(z, "assets/" + p[0] + "/items/" + p[1] + ".json", obj("model", model));
            }
        }
    }

    /** Rebuilds the in-game pack, enables it and reloads resources. */
    public static void apply() throws IOException {
        Minecraft mc = Minecraft.getInstance();
        write(mc.getResourcePackDirectory().resolve(RUNTIME), false);
        var repo = mc.getResourcePackRepository();
        repo.reload();
        repo.addPack("file/" + RUNTIME);
        if (!mc.options.resourcePacks.contains("file/" + RUNTIME)) mc.options.resourcePacks.add("file/" + RUNTIME);
        mc.options.save();
        mc.reloadResourcePacks();
    }
}
