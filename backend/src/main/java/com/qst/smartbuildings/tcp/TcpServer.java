package com.qst.smartbuildings.tcp;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 设备 TCP 接入服务（默认 8888 端口）
 * 报文：4 字节大端长度 + UTF-8 JSON
 */
@Component
public class TcpServer {

    private static final Logger log = LoggerFactory.getLogger(TcpServer.class);

    private final DataIngestService ingestService;
    private final int port;
    private final boolean enabled;
    private final ExecutorService pool = Executors.newFixedThreadPool(8);
    private volatile boolean running = true;
    private ServerSocket serverSocket;

    public TcpServer(DataIngestService ingestService,
                     @Value("${app.tcp.port:8888}") int port,
                     @Value("${app.tcp.enabled:true}") boolean enabled) {
        this.ingestService = ingestService;
        this.port = port;
        this.enabled = enabled;
    }

    @PostConstruct
    public void start() {
        if (!enabled) {
            log.info("TCP 设备接入服务已禁用");
            return;
        }
        Thread thread = new Thread(this::run, "tcp-server");
        thread.setDaemon(true);
        thread.start();
    }

    private void run() {
        try {
            serverSocket = new ServerSocket(port);
            log.info("TCP 设备接入服务已启动，监听端口 {}", port);
            while (running) {
                Socket socket = serverSocket.accept();
                pool.submit(() -> handle(socket));
            }
        } catch (IOException e) {
            if (running) {
                log.error("TCP 服务启动/运行失败", e);
            }
        }
    }

    private void handle(Socket socket) {
        String remote = socket.getRemoteSocketAddress().toString();
        log.info("设备连接建立: {}", remote);
        try (Socket s = socket;
             DataInputStream in = new DataInputStream(s.getInputStream());
             DataOutputStream out = new DataOutputStream(s.getOutputStream())) {
            while (running && !s.isClosed()) {
                int length;
                try {
                    length = in.readInt();
                } catch (IOException eof) {
                    break;
                }
                if (length <= 0 || length > 4 * 1024 * 1024) {
                    log.warn("非法报文长度: {}", length);
                    break;
                }
                byte[] bytes = new byte[length];
                in.readFully(bytes);
                String message = new String(bytes, StandardCharsets.UTF_8);
                log.info("收到设备报文[{}]: {}", remote, message);
                String response = ingestService.handle(message);
                byte[] responseBytes = response.getBytes(StandardCharsets.UTF_8);
                out.writeInt(responseBytes.length);
                out.write(responseBytes);
                out.flush();
            }
        } catch (Exception e) {
            log.warn("设备连接异常 {}: {}", remote, e.getMessage());
        } finally {
            log.info("设备连接关闭: {}", remote);
        }
    }

    @PreDestroy
    public void stop() {
        running = false;
        try {
            if (serverSocket != null && !serverSocket.isClosed()) {
                serverSocket.close();
            }
        } catch (IOException ignore) {
        }
        pool.shutdownNow();
    }
}
