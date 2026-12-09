package com.chatsystem.model;

/** Một dòng kết quả của màn Tìm người: người tìm thấy và quan hệ của họ với người đang tìm. Không chứa thông tin nhạy cảm. */
public class PersonResult implements java.io.Serializable {

    private static final long serialVersionUID = 1L;

    /** Quan hệ của người đó với người đang đăng nhập. */
    public enum Relation { NONE, FRIEND, REQUEST_SENT, REQUEST_RECEIVED, BLOCKED }

    private int id;
    private String username;
    private String fullName;
    private Relation relation = Relation.NONE;

    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public Relation getRelation() { return relation; }
    public void setRelation(Relation relation) { this.relation = relation; }
}
