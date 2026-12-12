package com.example.xray;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public class XrayClient implements ClientModInitializer {

    public static class Config {
        private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
        private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("xray.json");
        public static Config INSTANCE = new Config();

        public boolean enabled = false;
        public boolean fullbright = true;
        public int radius = 16; // дальность прорисовки в чанках при включённом XRay
        public Map<String, Boolean> ores = new LinkedHashMap<>();

        public Config() {
            for (String k : new String[]{"coal", "iron", "copper", "gold", "redstone",
                    "lapis", "diamond", "emerald", "quartz", "debris"}) {
                ores.put(k, true);
            }
        }

        public static void load() {
            try {
                if (Files.exists(FILE)) {
                    try (Reader r = Files.newBufferedReader(FILE)) {
                        Config c = GSON.fromJson(r, Config.class);
                        if (c != null) {
                            for (var e : new Config().ores.entrySet()) c.ores.putIfAbsent(e.getKey(), e.getValue());
                            if (c.radius < 8 || c.radius > 32) c.radius = 16;
                            INSTANCE = c;
                        }
                    }
                }
            } catch (Exception e) {
                e.printStackTrace();
            }
            INSTANCE.enabled = false; // при запуске всегда выключен
        }

        public static void save() {
            try (Writer w = Files.newBufferedWriter(FILE)) {
                GSON.toJson(INSTANCE, w);
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }

    /** Флаг для миксинов: читается из потоков построения чанков. */
    public static volatile boolean active = false;
    /** Готовый набор нужных блоков, после публикации только читается. */
    private static volatile Set<Block> targets = null;
    /** Прежняя дальность прорисовки игрока, чтобы вернуть при выключении. */
    private static int savedViewDistance = -1;

    private static KeyBinding toggleKey;
    private static KeyBinding menuKey;
    private static int tick = 0;

    @Override
    public void onInitializeClient() {
        Config.load();
        active = false;

        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of("xray", "category"));
        toggleKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("XRay: toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_X, cat));
        menuKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("XRay: menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Z, cat));

        // если игру закрыли с включённым XRay, вернуть прежнюю дальность прорисовки
        ClientLifecycleEvents.CLIENT_STOPPING.register(c -> restoreViewDistance());

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (Config.INSTANCE.enabled) {
                client.chunkCullingEnabled = false; // видеть руды сквозь камень
            }
            while (toggleKey.wasPressed()) {
                setEnabled(!Config.INSTANCE.enabled);
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("XRay: " + (Config.INSTANCE.enabled ? "ON" : "OFF")), true);
                }
            }
            while (menuKey.wasPressed()) {
                client.setScreen(new SettingsScreen(null));
            }
            if (client.player != null && Config.INSTANCE.enabled && Config.INSTANCE.fullbright) {
                if (tick++ % 100 == 0) {
                    client.player.addStatusEffect(
                            new StatusEffectInstance(StatusEffects.NIGHT_VISION, 400, 0, false, false, false));
                }
            }
        });
    }

    private static void applyViewDistance() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.options == null) return;
        if (savedViewDistance < 0) savedViewDistance = mc.options.getViewDistance().getValue();
        mc.options.getViewDistance().setValue(Config.INSTANCE.radius);
    }

    private static void restoreViewDistance() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (savedViewDistance >= 0 && mc.options != null) {
            mc.options.getViewDistance().setValue(savedViewDistance);
        }
        savedViewDistance = -1;
    }

    public static void setEnabled(boolean value) {
        Config.INSTANCE.enabled = value;
        active = value;
        Config.save();
        MinecraftClient mc = MinecraftClient.getInstance();
        mc.chunkCullingEnabled = !value;
        if (value) {
            applyViewDistance();
        } else {
            restoreViewDistance();
        }
        onConfigChanged();
        if (!value && mc.player != null) {
            mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
        }
    }

    public static void changeRadius(int delta) {
        Config.INSTANCE.radius = Math.max(8, Math.min(32, Config.INSTANCE.radius + delta));
        Config.save();
        if (Config.INSTANCE.enabled) {
            applyViewDistance();
        }
    }

    public static void onConfigChanged() {
        targets = null; // пересоберётся при первом обращении
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.world != null && mc.worldRenderer != null) {
            mc.worldRenderer.reload();
        }
    }

    private static boolean matches(String path) {
        for (var e : Config.INSTANCE.ores.entrySet()) {
            if (!e.getValue()) continue;
            String k = e.getKey();
            if (k.equals("debris")) {
                if (path.equals("ancient_debris")) return true;
            } else if (path.endsWith("_ore") && path.contains(k)) {
                return true;
            }
        }
        return false;
    }

    private static synchronized Set<Block> buildTargets() {
        Set<Block> existing = targets;
        if (existing != null) return existing;
        Set<Block> set = Collections.newSetFromMap(new IdentityHashMap<>());
        for (Block b : Registries.BLOCK) {
            if (matches(Registries.BLOCK.getId(b).getPath())) set.add(b);
        }
        targets = set;
        return set;
    }

    public static boolean isTarget(BlockState state) {
        Set<Block> t = targets;
        if (t == null) t = buildTargets();
        return t.contains(state.getBlock());
    }

    public static class SettingsScreen extends Screen {
        private final Screen parent;
        private ButtonWidget radiusButton;

        public SettingsScreen(Screen parent) {
            super(Text.literal("XRay Settings"));
            this.parent = parent;
        }

        private static Text radiusText() {
            return Text.literal("Радиус: " + Config.INSTANCE.radius + " чанков");
        }

        @Override
        protected void init() {
            int w = 150, h = 20, gap = 4;
            int cx = this.width / 2;
            int left = cx - w - gap / 2;
            int right = cx + gap / 2;
            int y = 40;

            addDrawableChild(ButtonWidget.builder(label("XRay", Config.INSTANCE.enabled), b -> {
                setEnabled(!Config.INSTANCE.enabled);
                b.setMessage(label("XRay", Config.INSTANCE.enabled));
            }).dimensions(left, y, w, h).build());

            addDrawableChild(ButtonWidget.builder(label("Fullbright", Config.INSTANCE.fullbright), b -> {
                Config.INSTANCE.fullbright = !Config.INSTANCE.fullbright;
                Config.save();
                b.setMessage(label("Fullbright", Config.INSTANCE.fullbright));
            }).dimensions(right, y, w, h).build());

            y += 30;
            radiusButton = ButtonWidget.builder(radiusText(), b -> {})
                    .dimensions(cx - 65, y, 130, h).build();
            radiusButton.active = false;
            addDrawableChild(ButtonWidget.builder(Text.literal("-"), b -> {
                changeRadius(-2);
                radiusButton.setMessage(radiusText());
            }).dimensions(cx - 110, y, 40, h).build());
            addDrawableChild(radiusButton);
            addDrawableChild(ButtonWidget.builder(Text.literal("+"), b -> {
                changeRadius(2);
                radiusButton.setMessage(radiusText());
            }).dimensions(cx + 70, y, 40, h).build());

            y += 30;
            int i = 0;
            for (Map.Entry<String, Boolean> e : Config.INSTANCE.ores.entrySet()) {
                String key = e.getKey();
                int x = (i % 2 == 0) ? left : right;
                addDrawableChild(ButtonWidget.builder(label(pretty(key), e.getValue()), b -> {
                    boolean nv = !Config.INSTANCE.ores.get(key);
                    Config.INSTANCE.ores.put(key, nv);
                    Config.save();
                    b.setMessage(label(pretty(key), nv));
                    onConfigChanged();
                }).dimensions(x, y, w, h).build());
                if (i % 2 == 1) y += h + gap;
                i++;
            }

            addDrawableChild(ButtonWidget.builder(Text.literal("Готово"), b -> close())
                    .dimensions(cx - 100, this.height - 30, 200, 20).build());
        }

        private static String pretty(String k) {
            return switch (k) {
                case "coal" -> "Уголь";
                case "iron" -> "Железо";
                case "copper" -> "Медь";
                case "gold" -> "Золото";
                case "redstone" -> "Редстоун";
                case "lapis" -> "Лазурит";
                case "diamond" -> "Алмазы";
                case "emerald" -> "Изумруды";
                case "quartz" -> "Кварц";
                case "debris" -> "Незерит";
                default -> k;
            };
        }

        private static Text label(String name, boolean on) {
            return Text.literal(name + ": " + (on ? "ВКЛ" : "ВЫКЛ"));
        }

        @Override
        public void render(DrawContext context, int mouseX, int mouseY, float delta) {
            super.render(context, mouseX, mouseY, delta);
            context.drawCenteredTextWithShadow(this.textRenderer, this.title, this.width / 2, 15, 0xFFFFFF);
        }

        @Override
        public void close() {
            this.client.setScreen(parent);
        }
    }
}
