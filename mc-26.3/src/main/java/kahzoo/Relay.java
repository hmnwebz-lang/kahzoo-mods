package kahzoo;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.BiConsumer;
import javax.net.ssl.*;

// Very small MQTT 3.1.1 client (QoS 0) used to pass "player X started emote N" between mod users.
public final class Relay {
    private final String host, room, me;
    private final int port;
    private final boolean tls;
    private final BiConsumer<UUID, Integer> onEmote;
    private final ExecutorService sender = Executors.newSingleThreadExecutor(r -> daemon(r, "kahzoo-send"));
    private volatile boolean running = true;
    private volatile Socket socket;
    private OutputStream out;

    public Relay(String host, int port, boolean tls, String room, UUID me, BiConsumer<UUID, Integer> onEmote) {
        this.host = host; this.port = port; this.tls = tls;
        this.room = "kahzoo-mod/v1/" + room + "/";
        this.me = me.toString();
        this.onEmote = onEmote;
        daemon(this::run, "kahzoo-relay").start();
    }
    private static Thread daemon(Runnable r, String name) {
        Thread t = new Thread(r, name);
        t.setDaemon(true);
        return t;
    }

    public void publish(int emote) {
        if (!running) return;
        sender.execute(() -> {
            try {
                ByteArrayOutputStream body = new ByteArrayOutputStream();
                string(body, room + me);
                body.write(Integer.toString(emote).getBytes(StandardCharsets.UTF_8));
                packet(0x30, body.toByteArray());
            } catch (IOException ignored) {
                // not connected: the emote is simply not shared
            }
        });
    }

    public void close() {
        running = false;
        sender.shutdown();
        try { if (socket != null) socket.close(); } catch (IOException ignored) {}
    }

    private void run() {
        int wait = 5;
        while (running) {
            try (Socket s = open()) {
                socket = s;
                s.setSoTimeout(25000);
                synchronized (this) { out = s.getOutputStream(); }
                ByteArrayOutputStream hello = new ByteArrayOutputStream();
                string(hello, "MQTT");
                hello.write(new byte[]{4, 2, 0, 60}); // version 3.1.1, clean session, 60 s keep-alive
                string(hello, "kz" + Long.toHexString(ThreadLocalRandom.current().nextLong() >>> 8));
                packet(0x10, hello.toByteArray());
                ByteArrayOutputStream sub = new ByteArrayOutputStream();
                sub.write(new byte[]{0, 1});
                string(sub, room + "+");
                sub.write(0);
                packet(0x82, sub.toByteArray());
                DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
                wait = 5;
                while (running) {
                    int type;
                    try { type = in.readUnsignedByte(); }
                    catch (java.net.SocketTimeoutException quiet) { packet(0xC0, new byte[0]); continue; }
                    int length = 0, shift = 0, b;
                    do { b = in.readUnsignedByte(); length |= (b & 127) << shift; shift += 7; } while ((b & 128) != 0 && shift < 28);
                    if (length > 4096) throw new IOException("oversized packet");
                    byte[] body = in.readNBytes(length);
                    if ((type & 0xF0) == 0x30) receive(body);
                }
            } catch (IOException e) {
                // dropped: try again below
            }
            synchronized (this) { out = null; }
            for (int i = 0; i < wait * 10 && running; i++) {
                try { Thread.sleep(100); } catch (InterruptedException e) { return; }
            }
            wait = Math.min(60, wait * 2);
        }
    }

    private Socket open() throws IOException {
        if (!tls) return new Socket(host, port);
        SSLSocket s = (SSLSocket) SSLSocketFactory.getDefault().createSocket(host, port);
        SSLParameters p = s.getSSLParameters();
        p.setEndpointIdentificationAlgorithm("HTTPS"); // check the certificate matches the host
        s.setSSLParameters(p);
        return s;
    }

    private void receive(byte[] body) {
        try {
            int n = ((body[0] & 255) << 8) | (body[1] & 255);
            String topic = new String(body, 2, n, StandardCharsets.UTF_8);
            String text = new String(body, 2 + n, body.length - 2 - n, StandardCharsets.UTF_8);
            String id = topic.substring(room.length());
            if (!id.equals(me) && text.length() <= 3) onEmote.accept(UUID.fromString(id), Integer.parseInt(text));
        } catch (RuntimeException ignored) {
            // anyone can write to a public relay, so bad messages are dropped
        }
    }

    private synchronized void packet(int type, byte[] body) throws IOException {
        if (out == null) throw new IOException("offline");
        ByteArrayOutputStream p = new ByteArrayOutputStream();
        p.write(type);
        int length = body.length;
        do { int b = length % 128; length /= 128; p.write(length > 0 ? b | 128 : b); } while (length > 0);
        p.write(body);
        out.write(p.toByteArray());
        out.flush();
    }

    private static void string(ByteArrayOutputStream to, String text) throws IOException {
        byte[] b = text.getBytes(StandardCharsets.UTF_8);
        to.write(b.length >> 8);
        to.write(b.length & 255);
        to.write(b);
    }
}
