package com.example.xray;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

import java.util.Map;

public class XrayScreen extends Screen {
    private final Screen parent;

    public XrayScreen(Screen parent) {
        super(Text.literal("XRay Settings"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        int w = 150, h = 20, gap = 4;
        int left = this.width / 2 - w - gap / 2;
        int right = this.width / 2 + gap / 2;
        int y = 40;

        addDrawableChild(ButtonWidget.builder(label("XRay", XrayConfig.INSTANCE.enabled), b -> {
            XrayClient.setEnabled(!XrayConfig.INSTANCE.enabled);
            b.setMessage(label("XRay", XrayConfig.INSTANCE.enabled));
        }).dimensions(left, y, w, h).build());

        addDrawableChild(ButtonWidget.builder(label("Fullbright", XrayConfig.INSTANCE.fullbright), b -> {
            XrayConfig.INSTANCE.fullbright = !XrayConfig.INSTANCE.fullbright;
            XrayConfig.save();
            b.setMessage(label("Fullbright", XrayConfig.INSTANCE.fullbright));
        }).dimensions(right, y, w, h).build());

        y += 30;
        int i = 0;
        for (Map.Entry<String, Boolean> e : XrayConfig.INSTANCE.ores.entrySet()) {
            String key = e.getKey();
            int x = (i % 2 == 0) ? left : right;
            addDrawableChild(ButtonWidget.builder(label(pretty(key), e.getValue()), b -> {
                boolean nv = !XrayConfig.INSTANCE.ores.get(key);
                XrayConfig.INSTANCE.ores.put(key, nv);
                XrayConfig.save();
                b.setMessage(label(pretty(key), nv));
                XrayClient.onConfigChanged();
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
