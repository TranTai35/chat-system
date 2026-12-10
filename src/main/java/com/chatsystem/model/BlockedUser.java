package com.chatsystem.model;

import java.time.LocalDateTime;

/** Một người mà mình đã chặn (màn Đã chặn): id, tên đăng nhập, họ tên và thời điểm chặn. */
public class BlockedUser implements java.io.Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private String username;
    private String fullName;
    private LocalDateTime blockedAt;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public LocalDateTime getBlockedAt() { return blockedAt; }
    public void setBlockedAt(LocalDateTime blockedAt) { this.blockedAt = blockedAt; }
}
