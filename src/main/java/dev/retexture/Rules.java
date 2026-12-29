package dev.retexture;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;

public final class Rules {
    public static class Rule {
        public String id = "r" + UUID.randomUUID().toString().replace("-", "");
        public String item = "minecraft:stick", name = "";
        public boolean onlyNamed, contains, caseSensitive = true, enabled = true;

        public boolean matches(String actual) {
            if (!onlyNamed) return true;
            if (actual == null) return false;
            String a = actual, n = name;
            if (!caseSensitive) { a = a.toLowerCase(Locale.ROOT); n = n.toLowerCase(Locale.ROOT); }
            return contains ? a.contains(n) : a.equals(n);
        }
    }

    public static final Path DIR = FabricLoader.getInstance().getConfigDir().resolve("retexture_studio");
    public static List<Rule> list = new ArrayList<>();

    public static Path files(Rule r) { return DIR.resolve("rules").resolve(r.id); }
    public static Map<String, Integer> colors = new LinkedHashMap<>(); // item id or "*" -> RGB

    public static void load() {
        try {
            Path f = DIR.resolve("rules.json");
            if (!Files.exists(f)) return;
            List<Rule> l = new Gson().fromJson(Files.readString(f), new TypeToken<List<Rule>>() {}.getType());
            if (l != null) list = l;
            Path c = DIR.resolve("colors.json");
            if (Files.exists(c)) colors = new Gson().fromJson(Files.readString(c), new TypeToken<LinkedHashMap<String, Integer>>() {}.getType());
        } catch (Exception e) { e.printStackTrace(); }
    }

    public static void save() throws IOException {
        Files.createDirectories(DIR);
        Files.writeString(DIR.resolve("rules.json"), new Gson().toJson(list));
        Files.writeString(DIR.resolve("colors.json"), new Gson().toJson(colors));
    }
}
