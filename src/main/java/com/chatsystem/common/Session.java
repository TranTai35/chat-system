package com.chatsystem.common;

import com.chatsystem.model.User;

/**
 * Phiên đăng nhập hiện tại của ứng dụng: ai đang đăng nhập.
 * Mọi màn hình cần biết "người dùng hiện tại" thì gọi {@link #currentUser()}, không tự lưu riêng.
 * Mỗi ứng dụng (user, admin) là một tiến trình riêng nên mỗi bên có một Session riêng.
 */
public final class Session {

    private static volatile User current;

    /**
     * Người đang đăng nhập theo từng luồng. Chỉ server dùng: mỗi kết nối socket là một người khác nhau,
     * nên server đặt người của kết nối đó cho luồng đang xử lý yêu cầu (xem {@link #runAs}).
     * Ứng dụng người dùng và admin không dùng, vẫn đọc {@link #current}.
     */
    private static final ThreadLocal<User> PER_THREAD = new ThreadLocal<>();

    /** Địa chỉ IP của máy đang gọi (chỉ server đặt, theo từng luồng xử lý yêu cầu). Chạy 1 máy thì là null. */
    private static final ThreadLocal<String> CLIENT_ADDRESS = new ThreadLocal<>();

    private Session() {
    }

    /** Gọi sau khi đăng nhập thành công. */
    public static void start(User user) {
        current = user;
    }

    /** Gọi khi đăng xuất hoặc đóng ứng dụng. */
    public static void end() {
        current = null;
    }

    public static boolean isLoggedIn() {
        return currentUser() != null;
    }

    /** Người dùng đang đăng nhập, hoặc {@code null} nếu chưa đăng nhập. */
    public static User currentUser() {
        User u = PER_THREAD.get();
        return u != null ? u : current;
    }

    /**
     * Chạy {@code work} với {@code user} là người đang đăng nhập của riêng luồng này (xong thì trả lại như cũ).
     * {@code user} = null nghĩa là luồng này chưa ai đăng nhập.
     */
    public static <T> T runAs(User user, java.util.concurrent.Callable<T> work) throws Exception {
        User before = PER_THREAD.get();
        PER_THREAD.set(user);
        try {
            return work.call();
        } finally {
            if (before == null) {
                PER_THREAD.remove();
            } else {
                PER_THREAD.set(before);
            }
        }
    }

    /** Như {@link #runAs(User, java.util.concurrent.Callable)}, kèm địa chỉ IP của máy gọi (để ghi lịch sử đăng nhập). */
    public static <T> T runAs(User user, String clientAddress, java.util.concurrent.Callable<T> work) throws Exception {
        String before = CLIENT_ADDRESS.get();
        CLIENT_ADDRESS.set(clientAddress);
        try {
            return runAs(user, work);
        } finally {
            if (before == null) {
                CLIENT_ADDRESS.remove();
            } else {
                CLIENT_ADDRESS.set(before);
            }
        }
    }

    /** IP của máy đang gọi qua máy chủ, hoặc {@code null} khi ứng dụng chạy 1 máy (không qua socket). */
    public static String clientAddress() {
        return CLIENT_ADDRESS.get();
    }

    /** Id người dùng hiện tại; ném lỗi nếu chưa đăng nhập (lỗi lập trình, không phải lỗi của người dùng). */
    public static int currentUserId() {
        User u = currentUser();
        if (u == null) {
            throw new IllegalStateException("Chưa đăng nhập");
        }
        return u.getId();
    }
}
