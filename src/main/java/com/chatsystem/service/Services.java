package com.chatsystem.service;

import com.chatsystem.common.config.AppConfig;
import com.chatsystem.common.db.DbException;
import com.chatsystem.net.RemoteClient;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Nơi duy nhất màn hình lấy service. Màn hình không viết {@code new XxxService()} nữa:
 * <pre>{@code
 * private final FriendService friendService = Services.friend();
 * }</pre>
 *
 * <p>Cách chạy chọn bằng khoá {@code mode} trong {@code config.properties}:
 * <ul>
 *   <li>{@code local} (mặc định): service chạy ngay trong ứng dụng và nối thẳng CSDL, như trước đây;</li>
 *   <li>{@code remote}: service chạy ở server, ứng dụng gọi qua TCP socket tới {@code server.host}:{@code server.port}.</li>
 * </ul>
 * Màn hình giữ nguyên mã ở cả hai chế độ vì chỉ dùng interface của service.
 */
public final class Services {

    public static final String MODE_KEY = "mode";
    public static final String MODE_LOCAL = "local";
    public static final String MODE_REMOTE = "remote";

    private static final String DEFAULT_HOST = "localhost";
    private static final int DEFAULT_PORT = 9000;

    private static final Map<Class<?>, Object> CACHE = new ConcurrentHashMap<>();
    private static RemoteClient client;

    private Services() {
    }

    public static AuthService auth() {
        return get(AuthService.class, AuthServiceImpl::new);
    }

    public static UserService user() {
        return get(UserService.class, UserServiceImpl::new);
    }

    public static AdminUserService adminUser() {
        return get(AdminUserService.class, AdminUserServiceImpl::new);
    }

    public static FriendService friend() {
        return get(FriendService.class, FriendServiceImpl::new);
    }

    public static ChatService chat() {
        return get(ChatService.class, ChatServiceImpl::new);
    }

    public static StatsService stats() {
        return get(StatsService.class, StatsServiceImpl::new);
    }

    public static GroupService group() {
        return get(GroupService.class, GroupServiceImpl::new);
    }

    /** Gợi ý câu trả lời bằng LLM (nút "Gợi ý" ở khung chat). */
    public static LlmService llm() {
        return get(LlmService.class, LlmServiceImpl::new);
    }

    /** Đang chạy chế độ gọi qua server không. */
    public static boolean isRemote() {
        return MODE_REMOTE.equalsIgnoreCase(AppConfig.get(MODE_KEY, MODE_LOCAL).trim());
    }

    private static <T> T get(Class<T> type, Supplier<? extends T> local) {
        Object service = CACHE.computeIfAbsent(type, t -> isRemote() ? remote(type) : local.get());
        return type.cast(service);
    }

    /**
     * Đăng ký nhận sự kiện máy chủ đẩy xuống (ví dụ {@code PushEvent.NEW_MESSAGE} có payload là {@code Message}).
     * Chạy {@code mode=local} thì không có gì được đẩy, hàm này không làm gì (khung chat vẫn hỏi mỗi giây).
     * Hàm nghe được gọi ở luồng đọc socket, không phải luồng Swing: cập nhật giao diện phải qua
     * {@code SwingUtilities.invokeLater}.
     */
    public static void addPushListener(java.util.function.Consumer<com.chatsystem.net.PushEvent> listener) {
        if (isRemote()) {
            client().addPushListener(listener);
        }
    }

    /** Bỏ hàm nghe đã đăng ký bằng {@link #addPushListener} (ví dụ khi đóng dialog). Không có kết nối thì không làm gì. */
    public static synchronized void removePushListener(java.util.function.Consumer<com.chatsystem.net.PushEvent> listener) {
        if (client != null) {
            client.removePushListener(listener);
        }
    }

    private static <T> T remote(Class<T> type) {
        return client().proxy(type);
    }

    /**
     * Kết nối socket tới máy chủ, dùng chung cho mọi service (chỉ ở chế độ {@code remote}).
     * Tạo ở lần gọi đầu; nhận sự kiện máy chủ đẩy xuống bằng {@link RemoteClient#addPushListener}.
     */
    public static synchronized RemoteClient client() {
        if (!isRemote()) {
            throw new IllegalStateException("Chỉ có kết nối máy chủ khi mode=remote");
        }
        if (client == null || !client.isConnected()) {
            String host = AppConfig.get("server.host", DEFAULT_HOST).trim();
            int port = AppConfig.getInt("server.port", DEFAULT_PORT);
            try {
                client = new RemoteClient(host, port);
            } catch (IOException e) {
                throw new DbException("Không kết nối được máy chủ " + host + ":" + port
                        + ". Hãy bật máy chủ rồi thử lại.", e);
            }
        }
        return client;
    }
}
