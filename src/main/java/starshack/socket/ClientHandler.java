package starshack.socket;


import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 单个外部 GUI 连接的处理线程。
 * 独立顶层类，避免在 SocketBridge 内部类上出现 IDE 索引/增量编译问题。
 */
public class ClientHandler implements Runnable {

    private final Socket socket;
    private final PrintWriter out;
    private final BufferedReader in;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private long commandWindowStartNanos = System.nanoTime();
    private int commandsInWindow;

    public ClientHandler(Socket socket) throws IOException {
        this.socket = socket;
        this.socket.setSoTimeout(10000);
        this.out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
    }

    @Override
    public void run() {
        try {
            String hello = readBoundedLine();
            if (hello == null || !hello.startsWith("AUTH ")) {
                send("ERROR authentication required");
                return;
            }
            String suppliedToken = hello.substring(5).trim();
            if (!SocketBridge.authenticate(suppliedToken)) {
                send("ERROR authentication failed");
                return;
            }
            socket.setSoTimeout(300000); // Close authenticated but idle clients after five minutes.
            send("AUTH_OK");
            sendFullState();

            String line;
            while (!closed.get() && (line = readBoundedLine()) != null) {
                if (!allowCommand()) {
                    send("ERROR command rate limit exceeded");
                    break;
                }
                SocketBridge.handleCommand(this, line);
            }
        } catch (IOException ignored) {
        } finally {
            close();
        }
    }

    private boolean allowCommand() {
        long now = System.nanoTime();
        if (now - commandWindowStartNanos >= 10_000_000_000L) {
            commandWindowStartNanos = now;
            commandsInWindow = 0;
        }
        return ++commandsInWindow <= 60;
    }

    /** Read one protocol line without allowing an unbounded line allocation. */
    private String readBoundedLine() throws IOException {
        StringBuilder line = new StringBuilder();
        int value;
        while ((value = in.read()) != -1) {
            if (value == '\n') return line.toString();
            if (value == '\r') continue;
            if (line.length() >= 4096) throw new IOException("Socket command exceeds 4096 characters");
            line.append((char) value);
        }
        return line.length() == 0 ? null : line.toString();
    }

    public void send(String msg) {
        if (closed.get() || out == null) return;
        synchronized (out) {
            out.println(msg);
        }
    }

    /**
     * 新客户端连入时推送一次全量模块状态
     */
    public void sendFullState() {
        SocketBridge.sendFullState(this);
    }

    public void close() {
        // 原子切换，保证 run() 的 finally 与 stop() 并发调用时只有一方执行清理
        if (!closed.compareAndSet(false, true)) return;
        boolean removed = SocketBridge.CLIENTS.remove(this);
        try {
            socket.close();
        } catch (IOException ignored) {
        }
        System.out.println("[SocketBridge] GUI disconnected");
        if (removed && SocketBridge.CLIENTS.isEmpty()) {
            SocketBridge.selfDestruct();
        }
    }

    public boolean isClosed() {
        return closed.get();
    }
}