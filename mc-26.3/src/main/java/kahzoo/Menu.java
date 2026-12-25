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
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.DeltaTracker;
import kahzoo.mixin.AvatarAccessor;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Player;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.world.phys.Vec3;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;

public class Menu extends Screen {
    static class Waypoint { String name, dim, world; int x, y, z, color; boolean death; long expires; }
    static class Config {
        boolean fullbright, light, solid = true;
        boolean deathPoint, lowHealth, crosshair;
        int accent, deathColor;
        boolean emoteWheel;
        int emoteKey = InputConstants.KEY_G, badgeLift = 75, badgeGap;
        int deathMinutes, hearts = 3, shape, crossColor = 5, crossSize = 2;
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
    private static int newColor, wait;
    private static final Gson GSON = new Gson();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("kahzoo-26.json");
    private static final Config cfg = load();
    private static String status = "", chatName, nameDraft = "", msgDraft = "";
    private static final Deque<String> outbox = new ArrayDeque<>();
    private static int tab, page;
    private static Waypoint sharing;
    private static int module = -1;
    private static boolean wasDead, nightVisionAdded;
    private static int emote, chatScroll, playing = -1;
    private static long playingSince, sentSince;
    private static boolean sentPlaying;
    private static Relay relay;
    private static String relayRoom;
    private static final Map<UUID, long[]> remote = new HashMap<>();
    private static boolean choosingKey, emoteKeyWasDown, copied;
    private static final List<String> clickLines = new ArrayList<>();
    private static final String[] EMOTES = {"Wave", "Dance", "Griddy", "67", "Cheer", "Dab", "Salute", "Shrug",
        "Clap", "Jumping jacks", "Floss", "Zombie", "Robot", "Flex", "Point", "T-pose",
        "Facepalm", "Helicopter", "Air sit", "Moonwalk", "Headbang", "Superhero", "Praise", "Swim",
        "Orange Justice", "Take the L", "Rickroll", "Disco", "Gangnam", "Macarena", "Carlton", "Chicken", "Air guitar"};
    private static byte[] iconBytes;
    private static boolean iconOk;
    private static final Identifier ICON = Identifier.fromNamespaceAndPath("kahzoo", "server_icon");
    private static final String[] MODULES = {"Fullbright", "Death waypoint", "Low health alert", "Custom crosshair", "Emote wheel"};
    private static final String[] SHAPES = {"Cross", "Dot", "Square", "X shape"};

