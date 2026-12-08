package com.chatsystem.admin.ui;

import com.chatsystem.common.Session;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.User;
import com.chatsystem.service.AuthService;
import com.chatsystem.service.Services;
import com.chatsystem.user.ui.AuthFrame;

import javax.swing.*;

/**
 * Màn đăng nhập của phân hệ quản trị. Dùng chung khung {@link AuthFrame} với màn đăng nhập người dùng
 * (docs/DESIGN.md mục 5.3), không có Đăng ký / Quên mật khẩu.
 * <p>Gọi {@code Services.auth().login(username, password, User.Role.ADMIN)}: thành công thì
 * {@link Session#start} rồi mở {@link AdminMainFrame}. Sai mật khẩu, tài khoản bị khoá, không phải admin:
 * service ném {@code ServiceException}, màn hình hiện thông báo đó.
 * Ở chế độ {@code mode=remote}, máy chủ nhớ admin này trên kết nối nên các màn thống kê mới được phép gọi.
 */
public class AdminLoginFrame extends AuthFrame {

    private final AuthService authService = Services.auth();

    private final JTextField usernameField;
    private final JPasswordField passwordField;
    private final JButton loginButton;

    public AdminLoginFrame() {
        super("Chat System - Quản trị - Đăng nhập");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        JPanel card = buildCard("Chat Admin", "Đăng nhập phân hệ quản trị");
        usernameField = addField(card, "Tên đăng nhập", UiUtil.textField("vd: admin", 20));
        passwordField = addField(card, "Mật khẩu", UiUtil.passwordField("", 20));
        loginButton = addPrimaryButton(card, "Đăng nhập");

        loginButton.addActionListener(e -> doLogin());
        getRootPane().setDefaultButton(loginButton);   // Enter = đăng nhập
    }

    private void doLogin() {
        String username = usernameField.getText();
        String password = new String(passwordField.getPassword());
        if (username.trim().isEmpty() || password.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Vui lòng nhập tên đăng nhập và mật khẩu.",
                    "Thiếu thông tin", JOptionPane.WARNING_MESSAGE);
            return;
        }
        loginButton.setEnabled(false);
        Async.run(() -> authService.login(username, password, User.Role.ADMIN),
                user -> {
                    Session.start(user);
                    switchTo(new AdminMainFrame());
                },
                error -> {
                    loginButton.setEnabled(true);
                    passwordField.setText("");
                    Async.showError(error);   // thông báo tiếng Việt từ ServiceException
                });
    }

    public JTextField getUsernameField() { return usernameField; }
    public JPasswordField getPasswordField() { return passwordField; }
    public JButton getLoginButton() { return loginButton; }
}
