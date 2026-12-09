package com.chatsystem.model;

import java.time.LocalDateTime;

/**
 * Một dòng trong danh sách hội thoại của khung chat: thông tin cuộc chat nhìn từ phía người đang đăng nhập
 * (chat riêng thì kèm người bên kia và trạng thái online), tin cuối cùng mình còn thấy và số tin chưa đọc.
 */
public class ConversationSummary implements java.io.Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private boolean group;
    /** Tên nhóm (nhóm) hoặc họ tên người bên kia (chat riêng). */
    private String title;
    private boolean encrypted;
    private int memberCount;

    // Chat riêng: người bên kia
    private Integer otherUserId;
    private String otherUsername;
    private boolean otherOnline;

    // Tin cuối mình còn thấy (null nếu chưa có tin)
    private String lastContent;
    private boolean lastEncrypted;
    private Integer lastSenderId;
    private String lastSenderName;
    private LocalDateTime lastAt;

    private int unreadCount;
    private LocalDateTime createdAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public boolean isGroup() { return group; }
    public void setGroup(boolean group) { this.group = group; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public boolean isEncrypted() { return encrypted; }
    public void setEncrypted(boolean encrypted) { this.encrypted = encrypted; }

    public int getMemberCount() { return memberCount; }
    public void setMemberCount(int memberCount) { this.memberCount = memberCount; }

    /** Người bên kia của chat riêng; {@code null} với nhóm (hoặc người đó đã bị xoá). */
    public Integer getOtherUserId() { return otherUserId; }
    public void setOtherUserId(Integer otherUserId) { this.otherUserId = otherUserId; }

    public String getOtherUsername() { return otherUsername; }
    public void setOtherUsername(String otherUsername) { this.otherUsername = otherUsername; }

    /** Người bên kia đang online (điều kiện chung {@code UserDao.onlineSql}). */
    public boolean isOtherOnline() { return otherOnline; }
    public void setOtherOnline(boolean otherOnline) { this.otherOnline = otherOnline; }

    public String getLastContent() { return lastContent; }
    public void setLastContent(String lastContent) { this.lastContent = lastContent; }

    /** Tin cuối là bản mã (nhóm mã hoá): khung chat không hiện nội dung. */
    public boolean isLastEncrypted() { return lastEncrypted; }
    public void setLastEncrypted(boolean lastEncrypted) { this.lastEncrypted = lastEncrypted; }

    public Integer getLastSenderId() { return lastSenderId; }
    public void setLastSenderId(Integer lastSenderId) { this.lastSenderId = lastSenderId; }

    public String getLastSenderName() { return lastSenderName; }
    public void setLastSenderName(String lastSenderName) { this.lastSenderName = lastSenderName; }

    public LocalDateTime getLastAt() { return lastAt; }
    public void setLastAt(LocalDateTime lastAt) { this.lastAt = lastAt; }

    /** Số tin người khác gửi sau lần cuối mình mở cuộc chat ({@code last_read_at}). */
    public int getUnreadCount() { return unreadCount; }
    public void setUnreadCount(int unreadCount) { this.unreadCount = unreadCount; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    @Override
    public String toString() {
        return "ConversationSummary{" + id + ", " + title + ", unread=" + unreadCount + "}";
    }
}
