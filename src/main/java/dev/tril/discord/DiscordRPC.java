package dev.tril.discord;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;

import java.io.DataInput;
import java.io.DataOutput;
import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;

/**
 * Minimal Discord Rich Presence over the local IPC pipe (Windows only, no libraries).
 * The game thread only publishes the current status; all pipe I/O runs on a daemon thread.
 * The pipe is used strictly as "write one frame, read the answer" from that one thread,
 * because a synchronous Windows pipe handle cannot read and write at the same time.
 */
public final class DiscordRPC {
    private static final String APPLICATION_ID = "1507446928340295822";
    private static final String LARGE_IMAGE = "logo";
    private static final String FOOTER = "TrilVisuals 1.0.0 | MC 26.2";

    private static final int OP_HANDSHAKE = 0, OP_FRAME = 1, OP_CLOSE = 2, OP_PING = 3, OP_PONG = 4;
    private static final int MAX_FRAME = 64 * 1024;
    private static final long UPDATE_MS = 4_000;
    /** An unchanged status is re-sent this often, so a restarted Discord is noticed. */
    private static final long REFRESH_MS = 20_000;
    /** Pause before the next attempt after Discord has refused the connection. */
    private static final long REJECTED_MS = 30_000;

    private static final String MENU = "В главном меню";
    private static final String SINGLEPLAYER = "Одиночная игра";
    private static final String MULTIPLAYER = "Играет на сервере";

    private static volatile String status = MENU;
    private static volatile boolean running;
    private static Thread worker;
    private static boolean tickRegistered;
    private static long nonce;
    /** Set when Discord answered with a refusal; used by the worker thread only. */
    private static boolean rejected;

    private DiscordRPC() {}

    /** Call once from the client initializer. */
    public static synchronized void start() {
        if (running || !System.getProperty("os.name", "").startsWith("Windows")) return;
        if (!tickRegistered) {
            // Minecraft state is read on the game thread only
            ClientTickEvents.END_CLIENT_TICK.register(DiscordRPC::readStatus);
            tickRegistered = true;
        }
        running = true;
        worker = new Thread(DiscordRPC::run, "TrilVisuals-DiscordRPC");
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY);
        worker.start();
    }

    /** Clears the status and closes the pipe; waits at most 1.5 s. */
    public static synchronized void stop() {
        if (!running) return;
        running = false;
        worker.interrupt(); // wakes the sleep
        try {
            worker.join(1500);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        worker = null;
    }

    private static void readStatus(Minecraft mc) {
        status = mc.level == null ? MENU : mc.isLocalServer() ? SINGLEPLAYER : MULTIPLAYER;
    }

    private static void run() {
        long startedAt = System.currentTimeMillis() / 1000;
        while (running) {
            try (RandomAccessFile pipe = openPipe()) {
                if (pipe != null) session(pipe, pipe, startedAt);
            } catch (IOException e) {
                // Discord was closed, restarted or refused us: reconnect below
                System.err.println("[TrilVisuals] Discord RPC connection lost: " + e);
            } catch (RuntimeException e) {
                System.err.println("[TrilVisuals] Discord RPC stopped: " + e);
                return;
            }
            pause(rejected ? REJECTED_MS : UPDATE_MS);
            rejected = false;
        }
    }

    /** First free pipe of discord-ipc-0..9, or null when Discord is not running. */
    private static RandomAccessFile openPipe() {
        for (int i = 0; i < 10; i++) {
            try {
                // RandomAccessFile has no buffer of its own: every write goes straight to the pipe
                return new RandomAccessFile("\\\\.\\pipe\\discord-ipc-" + i, "rw");
            } catch (IOException ignored) {
                // try the next one
            }
        }
        return null;
    }

    /** Handshake, then updates until stop() or a broken pipe. */
    private static void session(DataInput in, DataOutput out, long startedAt) throws IOException {
        send(out, OP_HANDSHAKE, "{\"v\":1,\"client_id\":\"" + APPLICATION_ID + "\"}");
        String ready = receive(in, out);
        if (!ready.contains("\"evt\":\"READY\"")) {
            rejected = true;
            throw new IOException("Expected READY, got: " + ready);
        }
        System.out.println("[TrilVisuals] Discord RPC ready");

        String sent = null;
        long sentAt = 0;
        while (running) {
            String now = status;
            long time = System.currentTimeMillis();
            if (!now.equals(sent) || time - sentAt >= REFRESH_MS) {
                send(out, OP_FRAME, activity(now, startedAt));
                receive(in, out);
                sent = now;
                sentAt = time;
            }
            pause(UPDATE_MS);
        }

        send(out, OP_FRAME, activity(null, startedAt)); // remove the status
        receive(in, out);
        send(out, OP_CLOSE, "{}");
    }

    /** SET_ACTIVITY command; a null status clears the presence. */
    private static String activity(String details, long startedAt) {
        String body = details == null ? "" : ",\"activity\":{"
                + "\"details\":\"" + details + "\","
                + "\"state\":\"" + FOOTER + "\","
                + "\"timestamps\":{\"start\":" + startedAt + "},"
                + "\"assets\":{\"large_image\":\"" + LARGE_IMAGE + "\",\"large_text\":\"TrilVisuals\"}}";
        return "{\"cmd\":\"SET_ACTIVITY\",\"args\":{\"pid\":" + ProcessHandle.current().pid() + body
                + "},\"nonce\":\"" + ++nonce + "\"}";
    }

    /** Frame: int32 opcode, int32 length (both little-endian), UTF-8 JSON. Written in one call. */
    private static void send(DataOutput out, int opcode, String json) throws IOException {
        byte[] payload = json.getBytes(StandardCharsets.UTF_8);
        byte[] frame = new byte[8 + payload.length];
        putIntLE(frame, 0, opcode);
        putIntLE(frame, 4, payload.length);
        System.arraycopy(payload, 0, frame, 8, payload.length);
        out.write(frame);
    }

    /** Returns the answer to the last frame, replying to pings on the way. */
    private static String receive(DataInput in, DataOutput out) throws IOException {
        while (true) {
            int opcode = Integer.reverseBytes(in.readInt());
            int length = Integer.reverseBytes(in.readInt());
            if (length < 0 || length > MAX_FRAME) throw new IOException("Bad frame length " + length);
            byte[] payload = new byte[length];
            in.readFully(payload);
            String json = new String(payload, StandardCharsets.UTF_8);

            if (opcode == OP_PING) {
                send(out, OP_PONG, json);
                continue;
            }
            if (opcode == OP_CLOSE) {
                System.err.println("[TrilVisuals] Discord closed the connection, full response:");
                System.err.println(json);
                rejected = true;
                throw new IOException("Closed by Discord");
            }
            if (json.contains("\"evt\":\"ERROR\"")) System.err.println("[TrilVisuals] Discord RPC error: " + json);
            return json;
        }
    }

    private static void putIntLE(byte[] to, int at, int value) {
        for (int i = 0; i < 4; i++) to[at + i] = (byte) (value >>> (8 * i));
    }

    private static void pause(long millis) {
        if (!running) return;
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ignored) {
            // stop() interrupts the sleep; the loop condition ends the thread
        }
    }
}
