package starshack.script.model;

import starshack.script.Manager;
import starshack.utility.Utils;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.handshake.ServerHandshake;

import java.net.URI;
import java.util.Map;
import java.util.concurrent.TimeUnit;

public class WebSocket {
    private final WebSocketClient client;

    public WebSocket(String serverURI) {
        this.client = createWebSocketClient(serverURI);
    }

    public WebSocket(String serverUri, Map<String, String> httpHeaders) {
        this.client = createWebSocketClient(serverUri, httpHeaders);
    }

    private WebSocketClient createWebSocketClient(String serverUri) {
        return new WebSocketClient(toURI(serverUri)) {
            @Override
            public void onOpen(ServerHandshake handshakedata) {
                WebSocket.this.onOpen(handshakedata.getHttpStatus(), handshakedata.getHttpStatusMessage());
            }

            @Override
            public void onMessage(String message) {
                WebSocket.this.onMessage(message);
            }

            @Override
            public void onClose(int code, String reason, boolean remote) {
                WebSocket.this.onClose(code, reason, remote);
            }

            @Override
            public void onError(Exception ex) {
                WebSocket.this.onError(ex);
            }
        };
    }

    private WebSocketClient createWebSocketClient(String serverUri, Map<String, String> httpHeaders) {
        return new WebSocketClient(toURI(serverUri), httpHeaders) {
            @Override
            public void onOpen(ServerHandshake handshakedata) {
                WebSocket.this.onOpen(handshakedata.getHttpStatus(), handshakedata.getHttpStatusMessage());
            }

            @Override
            public void onMessage(String message) {
                WebSocket.this.onMessage(message);
            }

            @Override
            public void onClose(int code, String reason, boolean remote) {
                WebSocket.this.onClose(code, reason, remote);
            }

            @Override
            public void onError(Exception ex) {
                WebSocket.this.onError(ex);
            }
        };
    }

    private static URI toURI(String uri) {
        try {
            return new URI(uri);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
    }

    public void onOpen(short status, String message) {

    }

    public void onMessage(String message) {

    }

    public void onClose(int code, String reason, boolean remote) {

    }

    public void onError(Exception ex) {

    }

    public boolean connect(boolean block) {
        if (!Manager.enableWebSockets.isToggled()) {
            Utils.sendMessage("&cFailed to connect to websockets, websockets are not enabled.");
            return false;
        }
        if (block) {
            try {
                // 带超时的阻塞连接，避免无超时卡死调用线程（常为游戏线程）
                return client.connectBlocking(10, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            }
        } else {
            client.connect();
            // 1.6.0 无 isConnected/isConnecting：engine 在 connect() 内同步创建，
            // isOpen()/isClosed() 初始均为 false；未关闭即“已发起且仍在握手/已连接”
            return !client.isClosed();
        }
    }

    public void send(String message) {
        client.send(message);
    }

    public void close(boolean block) {
        if (block) {
            try {
                client.closeBlocking();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException(e);
            }
        } else {
            client.close();
        }
    }

    public boolean isOpen() {
        return this.client == null ? false : this.client.isOpen();
    }
}