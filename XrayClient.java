package com.example.xray;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.Registries;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.HashMap;
import java.util.Map;

public class XrayClient implements ClientModInitializer {
    private static KeyBinding toggleKey;
    private static KeyBinding menuKey;
    private static final Map<Block, Boolean> CACHE = new HashMap<>();
    private static int tick = 0;

    @Override
    public void onInitializeClient() {
        XrayConfig.load();

        KeyBinding.Category cat = KeyBinding.Category.create(Identifier.of("xray", "category"));
        toggleKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.xray.toggle", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_X, cat));
        menuKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.xray.menu", InputUtil.Type.KEYSYM, GLFW.GLFW_KEY_Z, cat));

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleKey.wasPressed()) {
                setEnabled(!XrayConfig.INSTANCE.enabled);
                if (client.player != null) {
                    client.player.sendMessage(Text.literal("XRay: " + (XrayConfig.INSTANCE.enabled ? "ON" : "OFF")), true);
                }
            }
            while (menuKey.wasPressed()) {
                client.setScreen(new XrayScreen(null));
            }

            // fullbright через ночное зрение (только на клиенте)
            if (client.player != null && XrayConfig.INSTANCE.enabled && XrayConfig.INSTANCE.fullbright) {
                if (tick++ % 100 == 0) {
                    client.player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 400, 0, false, false, false));
                }
            }
        });
    }

    public static void setEnabled(boolean value) {
        XrayConfig.INSTANCE.enabled = value;
        XrayConfig.save();
        onConfigChanged();
        MinecraftClient mc = MinecraftClient.getInstance();
        if (!value && mc.player != null) {
            mc.player.removeStatusEffect(StatusEffects.NIGHT_VISION);
        }
    }

    /** Вызывать после любого изменения настроек: сброс кэша и перерисовка чанков. */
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
            for (var e : XrayConfig.INSTANCE.ores.entrySet()) {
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
}
