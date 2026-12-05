package com.chatsystem.net;

import java.io.Serializable;

/**
 * Sự kiện server chủ động đẩy xuống ứng dụng (tin nhắn mới, lời mời kết bạn...), không cần ứng dụng hỏi.
 * {@code type} là tên sự kiện, {@code payload} là dữ liệu kèm theo (có thể null).
 */
public final class PushEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    public static final String NEW_MESSAGE = "NEW_MESSAGE";
    public static final String FRIEND_REQUEST = "FRIEND_REQUEST";
    public static final String PRESENCE_CHANGED = "PRESENCE_CHANGED";

    private final String type;
    private final Serializable payload;

    public PushEvent(String type, Serializable payload) {
        this.type = type;
        this.payload = payload;
    }

    public String type() { return type; }

    public Serializable payload() { return payload; }
}
