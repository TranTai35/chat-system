package com.chatsystem.user.ui;

import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.service.AuthService;
import com.chatsystem.service.Services;

import javax.swing.*;

/**
 * User 3. Màn quên mật khẩu (wireframe user/06-forgot-password).
 * Máy chủ tạo mật khẩu ngẫu nhiên mới và gửi về email của tài khoản ({@link AuthService#resetPassword}).
 * Luôn báo cùng một câu dù tài khoản có tồn tại hay không.
 */
public class ForgotPasswordFrame extends AuthFrame {

    private final JTextField accountField;
    private final JButton sendButton;
    private final AuthService authService = Services.auth();

    public ForgotPasswordFrame() {
        super("Chat System - Quên mật khẩu");

        JPanel card = buildCard("Quên mật khẩu", "Mật khẩu mới sẽ được gửi về email của bạn");
        accountField = addField(card, "Tên đăng nhập hoặc email", UiUtil.textField("vd: khangndh", 20));
        sendButton = addPrimaryButton(card, "Gửi mật khẩu mới");
        addFooter(card, "", "← Quay lại đăng nhập", () -> switchTo(new LoginFrame()));

        getRootPane().setDefaultButton(sendButton);
        sendButton.addActionListener(e -> send());
    }

    private void send() {
        String account = accountField.getText().trim();
        if (account.isEmpty()) {
            JOptionPane.showMessageDialog(this, "Vui lòng nhập tên đăng nhập hoặc email.",
                    "Thiếu thông tin", JOptionPane.WARNING_MESSAGE);
            return;
        }
        sendButton.setEnabled(false);
        Async.run(() -> {
            authService.resetPassword(account);
            return null;
        }, ok -> {
            JOptionPane.showMessageDialog(this,
                    "Nếu tài khoản tồn tại, mật khẩu mới đã được gửi về email của tài khoản đó.\n"
                            + "Hãy kiểm tra hộp thư (cả thư rác), rồi đăng nhập và đổi mật khẩu.\n"
                            + "Mỗi tài khoản chỉ xin được 1 lần mỗi phút.",
                    "Quên mật khẩu", JOptionPane.INFORMATION_MESSAGE);
            switchTo(new LoginFrame());
        }, error -> {
            sendButton.setEnabled(true);
            Async.showError(error);
        });
    }

    // Getter để gắn sự kiện ở Phiên bản 2
    public JTextField getAccountField() { return accountField; }
    public JButton getSendButton() { return sendButton; }
}
