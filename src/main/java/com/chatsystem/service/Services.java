package com.chatsystem.service;

import com.chatsystem.common.config.AppConfig;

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
 *   <li>{@code remote}: service chạy ở server, ứng dụng gọi qua TCP socket (làm ở bước tiếp theo).</li>
 * </ul>
 * Màn hình giữ nguyên mã ở cả hai chế độ vì chỉ dùng interface của service.
 */
public final class Services {

    public static final String MODE_KEY = "mode";
    public static final String MODE_LOCAL = "local";
    public static final String MODE_REMOTE = "remote";

    private static final Map<Class<?>, Object> CACHE = new ConcurrentHashMap<>();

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

    /** Đang chạy chế độ gọi qua server không. */
    public static boolean isRemote() {
        return MODE_REMOTE.equalsIgnoreCase(AppConfig.get(MODE_KEY, MODE_LOCAL).trim());
    }

    private static <T> T get(Class<T> type, Supplier<? extends T> local) {
        Object service = CACHE.computeIfAbsent(type, t -> isRemote() ? remote(type) : local.get());
        return type.cast(service);
    }

    private static <T> T remote(Class<T> type) {
        throw new UnsupportedOperationException("Chế độ remote chưa được cài đặt: " + type.getSimpleName());
    }
}
