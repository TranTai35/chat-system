package com.chatsystem.admin.ui;

import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.User;
import com.chatsystem.service.AdminUserService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.Window;
import java.util.ArrayList;
import java.util.List;

/**
 * Admin 1. Quản lý danh sách người dùng.
 * - Lọc theo tên / tên đăng nhập / trạng thái, sắp xếp theo tên / ngày tạo
 * - Thêm / cập nhật / xoá, khoá / mở khoá, cập nhật mật khẩu
 * - Xem lịch sử đăng nhập, danh sách bạn bè
 * Danh sách lấy từ CSDL qua {@link AdminUserService}; các dialog thao tác sẽ nối ở bước sau.
 */
public class UserManagementPanel extends BaseTablePanel {

    // Thứ tự cột
    public static final int COL_USERNAME = 0;
    public static final int COL_FULLNAME = 1;
    public static final int COL_ADDRESS = 2;
    public static final int COL_DOB = 3;
    public static final int COL_GENDER = 4;
    public static final int COL_EMAIL = 5;
    public static final int COL_STATUS = 6;
    public static final int COL_CREATED = 7;

    private final AdminUserService userService = Services.adminUser();
    private final JComboBox<String> statusFilter;
    private final JButton addButton;
    private final JButton editButton;
    private final JButton deleteButton;
    private final JButton lockButton;
    private final JButton passwordButton;
    private final JButton loginHistoryButton;
    private final JButton friendsButton;

    public UserManagementPanel() {
        super("Quản lý người dùng", new String[]{
                "Tên đăng nhập", "Họ tên", "Địa chỉ", "Ngày sinh",
                "Giới tính", "Email", "Trạng thái", "Ngày tạo"});

        // ----- Bộ lọc -----
        setSearchPlaceholder("Tìm theo tên / tên đăng nhập");
        setSearchColumns(COL_USERNAME, COL_FULLNAME);
        statusFilter = addFilter("Trạng thái:",
                new JComboBox<>(new String[]{"Tất cả", "Hoạt động", "Bị khoá"}));

        // ----- Sắp xếp -----
        addSortOption("Tên (A-Z)", COL_FULLNAME, SortOrder.ASCENDING);
        addSortOption("Tên (Z-A)", COL_FULLNAME, SortOrder.DESCENDING);
        addSortOption("Mới tạo nhất", COL_CREATED, SortOrder.DESCENDING);
        addSortOption("Cũ nhất", COL_CREATED, SortOrder.ASCENDING);

        // ----- Nút thao tác -----
        loginHistoryButton = addAction("Lịch sử đăng nhập");
        friendsButton = addAction("Bạn bè");
        passwordButton = addAction("Đổi mật khẩu");
        lockButton = addAction("Khoá / Mở khoá");
        deleteButton = addAction(UiUtil.dangerButton("Xoá"));
        editButton = addAction("Sửa");
        addButton = addAction(UiUtil.primaryButton("+ Thêm"));

        setColumnWidth(COL_USERNAME, 105);
        setColumnWidth(COL_FULLNAME, 150);
        setColumnWidth(COL_ADDRESS, 180);
        setColumnWidth(COL_EMAIL, 170);
        setColumnWidth(COL_DOB, 95);
        setColumnWidth(COL_GENDER, 70);
        setColumnWidth(COL_STATUS, 90);
        setColumnWidth(COL_CREATED, 95);

        // Tiếng Việt sắp xếp đúng dấu
        getSorter().setComparator(COL_FULLNAME,
                java.text.Collator.getInstance(java.util.Locale.forLanguageTag("vi-VN")));

        statusFilter.addActionListener(e -> loadData());
        // Mỗi lần chọn màn này ở menu thì tải lại để thấy người dùng mới đăng ký
        addComponentListener(new java.awt.event.ComponentAdapter() {
            @Override
            public void componentShown(java.awt.event.ComponentEvent e) {
                loadData();
            }
        });
        loadData();
        wireDialogs();
    }

