package com.chatsystem.model;

import java.time.LocalDateTime;

/** Một người bạn của một tài khoản kèm ngày kết bạn (dialog Bạn bè của admin). */
public class FriendEntry implements java.io.Serializable {

    private static final long serialVersionUID = 1L;

    private int id;
    private String username;
    private String fullName;
    private LocalDateTime since;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public LocalDateTime getSince() { return since; }
    public void setSince(LocalDateTime since) { this.since = since; }
}
