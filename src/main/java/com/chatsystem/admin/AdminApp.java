package com.chatsystem.admin;

import com.chatsystem.admin.ui.AdminLoginFrame;
import com.chatsystem.common.ui.Theme;

import javax.swing.*;

/** Điểm khởi chạy phân hệ quản trị: mở màn đăng nhập admin trước, đăng nhập xong mới vào AdminMainFrame. */
public class AdminApp {

    public static void main(String[] args) {
        Theme.setup();
        SwingUtilities.invokeLater(() -> new AdminLoginFrame().setVisible(true));
    }
}