    /** Tải danh sách từ CSDL ở luồng nền theo bộ lọc trạng thái. */
    private void loadData() {
        AdminUserService.StatusFilter filter = switch (statusFilter.getSelectedIndex()) {
            case 1 -> AdminUserService.StatusFilter.ACTIVE;
            case 2 -> AdminUserService.StatusFilter.LOCKED;
            default -> AdminUserService.StatusFilter.ALL;
        };
        Async.run(() -> userService.listUsers(filter), users -> {
            List<Object[]> rows = new ArrayList<>();
            for (User u : users) {
                rows.add(new Object[]{u.getUsername(), u.getFullName(),
                        u.getAddress() == null ? "" : u.getAddress(),
                        u.getDob() == null ? "" : u.getDob().toString(),
                        genderText(u.getGender()), u.getEmail(),
                        u.isLocked() ? "Bị khoá" : "Hoạt động",
                        u.getCreatedAt().toLocalDate().toString()});
            }
            setRows(rows);
        });
    }

    private static String genderText(User.Gender g) {
        if (g == null) {
            return "";
        }
        return switch (g) {
            case MALE -> "Nam";
            case FEMALE -> "Nữ";
            case OTHER -> "Khác";
        };
    }

    /**
     * Mở các dialog khi bấm nút (để xem và chụp hình giao diện).
     * Phiên bản 2 sẽ thay phần thân của các listener này bằng xử lý thật.
     */
    private void wireDialogs() {
        addButton.addActionListener(e -> new UserFormDialog(owner()).setVisible(true));
        editButton.addActionListener(e -> withSelectedRow(row ->
                new UserFormDialog(owner(), cell(row, COL_USERNAME), cell(row, COL_FULLNAME),
                        cell(row, COL_ADDRESS), cell(row, COL_DOB), cell(row, COL_GENDER),
                        cell(row, COL_EMAIL)).setVisible(true)));
        deleteButton.addActionListener(e -> withSelectedRow(row ->
                ConfirmDialog.delete(owner(), cell(row, COL_USERNAME)).setVisible(true)));
        lockButton.addActionListener(e -> withSelectedRow(row -> {
            String username = cell(row, COL_USERNAME);
            boolean locked = "Bị khoá".equals(cell(row, COL_STATUS));
            (locked ? ConfirmDialog.unlock(owner(), username) : ConfirmDialog.lock(owner(), username))
                    .setVisible(true);
        }));
        passwordButton.addActionListener(e -> withSelectedRow(row ->
                new ChangePasswordDialog(owner(), cell(row, COL_USERNAME)).setVisible(true)));
        loginHistoryButton.addActionListener(e -> withSelectedRow(row ->
                new LoginHistoryDialog(owner(), cell(row, COL_USERNAME), cell(row, COL_FULLNAME)).setVisible(true)));
        friendsButton.addActionListener(e -> withSelectedRow(row ->
                new FriendListDialog(owner(), cell(row, COL_USERNAME), cell(row, COL_FULLNAME)).setVisible(true)));
    }

    private Window owner() {
        return SwingUtilities.getWindowAncestor(this);
    }

    private String cell(int modelRow, int column) {
        return String.valueOf(getModel().getValueAt(modelRow, column));
    }

    /** Chạy action với dòng đang chọn; chưa chọn dòng nào thì nhắc người dùng. */
    private void withSelectedRow(java.util.function.IntConsumer action) {
        int row = getSelectedModelRow();
        if (row < 0) {
            JOptionPane.showMessageDialog(owner(), "Vui lòng chọn một người dùng trong bảng.");
            return;
        }
        action.accept(row);
    }

    // Getter để gắn sự kiện ở Phiên bản 2
    public JComboBox<String> getStatusFilter() { return statusFilter; }
    public JButton getAddButton() { return addButton; }
    public JButton getEditButton() { return editButton; }
    public JButton getDeleteButton() { return deleteButton; }
    public JButton getLockButton() { return lockButton; }
    public JButton getPasswordButton() { return passwordButton; }
    public JButton getLoginHistoryButton() { return loginHistoryButton; }
    public JButton getFriendsButton() { return friendsButton; }
}
