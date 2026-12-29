package dev.retexture;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class RulesScreen extends Screen {
    private int page;
    private boolean warned;
    private String status = "";

    public RulesScreen() { super(Component.literal("Rules (enabled rules get exported)")); }

    @Override protected void init() {
        int per = Math.max(1, (height - 70) / 22);
        page = Math.max(0, Math.min(page, (Rules.list.size() - 1) / per));
        for (int i = 0; i < per && page * per + i < Rules.list.size(); i++) {
            Rules.Rule r = Rules.list.get(page * per + i);
            int y = 24 + i * 22;
            button(r.enabled ? "On" : "Off", width - 130, y, 34, () -> { r.enabled = !r.enabled; changed(); });
            button("Edit", width - 94, y, 40, () -> minecraft.setScreen(new EditorScreen(r)));
            button("Del", width - 52, y, 40, () -> { Rules.list.remove(r); changed(); });
        }
        button("New", 10, height - 26, 60, () -> minecraft.setScreen(new EditorScreen(null)));
        button("Export", 74, height - 26, 60, this::export);
        button("<", 138, height - 26, 24, () -> { page--; rebuildWidgets(); });
        button(">", 164, height - 26, 24, () -> { page++; rebuildWidgets(); });
    }

    private void button(String label, int x, int y, int w, Runnable r) {
        addRenderableWidget(Button.builder(Component.literal(label), b -> r.run()).bounds(x, y, w, 20).build());
    }

    private void changed() {
        try { Rules.save(); PackIO.apply(); } catch (Exception e) { status = "Error: " + e.getMessage(); }
        rebuildWidgets();
    }

    private void export() {
        if (!warned && Rules.list.stream().anyMatch(r -> r.enabled && (r.onlyNamed && (r.contains || !r.caseSensitive)))) {
            warned = true;
            status = "Vanilla only matches exact names. Press Export again.";
            return;
        }
        try {
            var file = Rules.DIR.resolve("export").resolve("retexture_export.zip");
            PackIO.write(file, true);
            status = "Saved to config/retexture_studio/export";
        } catch (Exception e) { status = "Error: " + e.getMessage(); e.printStackTrace(); }
    }

    @Override public void render(GuiGraphics g, int mx, int my, float delta) {
        super.render(g, mx, my, delta);
        g.drawString(font, title, 10, 8, 0xFFFFFFFF);
        int per = Math.max(1, (height - 70) / 22);
        for (int i = 0; i < per && page * per + i < Rules.list.size(); i++) {
            Rules.Rule r = Rules.list.get(page * per + i);
            String text = r.item + (r.onlyNamed ? " named \"" + r.name + "\"" : " (always)");
            g.drawString(font, font.plainSubstrByWidth(text, width - 145), 10, 30 + i * 22, 0xFFFFFFFF);
        }
        g.drawString(font, status, 10, height - 40, 0xFFFFFF55);
    }
}
