package kahzoo;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

public class Menu extends Screen {
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath("kahzoo", "textures/logo.png");
    private static final String[] TABS = {"Home", "Friends", "Modules", "Waypoints", "Chat", "Settings"};
    private int tab;
    public Menu() { super(Component.literal("Kahzoo's Mini Client")); }
    private int left() { return width / 2 - 150; }
    private int top() { return height / 2 - 100; }
    @Override protected void init() {
        for (int i = 0; i < TABS.length; i++) {
            int n = i;
            addRenderableWidget(Button.builder(Component.literal(TABS[i]), b -> tab = n)
                .bounds(left() + 8, top() + 44 + i * 24, 76, 20).build());
        }
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = left(), y = top();
        g.fill(x, y, x + 300, y + 200, 0xF0121018);
        g.fill(x, y + 36, x + 300, y + 38, 0xFF8B5CF6);
        g.blit(RenderPipelines.GUI_TEXTURED, LOGO, x + 8, y + 6, 0f, 0f, 26, 26, 512, 512, 512, 512);
        g.text(font, "Kahzoo's Mini Client", x + 40, y + 15, 0xFFFFFFFF);
        g.text(font, TABS[tab], x + 100, y + 50, 0xFFB794F6);
        g.text(font, tab == 0 ? "Welcome! Press K to close." : "Not built yet.", x + 100, y + 68, 0xFFCCCCCC);
        super.extractRenderState(g, mouseX, mouseY, delta);
    }
    @Override public boolean keyPressed(KeyEvent event) {
        if (Client.open.matches(event)) { onClose(); return true; }
        return super.keyPressed(event);
    }
    @Override public boolean isPauseScreen() { return false; }
}
