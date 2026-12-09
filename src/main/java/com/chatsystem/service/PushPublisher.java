package com.chatsystem.service;

import com.chatsystem.net.PushEvent;

import java.util.Collection;
import java.util.function.BiConsumer;

/**
 * Chỗ để service báo cho máy chủ đẩy một sự kiện xuống ứng dụng của người khác (tin nhắn mới...).
 *
 * <p>Chỉ máy chủ ({@code ServerConfig}) gắn đường đẩy thật bằng {@link #setSink}. Khi chạy
 * {@code mode=local} (hoặc chưa gắn) thì {@link #toUsers} không làm gì, khung chat vẫn lấy tin
 * bằng cách hỏi mỗi giây như cũ. Service chỉ cần gọi {@code PushPublisher.toUsers(...)}, không cần biết socket.
 *
 * <p>Lỗi khi đẩy không làm hỏng thao tác chính (tin đã lưu rồi).
 */
public final class PushPublisher {

    private static volatile BiConsumer<Integer, PushEvent> sink = (userId, event) -> { };

    private PushPublisher() {
    }

    /** Máy chủ gắn nơi nhận sự kiện: (mã người nhận, sự kiện). */
    public static void setSink(BiConsumer<Integer, PushEvent> newSink) {
        sink = newSink == null ? (userId, event) -> { } : newSink;
    }

    /** Đẩy sự kiện cho từng người trong danh sách (người offline thì bỏ qua). */
    public static void toUsers(Collection<Integer> userIds, PushEvent event) {
        for (Integer id : userIds) {
            try {
                sink.accept(id, event);
            } catch (RuntimeException ignored) {
                // không để lỗi đẩy làm hỏng thao tác chính
            }
        }
    }
}
