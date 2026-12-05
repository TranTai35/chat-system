package com.chatsystem.admin.ui;

import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseDialog;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.model.GroupMember;
import com.chatsystem.service.GroupService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.*;
import java.text.Collator;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Admin 3. Dialog xem thành viên / xem admin của một nhóm chat (chỉ để xem).
 * adminsOnly = false: danh sách thành viên; true: danh sách admin.
 * Dữ liệu lấy qua {@link GroupService#listMembers}. Mở từ GroupListPanel:
 * <pre>
 * new GroupMembersDialog(SwingUtilities.getWindowAncestor(this), groupId, "Nhóm đồ án Java", false).setVisible(true);
 * </pre>
 */
public class GroupMembersDialog extends BaseDialog {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final GroupService groupService = Services.group();
    private final BaseTablePanel table;

    public GroupMembersDialog(Window owner, int groupId, String groupName, boolean adminsOnly) {
        super(owner,
                adminsOnly ? "Admin của nhóm" : "Thành viên nhóm",
                "Nhóm: " + groupName);

        // Tiêu đề đã nằm ở đầu dialog nên bảng không cần tiêu đề riêng
        table = new BaseTablePanel("", new String[]{"Tên đăng nhập", "Họ tên", "Vai trò", "Ngày tham gia"});
        table.setSearchPlaceholder("Tìm theo tên");
        table.setSearchColumns(0, 1);
        table.getSorter().setComparator(1, Collator.getInstance(Locale.forLanguageTag("vi-VN")));  // họ tên tiếng Việt
        table.addSortOption("Tên (A-Z)", 1, SortOrder.ASCENDING);
        table.addSortOption("Mới tham gia", 3, SortOrder.DESCENDING);
        table.setBorder(BorderFactory.createEmptyBorder());   // dialog đã có lề
        table.setOpaque(false);
        table.setColumnWidth(1, 200);
        table.setPreferredSize(new Dimension(640, 380));

        setContent(table);
        setViewOnly();
        finish();

        loadData(groupId, adminsOnly);
    }

    /** Tải thành viên ở luồng nền; dialog hiện ngay, bảng có dữ liệu khi truy vấn xong. */
    private void loadData(int groupId, boolean adminsOnly) {
        Async.run(() -> groupService.listMembers(groupId, adminsOnly), list -> {
            List<Object[]> rows = new ArrayList<>();
            for (GroupMember m : list) {
                rows.add(new Object[]{m.getUsername(), m.getFullName(),
                        m.isAdmin() ? "Admin" : "Thành viên", m.getJoinedAt().format(DATE)});
            }
            table.setRows(rows);
        });
    }

    public BaseTablePanel getTablePanel() { return table; }
}
