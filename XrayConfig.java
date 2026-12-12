package com.example.xray;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

public class XrayConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("xray.json");

    public static XrayConfig INSTANCE = new XrayConfig();

    public boolean enabled = false;
    public boolean fullbright = true;
    public Map<String, Boolean> ores = new LinkedHashMap<>();

    public XrayConfig() {
        for (String k : new String[]{"coal", "iron", "copper", "gold", "redstone", "lapis", "diamond", "emerald", "quartz", "debris"}) {
            ores.put(k, true);
        }
    }

    public static void load() {
        try {
            if (Files.exists(FILE)) {
                try (Reader r = Files.newBufferedReader(FILE)) {
                    XrayConfig c = GSON.fromJson(r, XrayConfig.class);
                    if (c != null) {
                        // добавляем новые ключи, если их не было в файле
                        for (var e : new XrayConfig().ores.entrySet()) c.ores.putIfAbsent(e.getKey(), e.getValue());
                        INSTANCE = c;
                    }
                }
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void save() {
        try (Writer w = Files.newBufferedWriter(FILE)) {
            GSON.toJson(INSTANCE, w);
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
