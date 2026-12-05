package com.chatsystem.net;

import java.io.IOException;
import java.io.InputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.io.OutputStream;

/**
 * Cách hai đầu nói chuyện với nhau: các đối tượng Java ghi/đọc qua socket.
 * Đọc có danh sách cho phép (whitelist): chỉ nhận lớp của dự án, kiểu số/chuỗi/ngày giờ/danh sách của JDK,
 * mọi lớp khác bị từ chối, để một gói tin giả không thể bắt server tạo ra đối tượng lạ.
 */
public final class Wire {

    private static final ObjectInputFilter FILTER = ObjectInputFilter.Config.createFilter(
            "maxdepth=30;maxarray=200000;maxrefs=500000;"
                    + "com.chatsystem.**;"
                    + "java.lang.*;java.util.*;java.time.*;java.math.*;"
                    + "!*");

    private Wire() {
    }

    public static ObjectOutputStream out(OutputStream raw) throws IOException {
        ObjectOutputStream out = new ObjectOutputStream(raw);
        out.flush();
        return out;
    }

    public static ObjectInputStream in(InputStream raw) throws IOException {
        ObjectInputStream in = new ObjectInputStream(raw);
        in.setObjectInputFilter(FILTER);
        return in;
    }
}