    // Called once at startup so requests are caught before the menu is first opened
    static void register() {
        ClientTickEvents.END_CLIENT_TICK.register(Menu::tick);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("kahzoo", "waypoints"), Menu::drawHud);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("kahzoo", "health"), Menu::drawHealthWarning);
        HudElementRegistry.addLast(Identifier.fromNamespaceAndPath("kahzoo", "badges"), Menu::drawBadges);
        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, vanilla -> (g, delta) -> {
            if (cfg.crosshair && Minecraft.getInstance().options.getCameraType().isFirstPerson()) drawCrosshair(g);
            else vanilla.extractRenderState(g, delta);
        });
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
            try { Files.copy(FILE, FILE.resolveSibling("kahzoo-26.json.bak"), StandardCopyOption.REPLACE_EXISTING); } catch (Exception ignored) {}
        }
        return new Config();
    }
    private static void save() {
        try { Files.writeString(FILE, GSON.toJson(cfg)); } catch (Exception e) { status = "Could not save settings"; }
    }

    private static void tick(Minecraft mc) {
        share(mc);
        if (mc.player == null) return;
        if (cfg.fullbright) {
            if (mc.player.getEffect(MobEffects.NIGHT_VISION) == null) {
                mc.player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, MobEffectInstance.INFINITE_DURATION, 0, false, false, false));
                nightVisionAdded = true;
            }
        } else if (nightVisionAdded) {
            var effect = mc.player.getEffect(MobEffects.NIGHT_VISION);
            if (effect != null && effect.isInfiniteDuration() && !effect.isVisible()) mc.player.removeEffect(MobEffects.NIGHT_VISION);
            nightVisionAdded = false;
        }
        boolean keyDown = InputConstants.isKeyDown(mc.getWindow(), cfg.emoteKey);
        if (cfg.emoteWheel && keyDown && !emoteKeyWasDown && mc.gui.screen() == null) mc.gui.setScreen(new Wheel());
        emoteKeyWasDown = keyDown;
        // an emote is only for show: any action ends it
        var o = mc.options;
        if (playing >= 0 && (!cfg.emoteWheel || System.currentTimeMillis() - playingSince > 10000 || mc.player.hurtTime > 0
                || o.keyUp.isDown() || o.keyDown.isDown() || o.keyLeft.isDown() || o.keyRight.isDown()
                || o.keyJump.isDown() || o.keyShift.isDown() || o.keyAttack.isDown() || o.keyUse.isDown())) playing = -1;
        boolean dead = mc.player.isDeadOrDying();
        if (dead && !wasDead && cfg.deathPoint) addDeathPoint(mc);
        wasDead = dead;
        long now = System.currentTimeMillis();
        if (cfg.waypoints.removeIf(w -> w.expires > 0 && w.expires < now)) save();
        if (wait > 0) wait--;
        else if (!outbox.isEmpty()) { mc.player.connection.sendCommand(outbox.poll()); wait = 40; }
    }

    private static void addDeathPoint(Minecraft mc) {
        Waypoint w = new Waypoint();
        w.name = "Death";
        w.x = mc.player.blockPosition().getX();
        w.y = mc.player.blockPosition().getY();
        w.z = mc.player.blockPosition().getZ();
        w.dim = mc.level.dimension().identifier().getPath();
        w.world = world();
        w.color = cfg.deathColor;
        w.death = true;
        w.expires = cfg.deathMinutes == 0 ? 0 : System.currentTimeMillis() + cfg.deathMinutes * 60000L;
        cfg.waypoints.removeIf(o -> o.death && w.world.equals(o.world));
        cfg.waypoints.add(0, w);
        save();
    }

    // Has the mod: sends the marker, or completed a friend request with you
    private static boolean usesMod(Player player) {
        return (player.getEntityData().get(AvatarAccessor.kahzoo$skinParts()) & 0x80) != 0
            || cfg.friends.contains(key(player.getGameProfile().name()));
    }

    // Players whose real name tag got the badge recently; the drawn icon is only a backup for the rest
    private static final Map<UUID, Long> tagged = new HashMap<>();
    public static boolean tagBadge(Player player) {
        var me = Minecraft.getInstance().player;
        if (me == null || (!player.getUUID().equals(me.getUUID()) && !usesMod(player))) return false;
        tagged.put(player.getUUID(), System.currentTimeMillis());
        return true;
    }

    // Drawn above the head, only for players you can actually see (never through walls)
    private static void drawBadges(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson()) return;
        float partial = delta.getGameTimeDeltaPartialTick(true);
        Vec3 eye = mc.player.getEyePosition(partial);
        double yaw = Math.toRadians(mc.player.getViewYRot(partial)), pitch = Math.toRadians(mc.player.getViewXRot(partial));
        Vec3 forward = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 up = right.cross(forward);
        double focal = g.guiHeight() / 2.0 / Math.tan(Math.toRadians(mc.options.fov().get()) / 2);
        for (Player other : mc.level.players()) {
            if (other == mc.player || other.isInvisible() || other.isDiscrete() || !usesMod(other)) continue;
            if (System.currentTimeMillis() - tagged.getOrDefault(other.getUUID(), 0L) < 500) continue;
            // name tags are 0.025 blocks per font pixel and centred above the player
            double side = (mc.font.width(other.getGameProfile().name()) / 2.0 + 5 + cfg.badgeGap) * 0.025;
            Vec3 d = other.getPosition(partial).add(0, other.getBbHeight() + cfg.badgeLift / 100.0, 0)
                .add(right.scale(side)).subtract(eye);
            double z = d.dot(forward);
            if (z < 0.5 || d.length() > 48 || !mc.player.hasLineOfSight(other)) continue;
            int size = (int) Math.max(4, Math.min(40, focal * 0.19 / z));
            int x = (int) (g.guiWidth() / 2.0 + d.dot(right) / z * focal);
            int y = (int) (g.guiHeight() / 2.0 - d.dot(up) / z * focal) - size / 2;
            g.blit(RenderPipelines.GUI_TEXTURED, LOGO, x, y, 64f, 64f, size, size, 384, 384, 512, 512);
        }
    }

    private static void drawHealthWarning(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (!cfg.lowHealth || mc.player == null || mc.options.hideGui || mc.player.isCreative() || mc.player.isSpectator()) return;
        float health = mc.player.getHealth();
        if (health <= 0 || health > cfg.hearts * 2) return;
        int wide = g.guiWidth(), high = g.guiHeight(), red = 0x99FF0000;
        g.fill(0, 0, wide, 4, red);
        g.fill(0, high - 4, wide, high, red);
        g.fill(0, 4, 4, high - 4, red);
        g.fill(wide - 4, 4, wide, high - 4, red);
        g.text(mc.font, "LOW HEALTH", (wide - mc.font.width("LOW HEALTH")) / 2, high / 2 + 16, 0xFFFF4444);
    }

    private static void drawCrosshair(GuiGraphicsExtractor g) {
        if (Minecraft.getInstance().options.hideGui) return;
        int x = g.guiWidth() / 2, y = g.guiHeight() / 2, r = 2 + cfg.crossSize * 2;
        int c = 0xFF000000 | COLORS[Math.floorMod(cfg.crossColor, COLORS.length)];
        if (cfg.shape == 0) {
            g.fill(x - r, y, x + r + 1, y + 1, c);
            g.fill(x, y - r, x + 1, y + r + 1, c);
        } else if (cfg.shape == 1) {
            g.fill(x - cfg.crossSize, y - cfg.crossSize, x + cfg.crossSize, y + cfg.crossSize, c);
        } else if (cfg.shape == 2) {
            g.fill(x - r, y - r, x + r + 1, y - r + 1, c);
            g.fill(x - r, y + r, x + r + 1, y + r + 1, c);
            g.fill(x - r, y - r, x - r + 1, y + r + 1, c);
            g.fill(x + r, y - r, x + r + 1, y + r + 1, c);
        } else {
            for (int i = -r; i <= r; i++) {
                g.fill(x + i, y + i, x + i + 1, y + i + 1, c);
                g.fill(x + i, y - i, x + i + 1, y - i + 1, c);
            }
        }
    }

    // Waypoints are drawn on the screen itself, so distance and walls do not hide them
    private static void drawHud(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || mc.options.hideGui || !mc.options.getCameraType().isFirstPerson()) return;
        float partial = delta.getGameTimeDeltaPartialTick(true);
        Vec3 eye = mc.player.getEyePosition(partial);
        double yaw = Math.toRadians(mc.player.getViewYRot(partial)), pitch = Math.toRadians(mc.player.getViewXRot(partial));
        Vec3 forward = new Vec3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
        Vec3 right = new Vec3(-Math.cos(yaw), 0, -Math.sin(yaw));
        Vec3 up = right.cross(forward);
        int wide = g.guiWidth(), high = g.guiHeight();
        double focal = high / 2.0 / Math.tan(Math.toRadians(mc.options.fov().get()) / 2);
        String here = world(), dim = mc.level.dimension().identifier().getPath();
        for (Waypoint w : cfg.waypoints) {
            if (!here.equals(w.world) || !dim.equals(w.dim)) continue;
            int color = 0xFF000000 | COLORS[Math.floorMod(w.color, COLORS.length)];
            Vec3 base = new Vec3(w.x + 0.5, w.y, w.z + 0.5).subtract(eye);
            double distance = base.length();
            Vec3 a = new Vec3(base.dot(right), base.dot(up), base.dot(forward));
            Vec3 rise = new Vec3(0, Math.max(256, distance), 0);
            Vec3 b = a.add(rise.dot(right), rise.dot(up), rise.dot(forward));
            Vec3 from = a, to = b;
            if (from.z < 0.1 && to.z > 0.1) from = from.lerp(to, (0.1 - from.z) / (to.z - from.z));
            if (to.z < 0.1 && from.z > 0.1) to = to.lerp(from, (0.1 - to.z) / (from.z - to.z));
            if (from.z >= 0.099 && to.z >= 0.099) {
                double x1 = wide / 2.0 + from.x / from.z * focal, y1 = high / 2.0 - from.y / from.z * focal;
                double x2 = wide / 2.0 + to.x / to.z * focal, y2 = high / 2.0 - to.y / to.z * focal;
                // keep only the part of the beam that is on screen
                double t0 = 0, t1 = 1, dx = x2 - x1, dy = y2 - y1;
                double[] edge = {-dx, dx, -dy, dy}, room = {x1, wide - x1, y1, high - y1};
                for (int k = 0; k < 4; k++) {
                    if (edge[k] == 0) { if (room[k] < 0) t1 = -1; continue; }
                    double t = room[k] / edge[k];
                    if (edge[k] < 0) t0 = Math.max(t0, t); else t1 = Math.min(t1, t);
                }
                if (t0 <= t1) {
                    int half = (int) Math.max(3, Math.min(10, focal * 0.5 / Math.max(0.1, a.z)));
                    int core = Math.max(1, half / 3);
                    double sx1 = x1 + dx * t0, sy1 = y1 + dy * t0, sx2 = x1 + dx * t1, sy2 = y1 + dy * t1;
                    boolean steep = Math.abs(sy2 - sy1) >= Math.abs(sx2 - sx1);
                    int steps = (int) Math.max(Math.abs(sx2 - sx1), Math.abs(sy2 - sy1)) + 1;
                    int glow = 0x50000000 | (color & 0xFFFFFF), solid = 0xD0000000 | (color & 0xFFFFFF);
                    for (int n = 0; n <= steps; n++) {
                        int x = (int) (sx1 + (sx2 - sx1) * n / steps), y = (int) (sy1 + (sy2 - sy1) * n / steps);
                        if (steep) {
                            g.fill(x - half, y, x + half, y + 1, glow);
                            g.fill(x - core, y, x + core, y + 1, solid);
                        } else {
                            g.fill(x, y - half, x + 1, y + half, glow);
                            g.fill(x, y - core, x + 1, y + core, solid);
                        }
                    }
                }
            }
            // name and distance stay at the screen edge when the waypoint is off screen
            String label = w.name + " - " + Math.round(distance) + " blocks";
            int half = mc.font.width(label) / 2;
            double sx, sy = high / 3.0;
            if (a.z > 0.1) {
                sx = wide / 2.0 + a.x / a.z * focal;
                sy = high / 2.0 - a.y / a.z * focal;
            } else {
                sx = a.x < 0 ? 0 : wide;
            }
            int lx = (int) Math.max(half + 2, Math.min(wide - half - 2, sx));
            int ly = (int) Math.max(2, Math.min(high - 60, sy));
            g.fill(lx - half - 2, ly - 2, lx + half + 2, ly + 10, 0x90000000);
            g.text(mc.font, label, lx - half, ly, color);
        }
    }

    // ---- friends, carried by hidden /msg lines: KZ1|type|sender|data ----
    private static String key(String name) { return world() + "|" + name.toLowerCase(Locale.ROOT); }
    private static void post(String name, String type, String data) {
        String command = "msg " + name + " KZ1|" + type + "|" + Minecraft.getInstance().getUser().getName() + data;
        outbox.add(command.substring(0, Math.min(250, command.length())));
    }

    // Badge: yourself and players who completed a friend request with this mod
    public static boolean badged(String name) {
        Minecraft mc = Minecraft.getInstance();
        return name.equalsIgnoreCase(mc.getUser().getName()) || cfg.friends.contains(key(name));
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
        if (mc.gui.screen() instanceof Menu menu) menu.rebuildWidgets();
        return true;
    }
    // Small text above the hotbar, never in the chat
    private static void notice(String text) {
        status = text;
        Minecraft.getInstance().player.sendOverlayMessage(Component.literal(text));
    }
    private static void log(String k, String text) {
        List<String> list = cfg.chats.computeIfAbsent(k, x -> new ArrayList<>());
        list.add(text);
        while (list.size() > 50) list.remove(0);
    }

    // ---- screen ----
    public Menu() {
        super(Component.literal("Kahzoo's Mini Client"));
        emote = (emote + 1 + new Random().nextInt(9)) % 10; // never the same twice in a row
    }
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
            button(TABS[i], 8, top() + 44 + i * 24, 76, () -> { sharing = null; module = -1; choosingKey = false; copied = false; tab = n; page = 0; rebuildWidgets(); });
        }
        if (tab == 1) friendsTab();
        if (tab == 2) modulesTab();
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

    // {emote, milliseconds since it started} for this player, or null
    public static long[] emoteFor(UUID id) {
        var me = Minecraft.getInstance().player;
        long now = System.currentTimeMillis();
        if (me != null && id.equals(me.getUUID())) return playing < 0 ? null : new long[]{playing, now - playingSince};
        long[] other = remote.get(id);
        return other == null || now - other[1] > 10000 ? null : new long[]{other[0], now - other[1]};
    }

    // Shared emotes go through a free public relay, only while the Emote wheel module is on
    private static void share(Minecraft mc) {
        String wanted = cfg.emoteWheel && mc.player != null ? Integer.toHexString(world().toLowerCase(Locale.ROOT).hashCode()) : null;
        if (!Objects.equals(wanted, relayRoom)) {
            if (relay != null) relay.close();
            relay = null;
            remote.clear();
            relayRoom = wanted;
            sentSince = 0;
            sentPlaying = false;
            if (wanted != null) relay = new Relay("broker.hivemq.com", 8883, true, wanted, mc.player.getUUID(),
                (id, emote) -> mc.execute(() -> {
                    if (mc.level == null || mc.level.getPlayerByUUID(id) == null) return;
                    if (emote < 0 || emote >= EMOTES.length) remote.remove(id);
                    else remote.put(id, new long[]{emote, System.currentTimeMillis()});
                }));
        }
        if (relay == null) return;
        if (playing >= 0 && playingSince != sentSince) {
            relay.publish(playing);
            sentSince = playingSince;
            sentPlaying = true;
        } else if (playing < 0 && sentPlaying) {
            relay.publish(-1);
            sentPlaying = false;
        }
    }

    static class Wheel extends Screen {
        private boolean released;
        Wheel() { super(Component.literal("Emotes")); }
        @Override public boolean keyReleased(KeyEvent event) {
            if (event.key() == cfg.emoteKey) released = true;
            return super.keyReleased(event);
        }
        @Override protected void init() {
            int columns = Math.max(3, Math.min(6, width / 82)), rows = (EMOTES.length + columns - 1) / columns;
            for (int i = 0; i < EMOTES.length; i++) {
                int id = i;
                int x = width / 2 - columns * 41 + (i % columns) * 82, y = height / 2 - rows * 10 + (i / columns) * 20;
                addRenderableWidget(Button.builder(Component.literal(EMOTES[id]), b -> {
                    playing = id;
                    playingSince = System.currentTimeMillis();
                    if (minecraft.options.getCameraType().isFirstPerson()) notice("Press F5 to see your emote");
                    onClose();
                }).bounds(x, y, 80, 18).build());
            }
        }
        @Override public boolean keyPressed(KeyEvent event) {
            if (event.key() == cfg.emoteKey) { if (released) onClose(); return true; }
            return super.keyPressed(event);
        }
        @Override public boolean isPauseScreen() { return false; }
    }

    private static boolean enabled(int i) {
        return switch (i) { case 0 -> cfg.fullbright; case 1 -> cfg.deathPoint; case 2 -> cfg.lowHealth; case 3 -> cfg.crosshair; default -> cfg.emoteWheel; };
    }
    private static void toggle(int i) {
        switch (i) {
            case 0 -> cfg.fullbright = !cfg.fullbright;
            case 1 -> cfg.deathPoint = !cfg.deathPoint;
            case 2 -> cfg.lowHealth = !cfg.lowHealth;
            case 3 -> cfg.crosshair = !cfg.crosshair;
            default -> cfg.emoteWheel = !cfg.emoteWheel;
        }
        save();
    }
    private static <T extends Comparable<T>> T next(List<T> options, T now) {
        return options.get((options.indexOf(now) + 1) % options.size());
    }
    private void setting(int r, String text, Runnable change) {
        button(text, 92, row(r), 200, () -> { change.run(); save(); rebuildWidgets(); });
    }
    private void modulesTab() {
        if (module < 0) {
            for (int i = 0; i < MODULES.length; i++) {
                int n = i;
                button(MODULES[i] + ": " + (enabled(i) ? "ON" : "OFF"), 92, row(i), 142, () -> { toggle(n); rebuildWidgets(); });
                if (i > 0) button("Edit", 238, row(i), 54, () -> { module = n; rebuildWidgets(); });
            }
            return;
        }
        if (module == 1) {
            setting(0, "Color: " + COLOR_NAMES[cfg.deathColor], () -> cfg.deathColor = (cfg.deathColor + 1) % COLORS.length);
            setting(1, "Stays: " + (cfg.deathMinutes == 0 ? "until deleted" : cfg.deathMinutes + " minutes"),
                () -> cfg.deathMinutes = next(List.of(0, 5, 15, 30, 60), cfg.deathMinutes));
        } else if (module == 2) {
            setting(0, "Warn at: " + cfg.hearts + " hearts", () -> cfg.hearts = cfg.hearts % 8 + 1);
        } else if (module == 4) {
            String keyName = InputConstants.Type.KEYSYM.getOrCreate(cfg.emoteKey).getDisplayName().getString();
            button(choosingKey ? "Press a key..." : "Wheel key: " + keyName, 92, row(0), 140, () -> { choosingKey = true; rebuildWidgets(); });
        } else {
            setting(0, "Shape: " + SHAPES[cfg.shape], () -> cfg.shape = (cfg.shape + 1) % SHAPES.length);
            setting(1, "Color: " + COLOR_NAMES[cfg.crossColor], () -> cfg.crossColor = (cfg.crossColor + 1) % COLORS.length);
            setting(2, "Size: " + cfg.crossSize, () -> cfg.crossSize = cfg.crossSize % 3 + 1);
        }
        button("Back", module == 4 ? 236 : 92, row(module == 4 ? 0 : 5), 56, () -> { module = -1; choosingKey = false; rebuildWidgets(); });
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
                    chatScroll = 0;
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
        button("Paste code", 196, row(5), 96, () -> {
            String[] p = mc.keyboardHandler.getClipboard().trim().split("\\|", 7);
            try {
                if (p.length != 7 || !p[0].equals("KZWP")) throw new IllegalArgumentException();
                Waypoint w = new Waypoint();
                w.x = Integer.parseInt(p[1]); w.y = Integer.parseInt(p[2]); w.z = Integer.parseInt(p[3]);
                w.dim = p[4]; w.color = Math.floorMod(Integer.parseInt(p[5]), COLORS.length);
                w.name = p[6].substring(0, Math.min(40, p[6].length())); w.world = here;
                cfg.waypoints.add(w);
                save();
                status = "Added " + w.name;
                rebuildWidgets();
            } catch (IllegalArgumentException e) {
                status = "No waypoint code copied";
            }
        });
        List<Waypoint> list = cfg.waypoints.stream().filter(w -> here.equals(w.world)).toList();
        pager(list.size());
        for (int i = page * 5, r = 1; i < list.size() && r <= 4; i++, r++) {
            Waypoint w = list.get(i);
            String where = w.name + " (" + COLOR_NAMES[Math.floorMod(w.color, COLORS.length)] + ") " + w.x + " " + w.y + " " + w.z + " " + w.dim;
            button(where, 92, row(r), 138, () -> {});
            button("Copy", 234, row(r), 38, () -> {
                mc.keyboardHandler.setClipboard("KZWP|" + w.x + "|" + w.y + "|" + w.z + "|" + w.dim + "|" + w.color + "|" + w.name);
                status = "Copied. Send it to your friend.";
            });
            button("X", 274, row(r), 18, () -> { cfg.waypoints.remove(w); save(); rebuildWidgets(); });
        }
    }

    private void settingsTab() {
        button("Badge height: " + cfg.badgeLift, 92, row(3), 130, () -> { cfg.badgeLift = next(List.of(35, 45, 55, 65, 70, 75, 80, 85, 95, 105), cfg.badgeLift); save(); rebuildWidgets(); });
        button("Badge side gap: " + cfg.badgeGap, 92, row(4), 130, () -> { cfg.badgeGap = next(List.of(-12, -6, 0, 6, 12, 18, 24), cfg.badgeGap); save(); rebuildWidgets(); });
        button("Theme: " + (cfg.light ? "Light" : "Dark"), 92, row(0), 130, () -> { cfg.light = !cfg.light; save(); rebuildWidgets(); });
        button("Change accent color", 92, row(1), 130, () -> { cfg.accent = (cfg.accent + 1) % ACCENTS.length; save(); });
        button("Background: " + (cfg.solid ? "Solid" : "See-through"), 92, row(2), 130, () -> { cfg.solid = !cfg.solid; save(); rebuildWidgets(); });
    }

    private void drawHome(GuiGraphicsExtractor g, int x, int y, int text) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        g.text(font, "Welcome, " + mc.getUser().getName() + "!", x + 92, y + 60, text);
        var info = mc.player.connection.getPlayerInfo(mc.player.getUUID());
        g.text(font, "FPS: " + mc.getFps(), x + 92, y + 82, text);
        g.text(font, "Ping: " + (info == null ? "?" : info.getLatency() + " ms"), x + 92, y + 94, text);
        var server = mc.getCurrentServer();
        g.text(font, "Playing on", x + 92, y + 116, text);
        if (server != null && loadIcon(mc, server.getIconBytes())) {
            g.blit(RenderPipelines.GUI_TEXTURED, ICON, x + 92, y + 128, 0f, 0f, 24, 24, 64, 64, 64, 64);
        } else {
            g.fill(x + 92, y + 128, x + 116, y + 152, 0xFF555566);
            g.text(font, "?", x + 101, y + 136, 0xFFFFFFFF);
        }
        String name = server != null ? server.ip : mc.getSingleplayerServer() != null ? world() : "Unknown server";
        g.text(font, font.plainSubstrByWidth(name, 88), x + 121, y + 136, text);
        long users = mc.level.players().stream().filter(o -> o != mc.player && usesMod(o)).count();
        g.text(font, "Mod users nearby: " + users, x + 92, y + 164, text);
        g.text(font, "Press K to close", x + 92, y + 184, text);
        drawEmote(g, mc, x + 248, y + 90);
    }

    private static boolean loadIcon(Minecraft mc, byte[] bytes) {
        if (bytes == null) return false;
        if (bytes != iconBytes) {
            iconBytes = bytes;
            try {
                NativeImage image = NativeImage.read(bytes);
                iconOk = image.getWidth() == 64 && image.getHeight() == 64;
                if (iconOk) mc.getTextureManager().register(ICON, new DynamicTexture(() -> "kahzoo server icon", image));
                else image.close();
            } catch (Exception e) {
                iconOk = false;
            }
        }
        return iconOk;
    }

    // Front view of the player's own skin, moved in pieces. Only drawn here, nobody else sees it.
    private static void drawEmote(GuiGraphicsExtractor g, Minecraft mc, int cx, int top) {
        Identifier skin = mc.player.getSkin().body().texturePath();
        int arm = mc.player.getSkin().model().name().equals("SLIM") ? 3 : 4;
        double t = (System.currentTimeMillis() % 100000) / 1000.0;
        float swing = (float) Math.sin(t * 8);
        float leftArm = 0, rightArm = 0, head = 0, squash = 1;
        int hop = 0, leftLift = 0, rightLift = 0, spread = 0, bow = 0;
        switch (emote) {
            case 0 -> leftArm = 2.5f + swing * 0.35f;                                  // wave
            case 1 -> { head = swing * 0.25f; hop = (int) (Math.abs(swing) * 2); }     // head bop
            case 2 -> squash = (float) Math.max(0.08, Math.abs(Math.cos(t * 3)));       // spin
            case 3 -> { leftArm = 1.2f + swing; rightArm = -1.2f + swing; hop = (int) (Math.abs(swing) * 8); } // dance
            case 4 -> { leftArm = 2.6f + swing * 0.2f; rightArm = -leftArm; hop = (int) (Math.abs(swing) * 10); } // cheer
            case 5 -> { boolean out = swing > 0; leftArm = out ? 2.4f : 0.1f; rightArm = -leftArm; spread = out ? 2 : 0; hop = out ? 6 : 0; } // jumping jacks
            case 6 -> leftArm = 2.2f;                                                   // salute
            case 7 -> { leftArm = 2.0f; rightArm = 1.8f; head = 0.35f; }                // dab
            case 8 -> { leftLift = swing > 0 ? 2 : 0; rightLift = swing > 0 ? 0 : 2; leftArm = swing * 0.3f; rightArm = swing * 0.3f; } // march
            default -> bow = (int) (Math.max(0, Math.sin(t * 3)) * 4);                  // bow
        }
        g.pose().pushMatrix();
        g.pose().translate(cx, top - hop);
        g.pose().scale(3 * squash, 3);
        part(g, skin, -2 - spread, 20 - leftLift, 0, -2, 0, 4, 12, 0, 4, 20, 4, 36);
        part(g, skin, 2 + spread, 20 - rightLift, 0, -2, 0, 4, 12, 0, 20, 52, 4, 52);
        part(g, skin, -4, 8, 4, -4, 0, 8, 12, 0, 20, 20, 20, 36);
        part(g, skin, -4, 10 + bow / 2, arm / 2 - arm, -(arm / 2), -2, arm, 12, leftArm, 44, 20, 44, 36);
        part(g, skin, 4, 10 + bow / 2, arm / 2, -(arm / 2), -2, arm, 12, rightArm, 36, 52, 52, 52);
        part(g, skin, 0, 8 + bow, 0, -4, -8, 8, 8, head, 8, 8, 40, 8);
        g.pose().popMatrix();
    }

    // (px,py)+pivot is the joint, (ox,oy) the rectangle's corner from that joint
    private static void part(GuiGraphicsExtractor g, Identifier skin, int px, int py, int pivot, int ox, int oy,
                             int w, int h, float angle, int u, int v, int u2, int v2) {
        g.pose().pushMatrix();
        g.pose().translate(px + pivot, py);
        g.pose().rotate(angle);
        g.blit(RenderPipelines.GUI_TEXTURED, skin, ox, oy, u, v, w, h, w, h, 64, 64);
        g.blit(RenderPipelines.GUI_TEXTURED, skin, ox, oy, u2, v2, w, h, w, h, 64, 64);
        g.pose().popMatrix();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        int x = left(), y = top(), accent = ACCENTS[Math.floorMod(cfg.accent, ACCENTS.length)];
        int text = cfg.light ? 0xFF15131C : 0xFFE5E5E5;
        g.fill(x, y, x + 300, y + 200, (cfg.solid ? 0xF2000000 : 0xA0000000) | (cfg.light ? 0xECEAF4 : 0x121018));
        g.fill(x, y + 36, x + 300, y + 38, accent);
        g.blit(RenderPipelines.GUI_TEXTURED, LOGO, x + 8, y + 6, 0f, 0f, 26, 26, 512, 512, 512, 512);
        g.text(font, "Kahzoo's Mini Client", x + 40, y + 15, text);
        g.text(font, TABS[tab] + (tab == 4 && chatName != null ? ": " + chatName : ""), x + 92, y + 46, accent);
        if (tab == 0) drawHome(g, x, y, text);
        if (tab == 1 || tab == 3) g.text(font, font.plainSubstrByWidth(status, 200), x + 92, y + 187, text);
        if (tab == 4) {
            if (chatName == null) g.text(font, "Pick a friend in Friends.", x + 92, y + 66, text);
            else {
                List<String> log = cfg.chats.getOrDefault(key(chatName), List.of());
                List<FormattedCharSequence> lines = new ArrayList<>();
                List<String> sources = new ArrayList<>();
                for (String message : log)
                    for (var line : font.split(Component.literal(message), 200)) { lines.add(line); sources.add(message); }
                clickLines.clear();
                chatScroll = Math.max(0, Math.min(chatScroll, lines.size() - 9));
                int start = Math.max(0, lines.size() - 9 - chatScroll);
                for (int i = start, line = 0; i < lines.size() && line < 9; i++, line++)
                {
                    g.text(font, lines.get(i), x + 92, y + 58 + line * 11, text);
                    clickLines.add(sources.get(i));
                }
                g.text(font, copied ? "Copied!" : "Click a message to copy it", x + 92, y + 187, accent);
            }
        }
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
        double dx = event.x() - left(), dy = event.y() - top() - 58;
        if (tab == 4 && chatName != null && dx >= 92 && dx <= 292 && dy >= 0 && (int) (dy / 11) < clickLines.size()) {
            String message = clickLines.get((int) (dy / 11));
            Minecraft.getInstance().keyboardHandler.setClipboard(message.substring(message.indexOf(": ") + 2));
            copied = true;
            return true;
        }
        return super.mouseClicked(event, doubled);
    }

    @Override public boolean mouseScrolled(double mouseX, double mouseY, double horizontal, double vertical) {
        if (tab != 4) return super.mouseScrolled(mouseX, mouseY, horizontal, vertical);
        chatScroll = Math.max(0, chatScroll + (int) Math.signum(vertical) * 2);
        return true;
    }

    @Override public boolean keyPressed(KeyEvent event) {
        if (choosingKey) {
            // Escape cancels, and K stays reserved for the menu
            if (event.key() != InputConstants.KEY_ESCAPE && !Client.open.matches(event)) cfg.emoteKey = event.key();
            choosingKey = false;
            save();
            rebuildWidgets();
            return true;
        }
        if (!(getFocused() instanceof EditBox) && Client.open.matches(event)) { onClose(); return true; }
        return super.keyPressed(event);
    }
    @Override public boolean isPauseScreen() { return false; }
}
