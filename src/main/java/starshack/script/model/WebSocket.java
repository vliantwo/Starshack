package starshack.script.model;

import starshack.script.Manager;
import net.minecraft.client.Minecraft;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;
import org.java_websocket.drafts.Draft_6455;
import org.java_websocket.extensions.IExtension;

import java.net.URI;
import java.util.Map;
import java.util.Collections;
import java.util.HashMap;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public class WebSocket {
    private static final int MAX_CONNECTIONS = 2;
    private static final int MAX_MESSAGE_BYTES = 65536;
    private static final long SEND_WINDOW_MS = 10000L;
    private static final int MAX_SENDS_PER_WINDOW = 20;
    private static final AtomicInteger ACTIVE_CONNECTIONS = new AtomicInteger();
    private static final ScheduledExecutorService CONNECT_TIMEOUT_EXECUTOR =
            Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "StarShack-WebSocketTimeout");
                thread.setDaemon(true);
                return thread;
            });

    private final WebSocketClient client;
    private volatile boolean slotReserved;
    private boolean connectStarted;
    private boolean everOpened;
    private long sendWindowStart;
    private int sendsInWindow;

    public WebSocket(String serverURI) {
        this.client = createWebSocketClient(serverURI, null);
    }

    public WebSocket(String serverUri, Map<String, String> httpHeaders) {
        this.client = createWebSocketClient(serverUri, httpHeaders);
    }

    private WebSocketClient createWebSocketClient(String serverUri, Map<String, String> httpHeaders) {
        final URI target = NetworkTargetPolicy.validate(serverUri, "wss");
        Map<String, String> safeHeaders = null;
        if (httpHeaders != null) {
            if (httpHeaders.size() > 32) throw new IllegalArgumentException("Too many WebSocket headers.");
            Map<String, String> copy = new HashMap<String, String>();
            for (Map.Entry<String, String> header : httpHeaders.entrySet()) {
                NetworkTargetPolicy.validateHeader(header.getKey(), header.getValue(), 256, 8192);
                copy.put(header.getKey(), header.getValue());
            }
            safeHeaders = Collections.unmodifiableMap(copy);
        }
        WebSocketClient websocket = safeHeaders == null
                ? new WebSocketClient(target, new Draft_6455(Collections.<IExtension>emptyList(), MAX_MESSAGE_BYTES), null, 10000) {
                    @Override public void onOpen(ServerHandshake handshake) {
                        synchronized (WebSocket.this) {
                            everOpened = true;
                        }
                        WebSocket.this.onOpen(handshake.getHttpStatus(), handshake.getHttpStatusMessage());
                    }
                    @Override public void onMessage(String message) {
                        if (message != null && message.getBytes(StandardCharsets.UTF_8).length <= MAX_MESSAGE_BYTES) WebSocket.this.onMessage(message);
                        else {
                            WebSocket.this.onError(new IllegalArgumentException("WebSocket message exceeds 64 KB."));
                            WebSocket.this.close(false);
                        }
                    }
                    @Override public void onClose(int code, String reason, boolean remote) {
                        releaseSlot();
                        WebSocket.this.onClose(code, reason, remote);
                    }
                    @Override public void onError(Exception ex) {
                        if (!WebSocket.this.isOpen()) releaseSlot();
                        WebSocket.this.onError(ex);
                    }
                }
                : new WebSocketClient(target, new Draft_6455(Collections.<IExtension>emptyList(), MAX_MESSAGE_BYTES), safeHeaders, 10000) {
                    @Override public void onOpen(ServerHandshake handshake) {
                        synchronized (WebSocket.this) {
                            everOpened = true;
                        }
                        WebSocket.this.onOpen(handshake.getHttpStatus(), handshake.getHttpStatusMessage());
                    }
                    @Override public void onMessage(String message) {
                        if (message != null && message.getBytes(StandardCharsets.UTF_8).length <= MAX_MESSAGE_BYTES) WebSocket.this.onMessage(message);
                        else {
                            WebSocket.this.onError(new IllegalArgumentException("WebSocket message exceeds 64 KB."));
                            WebSocket.this.close(false);
                        }
                    }
                    @Override public void onClose(int code, String reason, boolean remote) {
                        releaseSlot();
                        WebSocket.this.onClose(code, reason, remote);
                    }
                    @Override public void onError(Exception ex) {
                        if (!WebSocket.this.isOpen()) releaseSlot();
                        WebSocket.this.onError(ex);
                    }
                };
        websocket.setConnectionLostTimeout(30);
        return websocket;
    }

    private synchronized boolean reserveSlot() {
        if (slotReserved) return true;
        int current;
        do {
            current = ACTIVE_CONNECTIONS.get();
            if (current >= MAX_CONNECTIONS) return false;
        } while (!ACTIVE_CONNECTIONS.compareAndSet(current, current + 1));
        slotReserved = true;
        return true;
    }

    private synchronized void releaseSlot() {
        if (slotReserved) {
            slotReserved = false;
            ACTIVE_CONNECTIONS.decrementAndGet();
        }
    }

    public void onOpen(short status, String message) { }
    public void onMessage(String message) { }
    public void onClose(int code, String reason, boolean remote) { }
    public void onError(Exception ex) { }

    public boolean connect(boolean block) {
        if (!Manager.enableWebSockets.isToggled()) {
            return false;
        }
        if (block && Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            throw new IllegalStateException("Blocking WebSocket connect cannot run on the Minecraft thread; use connect(false).");
        }
        synchronized (this) {
            if (connectStarted) return false;
            if (!reserveSlot()) {
                return false;
            }
            connectStarted = true;
        }
        if (block) {
            try {
                boolean connected = client.connectBlocking(10, TimeUnit.SECONDS);
                if (!connected) releaseSlot();
                return connected;
            } catch (InterruptedException ex) {
                releaseSlot();
                Thread.currentThread().interrupt();
                throw new RuntimeException(ex);
            } catch (RuntimeException ex) {
                releaseSlot();
                throw ex;
            }
        }
        try {
            client.connect();
            CONNECT_TIMEOUT_EXECUTOR.schedule(new Runnable() {
                @Override
                public void run() {
                    synchronized (WebSocket.this) {
                        if (!everOpened && !client.isOpen()) {
                            try {
                                client.closeConnection(1000, "Connection timed out");
                            } finally {
                                releaseSlot();
                            }
                        }
                    }
                }
            }, 15, TimeUnit.SECONDS);
            return !client.isClosed();
        } catch (RuntimeException ex) {
            releaseSlot();
            throw ex;
        }
    }

    public synchronized void send(String message) {
        if (message == null || message.getBytes(StandardCharsets.UTF_8).length > MAX_MESSAGE_BYTES) {
            throw new IllegalArgumentException("WebSocket message must be at most 64 KB.");
        }
        long now = System.currentTimeMillis();
        if (now - sendWindowStart >= SEND_WINDOW_MS) {
            sendWindowStart = now;
            sendsInWindow = 0;
        }
        if (++sendsInWindow > MAX_SENDS_PER_WINDOW) {
            throw new IllegalStateException("WebSocket send rate limit exceeded (20 messages per 10 seconds).");
        }
        client.send(message);
    }

    public void close(boolean block) {
        if (block && Minecraft.getMinecraft().isCallingFromMinecraftThread()) {
            throw new IllegalStateException("Blocking WebSocket close cannot run on the Minecraft thread; use close(false).");
        }
        if (block) {
            try {
                client.closeBlocking();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(ex);
            } finally {
                releaseSlot();
            }
        } else {
            client.close();
        }
    }

    public boolean isOpen() {
        return client != null && client.isOpen();
    }
}
