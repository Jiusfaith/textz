package dev.retexture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;

public class ColorScreen extends Screen {
    private String item = "*", hex = "FF5555", status = "";

    public ColorScreen() { super(Component.literal("Name colors (item id, or * for all items)")); }

    @Override protected void init() {
        field(10, 22, 160, item, s -> item = s.trim());
        field(174, 22, 60, hex, s -> hex = s.trim());
        button("Set", 238, 22, 40, () -> {
            try {
                String id = item.equals("*") || item.contains(":") ? item : "minecraft:" + item;
                Rules.colors.put(id, Integer.parseInt(hex.replace("#", ""), 16) & 0xFFFFFF);
                saveAndRefresh();
            } catch (NumberFormatException e) { status = "Use a hex color like FF5555"; }
        });
        int y = 48;
        for (String id : new ArrayList<>(Rules.colors.keySet())) {
            if (y > height - 52) break;
            button("Del", 238, y, 40, () -> { Rules.colors.remove(id); saveAndRefresh(); });
            y += 22;
        }
        button("Back", 10, height - 26, 60, () -> minecraft.setScreen(new EditorScreen(null)));
    }

    private void saveAndRefresh() {
        try { Rules.save(); } catch (Exception e) { status = "Error: " + e.getMessage(); }
        rebuildWidgets();
    }
    private void button(String label, int x, int y, int w, Runnable r) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> r.run()).bounds(x, y, w, 20).build());
    }
    private void field(int x, int y, int w, String value, java.util.function.Consumer<String> change) {
        EditBox e = new EditBox(font, x, y, w, 20, Component.empty());
        e.setMaxLength(100);
        e.setValue(value);
        e.setResponder(change);
        addRenderableWidget(e);
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        g.drawString(font, title, 10, 8, 0xFFFFFFFF);
        int y = 54;
        for (var c : Rules.colors.entrySet()) {
            if (y > height - 46) break;
            g.drawString(font, c.getKey(), 10, y, 0xFF000000 | c.getValue());
            y += 22;
        }
        g.drawString(font, status, 80, height - 20, 0xFFFF5555);
    }
}
