package kahzoo;

import com.google.gson.Gson;
import java.nio.file.*;
import java.util.*;
import java.util.function.Consumer;
import java.util.regex.*;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public class Menu extends Screen {
    static class Waypoint { String name, dim, world; int x, y, z, color; }
    static class Config {
        boolean fullbright, light, solid = true;
        int accent;
        List<Waypoint> waypoints = new ArrayList<>();
        // keys are "server|name"
        Set<String> friends = new LinkedHashSet<>(), incoming = new LinkedHashSet<>(), sent = new HashSet<>();
        Map<String, Waypoint> offers = new LinkedHashMap<>();
        Map<String, List<String>> chats = new HashMap<>();
    }
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath("kahzoo", "textures/logo.png");
    private static final String[] TABS = {"Home", "Friends", "Modules", "Waypoints", "Chat", "Settings"};
    private static final int[] ACCENTS = {0xFF8B5CF6, 0xFF06B6D4, 0xFFEC4899, 0xFF22C55E};
    private static final int[] COLORS = {0xFF3333, 0x33FF55, 0x3388FF, 0xFFEE33, 0xBB55FF, 0xFFFFFF};
    private static final String[] COLOR_NAMES = {"Red", "Green", "Blue", "Yellow", "Purple", "White"};
    private static int newColor, clock, wait;
    private static final Gson GSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("kahzoo.json");
    private static final Config cfg = load();
    private static String status = "", chatName, nameDraft = "", msgDraft = "";
    private static final Deque<String> outbox = new ArrayDeque<>();
    private static int tab, page;
    private static Waypoint sharing;

    // Called once at startup so requests are caught before the menu is first opened
    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(Menu::tick);
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> overlay || !receive(message.getString(), null));
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, type, time) ->
            !receive(message.getString(), sender == null ? null : sender.name()));
    }

    private static Config load() {
        try {
            Config c = GSON.fromJson(Files.readString(FILE), Config.class);
            if (c != null) return c;
        } catch (NoSuchFileException e) {
            // first start
        } catch (Exception e) {
            try { Files.copy(FILE, FILE.resolveSibling("kahzoo.json.bak"), StandardCopyOption.REPLACE_EXISTING); } catch (Exception ignored) {}
        }
        return new Config();
    }
    private static void save() {
        try { Files.writeString(FILE, GSON.toJson(cfg)); } catch (Exception e) { status = "Could not save settings"; }
    }

    private static void tick(Minecraft mc) {
        if (mc.player == null) return;
        var effect = mc.player.getEffect(MobEffects.NIGHT_VISION);
        if (cfg.fullbright && effect == null) {
            mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0, false, false, false));
        } else if (!cfg.fullbright && effect != null && effect.isInfiniteDuration() && !effect.isVisible()) {
            mc.player.removeEffect(MobEffects.NIGHT_VISION);
        }
        if (++clock % 5 == 0) drawLines(mc);
        if (wait > 0) wait--;
        else if (!outbox.isEmpty()) { mc.player.connection.sendCommand(outbox.poll()); wait = 40; }
    }

    // Colored vertical line at each nearby waypoint, visible only on this screen
    private static void drawLines(Minecraft mc) {
        if (mc.level == null) return;
        String here = world(), dim = mc.level.dimension().identifier().getPath();
        for (Waypoint w : cfg.waypoints) {
            if (!here.equals(w.world) || !dim.equals(w.dim)) continue;
            double dx = w.x + 0.5 - mc.player.getX(), dz = w.z + 0.5 - mc.player.getZ();
            if (dx * dx + dz * dz > 128 * 128) continue;
            var dust = new DustParticleOptions(COLORS[Math.floorMod(w.color, COLORS.length)], 1.5f);
            for (double h = 0; h <= 30; h += 0.5) mc.level.addParticle(dust, true, true, w.x + 0.5, w.y + h, w.z + 0.5, 0, 0, 0);
        }
    }

    // ---- friends, carried by hidden /msg lines: KZ1|type|sender|data ----
    private static String key(String name) { return world() + "|" + name.toLowerCase(Locale.ROOT); }
    private static void post(String name, String type, String data) {
        String command = "msg " + name + " KZ1|" + type + "|" + Minecraft.getInstance().getUser().getName() + data;
        outbox.add(command.substring(0, Math.min(250, command.length())));
    }

    // Returns true when the line belongs to the mod and must be hidden from chat
    private static boolean receive(String line, String sender) {
        Minecraft mc = Minecraft.getInstance();
        int at = line.indexOf("KZ1|");
        if (at < 0 || mc.player == null) return false;
        String[] p = line.substring(at).split("\\|", 4);
        if (p.length < 3 || !p[1].matches("[RAJMW]") || !p[2].matches("\\.?\\w{1,16}")) return false;
        String from = p[2], me = mc.getUser().getName();
        if (from.equalsIgnoreCase(me)) return true; // echo of our own message
        if (sender == null) {
            // the first online player named before the code must be the claimed sender
            Matcher words = Pattern.compile("\\.?\\w+").matcher(line.substring(0, at));
            while (words.find() && sender == null) {
                String word = words.group();
                if (!word.equalsIgnoreCase(me) && mc.player.connection.getPlayerInfo(word) != null) sender = word;
            }
        }
        if (!from.equalsIgnoreCase(sender)) return false;
        String k = key(from), data = p.length > 3 ? p[3] : "";
        boolean friend = cfg.friends.contains(k);
        if (p[1].equals("R")) {
            if (friend) post(from, "A", "");
            else { cfg.incoming.add(k); notice(from + " sent a friend request - press K"); }
        } else if (p[1].equals("A") && cfg.sent.remove(k)) {
            cfg.friends.add(k);
            notice(from + " accepted your request");
        } else if (p[1].equals("J") && cfg.sent.remove(k)) {
            notice(from + " rejected your request");
        } else if (p[1].equals("M") && friend) {
            log(k, from + ": " + data);
            notice("New message from " + from + " - press K");
        } else if (p[1].equals("W") && friend) {
            String[] d = data.split("\\|", 6);
            try {
                Waypoint w = new Waypoint();
                w.x = Integer.parseInt(d[0]); w.y = Integer.parseInt(d[1]); w.z = Integer.parseInt(d[2]);
                w.dim = d[3]; w.color = Integer.parseInt(d[4]); w.name = d[5]; w.world = world();
                cfg.offers.put(k, w);
                notice(from + " shared a waypoint - press K");
            } catch (RuntimeException e) {
                return true;
            }
        }
        save();
        if (mc.screen instanceof Menu menu) menu.rebuildWidgets();
        return true;
    }
    // Small text above the hotbar, never in the chat
    private static void notice(String text) {
        status = text;
        Minecraft.getInstance().player.displayClientMessage(Component.literal(text), true);
    }
    private static void log(String k, String text) {
        List<String> list = cfg.chats.computeIfAbsent(k, x -> new ArrayList<>());
        list.add(text);
        while (list.size() > 50) list.remove(0);
    }

    // ---- screen ----
    public Menu() { super(Component.literal("Kahzoo's Mini Client")); }
    private int left() { return width / 2 - 150; }
    private int top() { return height / 2 - 100; }
    private int row(int i) { return top() + 62 + i * 20; }

    private void button(String text, int x, int y, int w, Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(text), b -> action.run()).bounds(left() + x, y, w, 18).build());
    }
    private EditBox box(String hint, String value, int y, int w, Consumer<String> change) {
        EditBox e = new EditBox(font, left() + 92, y, w, 18, Component.literal(hint));
        e.setMaxLength(200);
        e.setValue(value);
        e.setHint(Component.literal(hint));
        e.setResponder(change);
        return addRenderableWidget(e);
    }
    private static String world() {
        var server = Minecraft.getInstance().getCurrentServer();
        if (server != null) return server.ip;
        var local = Minecraft.getInstance().getSingleplayerServer();
        return local == null ? "" : local.getWorldData().getLevelName();
    }
    private void pager(int size) {
        if (page * 5 >= size) page = 0;
        if (size > 5) button("Next page", 92, row(5), 80, () -> { page = (page + 1) * 5 >= size ? 0 : page + 1; rebuildWidgets(); });
    }

    @Override protected void init() {
        for (int i = 0; i < TABS.length; i++) {
            int n = i;
            button(TABS[i], 8, top() + 44 + i * 24, 76, () -> { sharing = null; tab = n; page = 0; rebuildWidgets(); });
        }
        if (tab == 1) friendsTab();
        if (tab == 2) button("Fullbright: " + (cfg.fullbright ? "ON" : "OFF"), 92, row(0), 130,
            () -> { cfg.fullbright = !cfg.fullbright; save(); rebuildWidgets(); });
        if (tab == 3) waypointsTab();
        if (tab == 4 && chatName != null) {
            box("Message", msgDraft, row(5), 156, v -> msgDraft = v).setMaxLength(180);
            button("Send", 252, row(5), 40, () -> {
                if (msgDraft.isBlank() || !cfg.friends.contains(key(chatName))) return;
                post(chatName, "M", "|" + msgDraft.trim());
                log(key(chatName), "You: " + msgDraft.trim());
                msgDraft = "";
                save();
                rebuildWidgets();
            });
        }
        if (tab == 5) settingsTab();
    }

    private void friendsTab() {
        box("Player name", nameDraft, row(0), 130, v -> nameDraft = v);
        button("Add", 226, row(0), 66, () -> {
            String name = nameDraft.trim();
            var info = Minecraft.getInstance().player.connection.getPlayerInfo(name);
            if (!name.matches("\\.?\\w{1,16}") || info == null) { status = "That player is not online here"; return; }
            cfg.sent.add(key(name));
            post(name, "R", "");
            status = "Request sent to " + name;
            nameDraft = "";
            save();
            rebuildWidgets();
        });
        String here = world() + "|";
        List<String[]> list = new ArrayList<>();
        for (String k : cfg.incoming) if (k.startsWith(here)) list.add(new String[]{"R", k});
        for (String k : cfg.offers.keySet()) if (k.startsWith(here)) list.add(new String[]{"W", k});
        for (String k : cfg.friends) if (k.startsWith(here)) list.add(new String[]{"F", k});
        pager(list.size());
        for (int i = page * 5, r = 1; i < list.size() && r <= 4; i++, r++) {
            String type = list.get(i)[0], k = list.get(i)[1], name = k.substring(here.length());
            if (type.equals("R")) {
                button(name + " wants to add you", 92, row(r), 106, () -> {});
                button("Accept", 200, row(r), 46, () -> { cfg.incoming.remove(k); cfg.friends.add(k); post(name, "A", ""); save(); rebuildWidgets(); });
                button("Reject", 248, row(r), 44, () -> { cfg.incoming.remove(k); post(name, "J", ""); save(); rebuildWidgets(); });
            } else if (type.equals("W")) {
                button(name + ": " + cfg.offers.get(k).name, 92, row(r), 106, () -> {});
                button("Accept", 200, row(r), 46, () -> { cfg.waypoints.add(cfg.offers.remove(k)); save(); rebuildWidgets(); });
                button("Reject", 248, row(r), 44, () -> { cfg.offers.remove(k); save(); rebuildWidgets(); });
            } else {
                boolean online = Minecraft.getInstance().player.connection.getPlayerInfo(name) != null;
                button(name + (online ? " (online)" : " (offline)"), 92, row(r), 150, () -> {});
                button(sharing == null ? "Chat" : "Send", 246, row(r), 46, () -> {
                    chatName = name;
                    if (sharing != null) {
                        Waypoint w = sharing;
                        sharing = null;
                        post(name, "W", "|" + w.x + "|" + w.y + "|" + w.z + "|" + w.dim + "|" + w.color + "|" + w.name);
                        status = "Waypoint sent to " + name;
                    } else {
                        msgDraft = "";
                        tab = 4;
                    }
                    rebuildWidgets();
                });
            }
        }
    }

    private void waypointsTab() {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String here = world();
        box("Waypoint name", nameDraft, row(0), 86, v -> nameDraft = v);
        button(COLOR_NAMES[newColor], 180, row(0), 44, () -> { newColor = (newColor + 1) % COLORS.length; rebuildWidgets(); });
        button("Add here", 226, row(0), 66, () -> {
            Waypoint w = new Waypoint();
            w.name = nameDraft.isBlank() ? "Waypoint " + (cfg.waypoints.size() + 1) : nameDraft.trim();
            w.x = mc.player.blockPosition().getX();
            w.y = mc.player.blockPosition().getY();
            w.z = mc.player.blockPosition().getZ();
            w.dim = mc.level.dimension().identifier().getPath();
            w.world = here;
            w.color = newColor;
            cfg.waypoints.add(w);
            nameDraft = "";
            save();
            rebuildWidgets();
        });
        List<Waypoint> list = cfg.waypoints.stream().filter(w -> here.equals(w.world)).toList();
        pager(list.size());
        for (int i = page * 5, r = 1; i < list.size() && r <= 4; i++, r++) {
            Waypoint w = list.get(i);
            String where = w.name + " (" + COLOR_NAMES[Math.floorMod(w.color, COLORS.length)] + ") " + w.x + " " + w.y + " " + w.z + " " + w.dim;
            button(where, 92, row(r), 138, () -> {});
            button("Share", 234, row(r), 38, () -> { sharing = w; tab = 1; page = 0; status = "Pick a friend to send " + w.name; rebuildWidgets(); });
            button("X", 274, row(r), 18, () -> { cfg.waypoints.remove(w); save(); rebuildWidgets(); });
        }
    }

    private void settingsTab() {
        button("Theme: " + (cfg.light ? "Light" : "Dark"), 92, row(0), 130, () -> { cfg.light = !cfg.light; save(); rebuildWidgets(); });
        button("Change accent color", 92, row(1), 130, () -> { cfg.accent = (cfg.accent + 1) % ACCENTS.length; save(); });
        button("Background: " + (cfg.solid ? "Solid" : "See-through"), 92, row(2), 130, () -> { cfg.solid = !cfg.solid; save(); rebuildWidgets(); });
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = left(), y = top(), accent = ACCENTS[Math.floorMod(cfg.accent, ACCENTS.length)];
        int text = cfg.light ? 0xFF15131C : 0xFFE5E5E5;
        g.fill(x, y, x + 300, y + 200, (cfg.solid ? 0xF2000000 : 0xA0000000) | (cfg.light ? 0xECEAF4 : 0x121018));
        g.fill(x, y + 36, x + 300, y + 38, accent);
        g.blit(RenderPipelines.GUI_TEXTURED, LOGO, x + 8, y + 6, 0f, 0f, 26, 26, 512, 512, 512, 512);
        g.drawString(font, "Kahzoo's Mini Client", x + 40, y + 15, text);
        g.drawString(font, TABS[tab] + (tab == 4 && chatName != null ? ": " + chatName : ""), x + 92, y + 46, accent);
        if (tab == 0) g.drawString(font, "Welcome! Press K to close.", x + 92, y + 66, text);
        if (tab == 1) g.drawString(font, font.plainSubstrByWidth(status, 200), x + 92, y + 187, text);
        if (tab == 4) {
            if (chatName == null) g.drawString(font, "Pick a friend in Friends.", x + 92, y + 66, text);
            else {
                List<String> log = cfg.chats.getOrDefault(key(chatName), List.of());
                for (int i = Math.max(0, log.size() - 9), line = 0; i < log.size(); i++, line++)
                    g.drawString(font, font.plainSubstrByWidth(log.get(i), 200), x + 92, y + 60 + line * 11, text);
            }
        }
        super.render(g, mouseX, mouseY, delta);
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (!(getFocused() instanceof EditBox) && Client.open.matches(event)) { onClose(); return true; }
        return super.keyPressed(event);
    }
    @Override public boolean isPauseScreen() { return false; }
}
