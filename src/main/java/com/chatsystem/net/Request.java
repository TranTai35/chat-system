package com.chatsystem.net;

import java.io.Serializable;

/** Một lời gọi service gửi từ ứng dụng lên server: "service nào, hàm nào, tham số gì". */
public final class Request implements Serializable {

    private static final long serialVersionUID = 1L;

    private final long id;
    private final String service;
    private final String method;
    private final String[] paramTypes;
    private final Object[] args;

    public Request(long id, String service, String method, String[] paramTypes, Object[] args) {
        this.id = id;
        this.service = service;
        this.method = method;
        this.paramTypes = paramTypes;
        this.args = args;
    }

    public long id() { return id; }

    /** Tên đầy đủ của interface service, ví dụ {@code com.chatsystem.service.AuthService}. */
    public String service() { return service; }

    public String method() { return method; }

    /** Tên kiểu từng tham số (để phân biệt các hàm trùng tên như sendRequest(int) và sendRequest(String)). */
    public String[] paramTypes() { return paramTypes; }

    public Object[] args() { return args; }
}
