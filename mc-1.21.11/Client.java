package kahzoo;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class Client implements ClientModInitializer {
    static KeyMapping open;
    @Override public void onInitializeClient() {
        Menu.register();
        var category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("kahzoo", "main"));
        open = KeyBindingHelper.registerKeyBinding(new KeyMapping("key.kahzoo.open", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> { while (open.consumeClick()) mc.setScreen(new Menu()); });
    }
}
