package starshack.socket;

import starshack.module.Module;

import java.io.*;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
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

    public ClientHandler(Socket socket) throws IOException {
        this.socket = socket;
        this.out = new PrintWriter(new OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8), true);
        this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
    }

    @Override
    public void run() {
        try {
            String line;
            while (!closed.get() && (line = in.readLine()) != null) {
                SocketBridge.handleCommand(this, line);
            }
        } catch (IOException ignored) {
        } finally {
            close();
        }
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
        for (Module m : SocketBridge.getModules()) {
            send("STATE " + SocketBridge.getModuleName(m) + " " + SocketBridge.isEnabled(m));
        }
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