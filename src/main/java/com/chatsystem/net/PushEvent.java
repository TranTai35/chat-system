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
    /**
     * Nhóm vừa thay đổi (tạo nhóm, đổi tên, thêm / xoá thành viên, gán admin, có người rời nhóm).
     * Payload là id nhóm ({@code Integer}); ứng dụng gọi lại {@code GroupService.listMyGroups()} hoặc
     * {@code listMembers(id, false)} để vẽ lại.
     */
    public static final String GROUP_CHANGED = "GROUP_CHANGED";
    /** Mình vừa bị xoá khỏi nhóm (hoặc nhóm bị xoá). Payload là id nhóm ({@code Integer}); đóng khung chat nhóm đó. */
    public static final String GROUP_REMOVED = "GROUP_REMOVED";
    /**
     * Admin vừa khoá tài khoản của mình (issue #83). Payload null; ứng dụng báo "Tài khoản đã bị khoá" rồi về
     * màn đăng nhập. Máy chủ cũng từ chối mọi yêu cầu tiếp theo của kết nối này (trừ đăng xuất).
     */
    public static final String ACCOUNT_LOCKED = "ACCOUNT_LOCKED";

    private final String type;
    private final Serializable payload;

    public PushEvent(String type, Serializable payload) {
        this.type = type;
        this.payload = payload;
    }

    public String type() { return type; }

    public Serializable payload() { return payload; }
}
