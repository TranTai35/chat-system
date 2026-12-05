package com.chatsystem.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Máy chủ của hệ thống chat: khởi động Spring Boot, Spring dựng các service và mở cổng TCP cho ứng dụng
 * (xem {@link ServerConfig}). Không có web, không có WebSocket: giao tiếp bằng socket thuần ({@code net.ServiceServer}).
 *
 * <p>Chạy: {@code java -jar release/chat-server.jar} (cần {@code config.properties} cạnh file jar),
 * hoặc {@code mvn compile exec:java -Dexec.mainClass=com.chatsystem.server.ChatServerApp}.
 */
@SpringBootApplication
public class ChatServerApp {

    public static void main(String[] args) {
        SpringApplication.run(ChatServerApp.class, args);
    }
}
