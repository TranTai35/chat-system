package com.chatsystem.admin.ui;

import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.User;
import com.chatsystem.service.AdminUserService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.Window;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Admin 1. Quản lý danh sách người dùng.
 * - Lọc theo tên / tên đăng nhập / trạng thái, sắp xếp theo tên / ngày tạo
 * - Thêm / cập nhật / xoá, khoá / mở khoá, cập nhật mật khẩu
 * - Xem lịch sử đăng nhập, danh sách bạn bè
 * Danh sách và mọi thao tác đi qua {@link AdminUserService} (khoá và mở khoá qua UserService). Sau mỗi thao tác thành công
 * dialog đóng và bảng tải lại.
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
    /** Người dùng đang hiện trên bảng, cùng thứ tự với các dòng của model (để biết dòng chọn là ai). */
    private List<User> loaded = new ArrayList<>();
    private final JButton addButton;
    private final JButton editButton;
    private final JButton deleteButton;
    private final JButton lockButton;
    private final JButton passwordButton;
    private final JButton resetPasswordButton;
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
        resetPasswordButton = addAction("Cấp lại mật khẩu");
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
            loaded = users;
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

    /** Gắn từng nút vào dialog và xử lý thật: bấm nút chính của dialog thì gọi dịch vụ, xong thì đóng và tải lại. */
    private void wireDialogs() {
        addButton.addActionListener(e -> {
            UserFormDialog d = new UserFormDialog(owner());
            d.getPrimaryButton().addActionListener(ev -> {
                LocalDate dob = parseDob(d, d.getDobField().getText());
                if (dob == INVALID) {
                    return;
                }
                String username = d.getUsernameField().getText();
                String password = new String(d.getPasswordField().getPassword());
                String fullName = d.getFullNameField().getText();
                String address = d.getAddressField().getText();
                User.Gender gender = genderOf(d.getGenderBox().getSelectedItem());
                String email = d.getEmailField().getText();
                runAndClose(d, () -> userService.createUser(username, password, fullName, address, dob, gender, email));
            });
            d.setVisible(true);
        });
        editButton.addActionListener(e -> withSelectedUser((row, user) -> {
            UserFormDialog d = new UserFormDialog(owner(), cell(row, COL_USERNAME), cell(row, COL_FULLNAME),
                    cell(row, COL_ADDRESS), cell(row, COL_DOB), cell(row, COL_GENDER), cell(row, COL_EMAIL));
            d.getPrimaryButton().addActionListener(ev -> {
                LocalDate dob = parseDob(d, d.getDobField().getText());
                if (dob == INVALID) {
                    return;
                }
                String fullName = d.getFullNameField().getText();
                String address = d.getAddressField().getText();
                User.Gender gender = genderOf(d.getGenderBox().getSelectedItem());
                String email = d.getEmailField().getText();
                runAndClose(d, () -> userService.updateUser(user.getId(), fullName, address, dob, gender, email));
            });
            d.setVisible(true);
        }));
        deleteButton.addActionListener(e -> withSelectedUser((row, user) -> {
            ConfirmDialog d = ConfirmDialog.delete(owner(), user.getUsername());
            d.getPrimaryButton().addActionListener(ev -> runAndClose(d, () -> {
                userService.deleteUser(user.getId());
                return null;
            }));
            d.setVisible(true);
        }));
        lockButton.addActionListener(e -> withSelectedUser((row, user) -> {
            boolean locked = user.isLocked();
            ConfirmDialog d = locked ? ConfirmDialog.unlock(owner(), user.getUsername())
                    : ConfirmDialog.lock(owner(), user.getUsername());
            d.getPrimaryButton().addActionListener(ev -> runAndClose(d, () -> {
                Services.user().setLocked(user.getId(), !locked);
                return null;
            }));
            d.setVisible(true);
        }));
        passwordButton.addActionListener(e -> withSelectedUser((row, user) -> {
            ChangePasswordDialog d = new ChangePasswordDialog(owner(), user.getUsername());
            d.getPrimaryButton().addActionListener(ev -> {
                String pw = new String(d.getNewPasswordField().getPassword());
                if (!pw.equals(new String(d.getConfirmField().getPassword()))) {
                    JOptionPane.showMessageDialog(d, "Hai ô mật khẩu chưa giống nhau.");
                    return;
                }
                runAndClose(d, () -> {
                    userService.setPassword(user.getId(), pw);
                    return null;
                });
            });
            d.setVisible(true);
        }));
        resetPasswordButton.addActionListener(e -> withSelectedUser((row, user) -> {
            ConfirmDialog d = ConfirmDialog.resetPassword(owner(), user.getUsername(), user.getEmail());
            d.getPrimaryButton().addActionListener(ev -> runAndClose(d, () -> {
                userService.resetPassword(user.getId());
                return null;
            }, "Đã gửi mật khẩu mới tới " + user.getEmail() + "."));
            d.setVisible(true);
        }));
        loginHistoryButton.addActionListener(e -> withSelectedUser((row, user) ->
                new LoginHistoryDialog(owner(), user.getId(), user.getUsername(), user.getFullName()).setVisible(true)));
        friendsButton.addActionListener(e -> withSelectedUser((row, user) ->
                new FriendListDialog(owner(), user.getId(), user.getUsername(), user.getFullName()).setVisible(true)));
    }

    /** Giá trị đặc biệt: ngày sinh nhập sai (đã báo lỗi, không gọi dịch vụ). */
    private static final LocalDate INVALID = LocalDate.MIN;

    /** Ngày sinh yyyy-MM-dd; để trống thì null; sai dạng thì báo và trả về {@link #INVALID}. */
    private static LocalDate parseDob(java.awt.Component parent, String text) {
        String s = text == null ? "" : text.trim();
        if (s.isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(s);
        } catch (DateTimeParseException ex) {
            JOptionPane.showMessageDialog(parent, "Ngày sinh nhập theo dạng yyyy-MM-dd, ví dụ 2004-05-20.");
            return INVALID;
        }
    }

    private static User.Gender genderOf(Object item) {
        return switch (String.valueOf(item)) {
            case "Nam" -> User.Gender.MALE;
            case "Nữ" -> User.Gender.FEMALE;
            default -> User.Gender.OTHER;
        };
    }

    private void runAndClose(com.chatsystem.common.ui.BaseDialog dialog, java.util.concurrent.Callable<?> work) {
        runAndClose(dialog, work, null);
    }

    /** Chạy việc ở luồng nền; thành công thì (báo nếu có) đóng dialog và tải lại bảng; lỗi thì hiện lỗi, dialog giữ nguyên. */
    private void runAndClose(com.chatsystem.common.ui.BaseDialog dialog, java.util.concurrent.Callable<?> work, String doneMessage) {
        dialog.getPrimaryButton().setEnabled(false);
        Async.run(work, ok -> {
            dialog.dispose();
            if (doneMessage != null) {
                JOptionPane.showMessageDialog(owner(), doneMessage);
            }
            loadData();
        }, error -> {
            dialog.getPrimaryButton().setEnabled(true);
            JOptionPane.showMessageDialog(dialog, error.getMessage() == null ? error.toString() : error.getMessage(),
                    "Lỗi", JOptionPane.ERROR_MESSAGE);
        });
    }

    /** Chạy với dòng đang chọn và người dùng tương ứng; chưa chọn dòng nào thì nhắc. */
    private void withSelectedUser(java.util.function.BiConsumer<Integer, User> action) {
        withSelectedRow(row -> {
            if (row >= loaded.size()) {
                return;
            }
            action.accept(row, loaded.get(row));
        });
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

    // Getter để gắn sự kiện
    public JComboBox<String> getStatusFilter() { return statusFilter; }
    public JButton getAddButton() { return addButton; }
    public JButton getEditButton() { return editButton; }
    public JButton getDeleteButton() { return deleteButton; }
    public JButton getLockButton() { return lockButton; }
    public JButton getPasswordButton() { return passwordButton; }
    public JButton getResetPasswordButton() { return resetPasswordButton; }
    public JButton getLoginHistoryButton() { return loginHistoryButton; }
    public JButton getFriendsButton() { return friendsButton; }
}
