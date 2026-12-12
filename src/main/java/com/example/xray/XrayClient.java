package com.example.xray;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.api.ClientModInitializer;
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
import net.minecraft.util.math.Direction;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.ConcurrentHashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public class XrayClient implements ClientModInitializer {

    public static class Config {
        private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
        private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("xray.json");
        public static Config INSTANCE = new Config();

        public boolean enabled = false;
        public boolean fullbright = true;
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

    private static KeyBinding toggleKey;
    private static KeyBinding menuKey;
    private static final Map<Block, Boolean> CACHE = new ConcurrentHashMap<>();
    private static int tick = 0;

    @Override
    public void onInitializeClient() {
        Config.load();

        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of("xray", "category"));
        toggleKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("XRay: toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_X, cat));
        menuKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("XRay: menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Z, cat));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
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

    public static void setEnabled(boolean value) {
        Config.INSTANCE.enabled = value;
        Config.save();
        onConfigChanged();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!value && mc.player != null) {
            mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
        }
    }

    public static void onConfigChanged() {
        CACHE.clear();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.worldRenderer != null) {
            mc.worldRenderer.reload();
        }
    }

    public static boolean isTarget(BlockState state) {
        return CACHE.computeIfAbsent(state.getBlock(), b -> {
            String path = Registries.BLOCK.getId(b).getPath();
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
        });
    }

    public static class SettingsScreen extends Screen {
        private final Screen parent;

        public SettingsScreen(Screen parent) {
            super(Text.literal("XRay Settings"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            int w = 150, h = 20, gap = 4;
            int left = this.width / 2 - w - gap / 2;
            int right = this.width / 2 + gap / 2;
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
                    .dimensions(this.width / 2 - 100, this.height - 30, 200, 20).build());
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

@Mixin(Block.class)
class BlockMixin {
    @Inject(method = "shouldDrawSide", at = @At("HEAD"), cancellable = true)
    private static void xray$shouldDrawSide(BlockState state, BlockState otherState, Direction side,
                                            CallbackInfoReturnable<Boolean> cir) {
        if (XrayClient.Config.INSTANCE.enabled) {
            cir.setReturnValue(XrayClient.isTarget(state));
        }
    }
}
