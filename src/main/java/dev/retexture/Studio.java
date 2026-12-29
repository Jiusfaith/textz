package dev.retexture;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class Studio implements ClientModInitializer {
    @Override public void onInitializeClient() {
        Rules.load();
        KeyMapping.Category cat = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("retexture_studio", "main"));
        KeyMapping key = KeyBindingHelper.registerKeyBinding(new KeyMapping(
                "key.retexture_studio.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, cat));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            while (key.consumeClick()) if (mc.screen == null) mc.setScreen(new EditorScreen(null));
        });
    }
}
