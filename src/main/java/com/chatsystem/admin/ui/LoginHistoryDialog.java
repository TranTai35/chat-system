package com.chatsystem.admin.ui;

import com.chatsystem.common.ui.BaseDialog;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.model.LoginRecord;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.*;

/**
 * Admin 1. Dialog xem lịch sử đăng nhập của một người dùng (chỉ để xem).
 * Cột: thời gian, địa chỉ IP (bảng login_history).
 * Mở từ UserManagementPanel:
 * <pre>
 * new LoginHistoryDialog(SwingUtilities.getWindowAncestor(this), 2, "taitp", "Trần Phước Tài").setVisible(true);
 * </pre>
 * Dữ liệu lấy từ AdminUserService.
 */
public class LoginHistoryDialog extends BaseDialog {

    private static final java.time.format.DateTimeFormatter TIME_FMT =
            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final BaseTablePanel table;

    public LoginHistoryDialog(Window owner, int userId, String username, String fullName) {
        super(owner, "Lịch sử đăng nhập", "Người dùng: " + fullName + " (" + username + ")");

        // Tiêu đề đã nằm ở đầu dialog nên bảng không cần tiêu đề riêng
        table = new BaseTablePanel("", new String[]{"Thời gian", "Địa chỉ IP"});
        table.setSearchPlaceholder("Tìm theo thời gian / IP");
        table.setSearchColumns(0, 1);
        table.addSortOption("Mới nhất", 0, SortOrder.DESCENDING);
        table.addSortOption("Cũ nhất", 0, SortOrder.ASCENDING);
        table.setBorder(BorderFactory.createEmptyBorder());   // dialog đã có lề
        table.setOpaque(false);
        table.setColumnWidth(0, 200);
        table.setPreferredSize(new Dimension(520, 380));

        load(userId);

        setContent(table);
        setViewOnly();
        finish();
    }

    /** Tải lịch sử đăng nhập của người dùng từ máy chủ (luồng nền). */
    private void load(int userId) {
        Async.run(() -> Services.adminUser().listLogins(userId), list -> {
            java.util.List<Object[]> rows = new java.util.ArrayList<>();
            for (LoginRecord r : list) {
                rows.add(new Object[]{r.getLoginAt() == null ? "" : r.getLoginAt().format(TIME_FMT),
                        r.getIpAddress() == null ? "-" : r.getIpAddress()});
            }
            table.setRows(rows);
        });
    }

    public BaseTablePanel getTablePanel() { return table; }
}
