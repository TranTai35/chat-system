package com.chatsystem.net;

import java.io.Serializable;

/** Kết quả của một {@link Request}: hoặc có giá trị trả về, hoặc có lỗi (kèm thông báo tiếng Việt). */
public final class Response implements Serializable {

    private static final long serialVersionUID = 1L;

    /** Phân loại lỗi để ứng dụng dựng lại đúng loại ngoại lệ. */
    public enum ErrorKind {
        /** Lỗi nghiệp vụ (ServiceException): hiện thẳng cho người dùng. */
        SERVICE,
        /** Sự cố phía server (CSDL, lỗi bất ngờ): thông báo chung, chi tiết nằm ở log server. */
        INTERNAL
    }

    private final long id;
    private final Object result;
    private final ErrorKind errorKind;
    private final String errorMessage;

    private Response(long id, Object result, ErrorKind errorKind, String errorMessage) {
        this.id = id;
        this.result = result;
        this.errorKind = errorKind;
        this.errorMessage = errorMessage;
    }

    public static Response ok(long id, Object result) {
        return new Response(id, result, null, null);
    }

    public static Response error(long id, ErrorKind kind, String message) {
        return new Response(id, null, kind, message);
    }

    public long id() { return id; }

    public Object result() { return result; }

    public boolean isError() { return errorKind != null; }

    public ErrorKind errorKind() { return errorKind; }

    public String errorMessage() { return errorMessage; }
}
