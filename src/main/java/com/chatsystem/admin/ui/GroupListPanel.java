package com.chatsystem.admin.ui;

import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.model.GroupSummary;
import com.chatsystem.service.GroupService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.text.Collator;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Admin 3. Danh sách các nhóm chat.
 * - Sắp xếp theo tên / thời gian tạo, lọc theo tên nhóm (ô tìm kiếm, lọc ngay trên bảng)
 * - Xem danh sách thành viên, danh sách admin của nhóm đang chọn (mở GroupMembersDialog)
 * Dữ liệu lấy qua {@link GroupService#listGroups} (không gọi DAO trực tiếp), tải lại mỗi lần mở màn.
 */
public class GroupListPanel extends BaseTablePanel {

    public static final int COL_NAME = 0;
    public static final int COL_MEMBERS = 1;
    public static final int COL_ADMINS = 2;
    public static final int COL_ENCRYPTED = 3;
    public static final int COL_CREATED = 4;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final GroupService groupService = Services.group();

    /** id nhóm theo đúng thứ tự dòng trong model của bảng (bảng chỉ hiện tên, không hiện id). */
    private final List<Integer> groupIds = new ArrayList<>();

    private final JButton membersButton;
    private final JButton adminsButton;

    public GroupListPanel() {
        super("Danh sách nhóm chat", new String[]{
                "Tên nhóm", "Số thành viên", "Số admin", "Mã hoá", "Ngày tạo"});

        // ----- Bộ lọc -----
        setSearchPlaceholder("Tìm theo tên nhóm");
        setSearchColumns(COL_NAME);

        // ----- Sắp xếp (ngày dạng yyyy-MM-dd nên sắp theo chuỗi cũng đúng thứ tự) -----
        // Tên tiếng Việt: so sánh theo quy tắc tiếng Việt để "Đá bóng" đứng sau "D", không bị dồn xuống cuối
        getSorter().setComparator(COL_NAME, Collator.getInstance(Locale.forLanguageTag("vi-VN")));
        addSortOption("Tên (A-Z)", COL_NAME, SortOrder.ASCENDING);
        addSortOption("Tên (Z-A)", COL_NAME, SortOrder.DESCENDING);
        addSortOption("Mới tạo nhất", COL_CREATED, SortOrder.DESCENDING);
        addSortOption("Cũ nhất", COL_CREATED, SortOrder.ASCENDING);

        // ----- Nút thao tác -----
        membersButton = addAction("Xem thành viên");
        adminsButton = addAction("Xem admin");

        membersButton.addActionListener(e -> openMembersDialog(false));
        adminsButton.addActionListener(e -> openMembersDialog(true));

        setColumnWidth(COL_NAME, 240);
        setColumnWidth(COL_MEMBERS, 110);
        setColumnWidth(COL_ADMINS, 90);
        setColumnWidth(COL_ENCRYPTED, 90);
        setColumnWidth(COL_CREATED, 110);

        // Mỗi lần chọn màn này ở menu thì tải lại (giữ đúng wireframe, không thêm nút Làm mới)
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                loadData();
            }
        });
    }

    /** Tải danh sách nhóm ở luồng nền. */
    private void loadData() {
        Async.run(() -> groupService.listGroups(null), list -> {
            groupIds.clear();
            List<Object[]> rows = new ArrayList<>();
            for (GroupSummary g : list) {
                groupIds.add(g.getId());
                rows.add(new Object[]{g.getName(), g.getMemberCount(), g.getAdminCount(),
                        g.isEncrypted() ? "Có" : "Không", g.getCreatedAt().format(DATE)});
            }
            setRows(rows);
        });
    }

    /** Mở dialog thành viên / admin của nhóm đang chọn. Chưa chọn nhóm thì báo, không tự mở nhóm đầu bảng. */
    private void openMembersDialog(boolean adminsOnly) {
        int row = getSelectedModelRow();
        if (row < 0 || row >= groupIds.size()) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một nhóm.", "Thông báo",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        int groupId = groupIds.get(row);
        String groupName = (String) getModel().getValueAt(row, COL_NAME);
        new GroupMembersDialog(SwingUtilities.getWindowAncestor(this), groupId, groupName, adminsOnly)
                .setVisible(true);
    }

    public JButton getMembersButton() { return membersButton; }
    public JButton getAdminsButton() { return adminsButton; }
}
