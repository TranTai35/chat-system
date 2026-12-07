package com.chatsystem.admin.ui;

import com.chatsystem.common.Session;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.SidebarMenu;
import com.chatsystem.common.ui.Theme;
import com.chatsystem.service.AuthService;
import com.chatsystem.service.Services;
import com.chatsystem.user.ui.LogoutPanel;

import javax.swing.*;
import java.awt.*;

/**
 * Cửa sổ chính phân hệ quản trị: menu bên trái, màn hình bên phải.
 * Mở sau khi đăng nhập ở {@link AdminLoginFrame}; mục "Đăng xuất" quay lại màn đăng nhập.
 */
public class AdminMainFrame extends JFrame {

    private final AuthService authService = Services.auth();

    public AdminMainFrame() {
        super("Chat System - Quản trị");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(Theme.MAIN_WINDOW);
        setMinimumSize(new Dimension(1024, 640));
        setLocationRelativeTo(null);

        SidebarMenu menu = new SidebarMenu("Chat Admin");

        menu.addSection("Người dùng");
        menu.addItem("Quản lý người dùng", new UserManagementPanel());                         // Tài
        menu.addItem("Danh sách đăng nhập", new LoginListPanel());  // Khang
        menu.addItem("Người dùng mới", new NewUserListPanel());  // Khang
        menu.addItem("Số lượng bạn bè", new FriendCountListPanel());  // Khang
        menu.addItem("Người dùng hoạt động", new ActiveUserListPanel());  // Khang

        menu.addSection("Nhóm & báo cáo");
        menu.addItem("Nhóm chat", new GroupListPanel());  // Khang
        menu.addItem("Báo cáo spam", new SpamReportListPanel());  // Khang

        menu.addSection("Thống kê");
        menu.addItem("Biểu đồ đăng ký", new RegistrationChartPanel());  // Khang
        menu.addItem("Biểu đồ hoạt động", new ActivityChartPanel());  // Khang

        menu.addFooterItem("Đăng xuất", new LogoutPanel(this::logout));  // Khang

        getContentPane().setLayout(new BorderLayout());
        add(menu, BorderLayout.WEST);
        add(menu.getContentPanel(), BorderLayout.CENTER);
    }

    /**
     * Đăng xuất: gọi {@code Services.auth().logout(userId)}, xoá {@link Session} rồi quay về màn đăng nhập.
     * Lỗi mạng / CSDL khi ghi đăng xuất không chặn việc thoát (giống phân hệ người dùng).
     */
    private void logout() {
        Runnable back = () -> {
            Session.end();
            new AdminLoginFrame().setVisible(true);
            dispose();
        };
        if (!Session.isLoggedIn()) {
            back.run();
            return;
        }
        int userId = Session.currentUserId();
        Async.run(() -> {
            authService.logout(userId);
            return null;
        }, ok -> back.run(), error -> back.run());
    }
}
