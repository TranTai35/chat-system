package com.chatsystem.admin.ui;

import com.chatsystem.common.ui.BaseDialog;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.model.FriendEntry;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.*;

/**
 * Admin 1. Dialog xem danh sách bạn bè của một người dùng (chỉ để xem).
 * Cột: tên đăng nhập, họ tên, ngày kết bạn (bảng friendships).
 * Mở từ UserManagementPanel:
 * <pre>
 * new FriendListDialog(SwingUtilities.getWindowAncestor(this), 2, "taitp", "Trần Phước Tài").setVisible(true);
 * </pre>
 * Dữ liệu lấy từ AdminUserService.
 */
public class FriendListDialog extends BaseDialog {

    private final BaseTablePanel table;

    public FriendListDialog(Window owner, int userId, String username, String fullName) {
        super(owner, "Danh sách bạn bè", "Người dùng: " + fullName + " (" + username + ")");

        // Tiêu đề đã nằm ở đầu dialog nên bảng không cần tiêu đề riêng
        table = new BaseTablePanel("", new String[]{"Tên đăng nhập", "Họ tên", "Ngày kết bạn"});
        table.setSearchPlaceholder("Tìm theo tên");
        table.setSearchColumns(0, 1);
        table.addSortOption("Tên (A-Z)", 1, SortOrder.ASCENDING);
        table.addSortOption("Mới kết bạn", 2, SortOrder.DESCENDING);
        table.setBorder(BorderFactory.createEmptyBorder());   // dialog đã có lề
        table.setOpaque(false);
        table.setColumnWidth(1, 220);
        table.setPreferredSize(new Dimension(640, 380));

        load(userId);

        setContent(table);
        setViewOnly();
        finish();
    }

    /** Tải bạn bè của người dùng từ máy chủ (luồng nền). */
    private void load(int userId) {
        Async.run(() -> Services.adminUser().listFriends(userId), list -> {
            java.util.List<Object[]> rows = new java.util.ArrayList<>();
            for (FriendEntry f : list) {
                rows.add(new Object[]{f.getUsername(), f.getFullName(),
                        f.getSince() == null ? "" : f.getSince().toLocalDate().toString()});
            }
            table.setRows(rows);
        });
    }

    public BaseTablePanel getTablePanel() { return table; }
}
