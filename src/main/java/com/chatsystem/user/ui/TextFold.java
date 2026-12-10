package com.chatsystem.user.ui;

import java.text.Normalizer;
import java.util.Locale;

/**
 * So khớp chữ không phân biệt hoa thường và dấu ở giao diện ("hop" khớp "Họp", "dang" khớp "Đăng"),
 * cùng quy tắc với {@code unaccent(...) ILIKE unaccent(...)} của máy chủ.
 * {@link #fold} giữ nguyên độ dài chuỗi (đổi từng ký tự), nên vị trí tìm được trên chuỗi đã gấp
 * cũng là vị trí trên chuỗi gốc để tô sáng.
 */
final class TextFold {

    private TextFold() {
    }

    /** Chữ thường, bỏ dấu, đ -> d; mỗi ký tự gốc thành đúng 1 ký tự. */
    static String fold(String s) {
        if (s == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            out.append(foldChar(s.charAt(i)));
        }
        return out.toString();
    }

    /** Vị trí đầu tiên của {@code needle} trong {@code text} từ {@code from} (đều chưa gấp), -1 nếu không có. */
    static int indexOf(String text, String needle, int from) {
        if (needle == null || needle.isEmpty()) {
            return -1;
        }
        return fold(text).indexOf(fold(needle), from);
    }

    private static char foldChar(char c) {
        if (c == 'đ' || c == 'Đ') {
            return 'd';
        }
        if (c < 0x80) {
            return Character.toLowerCase(c);
        }
        String base = Normalizer.normalize(String.valueOf(c), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        // Ký tự chỉ là dấu (chuỗi tổ hợp NFD): giữ nguyên để không lệch vị trí
        return base.length() == 1 ? base.toLowerCase(Locale.ROOT).charAt(0) : c;
    }
}
