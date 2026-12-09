package com.chatsystem.user.ui;

import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseDialog;
import com.chatsystem.common.ui.FormPanel;
import com.chatsystem.common.ui.Theme;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.*;

/**
 * User. Dialog báo cáo spam (wireframe user/14-spam-report-dialog).
 * Chỉ 1 ô "Lý do" (tối đa 255 ký tự, theo CSDL spam_reports.reason).
 * Mở từ màn Tìm người, và sau này từ khung chat:
 * <pre>
 * new ReportSpamDialog(SwingUtilities.getWindowAncestor(this), "minhlq", "Lê Quang Minh").setVisible(true);
 * </pre>
 * Dùng {@link #open} để mở và gửi báo cáo thật qua {@code FriendService.reportSpam}
 * (màn Tìm người và khung chat đều gọi hàm này).
 */
public class ReportSpamDialog extends BaseDialog {

    private final JTextField reasonField;

    public ReportSpamDialog(Window owner, String username, String fullName) {
        super(owner, "Báo cáo spam", "Admin sẽ xem xét và có thể khoá tài khoản này");

        FormPanel form = new FormPanel();
        JLabel account = new JLabel(username + " – " + fullName);
        account.setFont(Theme.FONT_BOLD);
        form.addField("Tài khoản", account);
        reasonField = form.addField("Lý do", UiUtil.textField("vd: Gửi tin rác", 20));

        setContent(form);
        setPrimaryText("Báo cáo");
        finish();
    }

    /**
     * Mở dialog báo cáo người có mã {@code userId}. Bấm "Báo cáo" thì gửi lên máy chủ; thành công thì đóng
     * dialog và báo đã gửi, lỗi (lý do trống, đã báo cáo rồi...) thì hiện hộp thoại và giữ dialog để sửa.
     */
    public static void open(Window owner, int userId, String username, String fullName) {
        ReportSpamDialog dialog = new ReportSpamDialog(owner, username, fullName);
        dialog.getPrimaryButton().addActionListener(e -> {
            String reason = dialog.getReasonField().getText();
            dialog.getPrimaryButton().setEnabled(false);
            Async.run(() -> {
                Services.friend().reportSpam(userId, reason);
                return Boolean.TRUE;
            }, ok -> {
                dialog.dispose();
                JOptionPane.showMessageDialog(owner, "Đã gửi báo cáo về " + username + ". Admin sẽ xem xét.",
                        "Báo cáo spam", JOptionPane.INFORMATION_MESSAGE);
            }, error -> {
                dialog.getPrimaryButton().setEnabled(true);
                Async.showError(error);
            });
        });
        dialog.setVisible(true);
    }

    // Getter để gắn sự kiện
    public JTextField getReasonField() { return reasonField; }
}
