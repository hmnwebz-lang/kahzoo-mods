package kahzoo;

import com.google.gson.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public class Menu extends Screen {
    static class Waypoint { String name, dim, world; int x, y, z, color; }
    static class Config {
        boolean fullbright, light, solid = true;
        int accent;
        String url = "";
        List<Waypoint> waypoints = new ArrayList<>();
        List<String> rejected = new ArrayList<>();
    }
    private static final Identifier LOGO = Identifier.fromNamespaceAndPath("kahzoo", "textures/logo.png");
    private static final String[] TABS = {"Home", "Friends", "Modules", "Waypoints", "Chat", "Settings"};
    private static final int[] ACCENTS = {0xFF8B5CF6, 0xFF06B6D4, 0xFFEC4899, 0xFF22C55E};
    private static final int[] COLORS = {0xFF3333, 0x33FF55, 0x3388FF, 0xFFEE33, 0xBB55FF, 0xFFFFFF};
    private static final String[] COLOR_NAMES = {"Red", "Green", "Blue", "Yellow", "Purple", "White"};
    private static int newColor, clock;
    private static String sharedKey;
    private static final Gson GSON = new Gson();
    private static final HttpClient HTTP = HttpClient.newHttpClient();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("kahzoo.json");
    private static final Config cfg = load();
    private static String token, status = "Not signed in", chatId, chatName = "", nameDraft = "", msgDraft = "";
    private static JsonObject friends = new JsonObject();
    private static JsonArray messages = new JsonArray();
    private static int tab, page, ticks;
    private static Waypoint sharing;

    static { ClientTickEvents.END_CLIENT_TICK.register(Menu::tick); }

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
        if (token != null && ++ticks % 100 == 0) refresh();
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

    // ---- server ----
    private static void send(String method, String path, JsonObject body, Consumer<JsonObject> ok) {
        try {
            URI uri = URI.create(cfg.url + path);
            boolean local = "localhost".equals(uri.getHost()) || "127.0.0.1".equals(uri.getHost());
            if (!"https".equals(uri.getScheme()) && !local) { status = "Server address must start with https://"; return; }
            var request = HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + token)
                .method(method, HttpRequest.BodyPublishers.ofString(body == null ? "" : body.toString())).build();
            HTTP.sendAsync(request, HttpResponse.BodyHandlers.ofString()).whenComplete((res, error) -> Minecraft.getInstance().execute(() -> {
                try {
                    if (error != null) { status = "Cannot reach server"; return; }
                    JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
                    if (res.statusCode() == 200) { ok.accept(json); return; }
                    if (res.statusCode() == 401) token = null;
                    status = json.has("error") ? json.get("error").getAsString() : "Server error";
                } catch (Exception e) { status = "Bad server reply"; }
            }));
        } catch (Exception e) { status = "Bad server address"; }
    }
    private static JsonObject obj(String key, String value) {
        JsonObject o = new JsonObject();
        o.addProperty(key, value);
        return o;
    }
    private static void signIn() {
        status = "Signing in...";
        token = null;
        send("POST", "/auth/challenge", null, challenge -> {
            String id = challenge.get("serverId").getAsString();
            Minecraft mc = Minecraft.getInstance();
            var user = mc.getUser();
            new Thread(() -> {
                try {
                    // Prefixed and hashed, so this login cannot be replayed against a real game server
                    byte[] digest = MessageDigest.getInstance("SHA-1").digest(("kahzoo:" + id).getBytes(StandardCharsets.UTF_8));
                    mc.services().sessionService().joinServer(user.getProfileId(), user.getAccessToken(), HexFormat.of().formatHex(digest));
                    mc.execute(() -> {
                        JsonObject body = obj("serverId", id);
                        body.addProperty("name", user.getName());
                        send("POST", "/auth/verify", body, r -> { token = r.get("token").getAsString(); status = "Signed in"; refresh(); });
                    });
                } catch (Exception e) {
                    mc.execute(() -> status = "Minecraft sign-in failed");
                }
            }).start();
        });
    }
    private static void redraw() {
        if (Minecraft.getInstance().screen instanceof Menu menu) menu.rebuildWidgets();
    }
    private static void refresh() {
        send("GET", "/friends", null, r -> { if (!r.equals(friends)) { friends = r; redraw(); } });
        if (chatId != null) {
            String id = chatId;
            int after = messages.isEmpty() ? 0 : messages.get(messages.size() - 1).getAsJsonObject().get("id").getAsInt();
            send("GET", "/messages?with=" + id + "&after=" + after, null, r -> {
                if (!id.equals(chatId)) return;
                int before = messages.size();
                for (JsonElement m : r.getAsJsonArray("messages")) {
                    int n = m.getAsJsonObject().get("id").getAsInt();
                    if (messages.isEmpty() || n > messages.get(messages.size() - 1).getAsJsonObject().get("id").getAsInt()) messages.add(m);
                }
                if (messages.size() != before) redraw();
            });
        }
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
        if (tab == 4 && chatId != null) {
            box("Message", msgDraft, row(5), 156, v -> msgDraft = v);
            Waypoint shared = shared();
            if (shared != null) {
                String key = sharedKey;
                button("Accept WP", 172, top() + 40, 62, () -> { cfg.waypoints.add(shared); save(); rebuildWidgets(); });
                button("Reject WP", 236, top() + 40, 60, () -> { cfg.rejected.add(key); save(); rebuildWidgets(); });
            }
            button("Send", 252, row(5), 40, () -> {
                if (msgDraft.isBlank() || token == null) return;
                JsonObject body = obj("to", chatId);
                body.addProperty("text", msgDraft);
                send("POST", "/messages", body, r -> { msgDraft = ""; refresh(); redraw(); });
            });
        }
        if (tab == 5) settingsTab();
    }

    // Latest waypoint the open friend sent, unless it is already saved
    private static Waypoint shared() {
        for (int i = messages.size() - 1; i >= 0; i--) {
            JsonObject m = messages.get(i).getAsJsonObject();
            String[] p = m.get("text").getAsString().split("\\|", 8);
            if (!m.get("from").getAsString().equals(chatId) || p.length != 8 || !p[0].equals("Waypoint")) continue;
            try {
                Waypoint w = new Waypoint();
                w.x = Integer.parseInt(p[1]); w.y = Integer.parseInt(p[2]); w.z = Integer.parseInt(p[3]);
                w.dim = p[4]; w.world = p[5]; w.color = Integer.parseInt(p[6]); w.name = p[7];
                sharedKey = cfg.url + "#" + m.get("id").getAsInt();
                if (cfg.rejected.contains(sharedKey)) continue;
                boolean saved = cfg.waypoints.stream().anyMatch(o -> o.x == w.x && o.y == w.y && o.z == w.z
                    && Objects.equals(o.dim, w.dim) && Objects.equals(o.world, w.world));
                if (saved) continue;
                return w;
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return null;
    }

    private void friendsTab() {
        if (token == null) { button("Sign in", 92, row(1), 80, Menu::signIn); return; }
        box("Player name", nameDraft, row(0), 130, v -> nameDraft = v);
        button("Add", 226, row(0), 66, () -> send("POST", "/friends/request", obj("name", nameDraft.trim()),
            r -> { status = "Request sent"; nameDraft = ""; redraw(); }));
        List<JsonObject> list = new ArrayList<>();
        for (String key : new String[]{"incoming", "friends"}) {
            if (!friends.has(key)) continue;
            for (JsonElement e : friends.getAsJsonArray(key)) {
                JsonObject o = e.getAsJsonObject().deepCopy();
                o.addProperty("request", key.equals("incoming"));
                list.add(o);
            }
        }
        pager(list.size());
        for (int i = page * 5, r = 1; i < list.size() && r <= 4; i++, r++) {
            JsonObject f = list.get(i);
            String id = f.get("id").getAsString(), name = f.get("name").getAsString();
            if (f.get("request").getAsBoolean()) {
                button(name + "?", 92, row(r), 100, () -> {});
                button("Accept", 196, row(r), 46, () -> send("POST", "/friends/accept", obj("id", id), x -> refresh()));
                button("Reject", 246, row(r), 46, () -> send("POST", "/friends/reject", obj("id", id), x -> refresh()));
            } else {
                button(name + (f.get("online").getAsBoolean() ? " (online)" : " (offline)"), 92, row(r), 150, () -> {});
                button(sharing == null ? "Chat" : "Send", 246, row(r), 46, () -> {
                    chatId = id; chatName = name; messages = new JsonArray(); msgDraft = ""; tab = 4;
                    if (sharing != null) {
                        Waypoint w = sharing;
                        sharing = null;
                        JsonObject body = obj("to", id);
                        body.addProperty("text", "Waypoint|" + w.x + "|" + w.y + "|" + w.z + "|" + w.dim + "|" + w.world + "|" + w.color + "|" + w.name);
                        send("POST", "/messages", body, x -> refresh());
                    }
                    refresh(); rebuildWidgets();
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
        box("https://your-server", cfg.url, row(3), 200, v -> {
            cfg.url = v.trim().replaceAll("/+$", "");
            token = null;
            friends = new JsonObject();
            chatId = null;
            save();
        });
        button("Sign in", 92, row(4), 80, Menu::signIn);
    }

    @Override public void render(GuiGraphics g, int mouseX, int mouseY, float delta) {
        int x = left(), y = top(), accent = ACCENTS[Math.floorMod(cfg.accent, ACCENTS.length)];
        int text = cfg.light ? 0xFF15131C : 0xFFE5E5E5;
        g.fill(x, y, x + 300, y + 200, (cfg.solid ? 0xF2000000 : 0xA0000000) | (cfg.light ? 0xECEAF4 : 0x121018));
        g.fill(x, y + 36, x + 300, y + 38, accent);
        g.blit(RenderPipelines.GUI_TEXTURED, LOGO, x + 8, y + 6, 0f, 0f, 26, 26, 512, 512, 512, 512);
        g.drawString(font, "Kahzoo's Mini Client", x + 40, y + 15, text);
        g.drawString(font, TABS[tab] + (tab == 4 && chatId != null ? ": " + chatName : ""), x + 92, y + 46, accent);
        if (tab == 0) g.drawString(font, "Welcome! Press K to close.", x + 92, y + 66, text);
        if (tab == 1 || tab == 5) g.drawString(font, font.plainSubstrByWidth(status, 200), x + 92, y + 187, text);
        if (tab == 4) {
            if (chatId == null) g.drawString(font, "Pick a friend in Friends.", x + 92, y + 66, text);
            int line = 0;
            for (int i = Math.max(0, messages.size() - 9); i < messages.size(); i++, line++) {
                JsonObject m = messages.get(i).getAsJsonObject();
                String who = m.get("from").getAsString().equals(chatId) ? chatName : "You";
                g.drawString(font, font.plainSubstrByWidth(who + ": " + m.get("text").getAsString(), 200), x + 92, y + 60 + line * 11, text);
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
