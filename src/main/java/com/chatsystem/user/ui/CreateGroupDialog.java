package com.chatsystem.user.ui;

import com.chatsystem.common.Session;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseDialog;
import com.chatsystem.common.ui.FormPanel;
import com.chatsystem.common.ui.Theme;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.GroupSummary;
import com.chatsystem.model.User;
import com.chatsystem.service.Services;

import javax.swing.*;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableRowSorter;
import java.awt.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/**
 * User. Dialog tạo nhóm chat (wireframe user/02-create-group-dialog).
 * Nhập tên nhóm, tìm bạn bè, tích chọn tối thiểu 1 thành viên rồi bấm "Tạo nhóm".
 * Ô "Mã hoá đầu cuối" tạo nhóm mã hoá ({@code GroupService.createGroup(name, ids, true)}): máy chủ chỉ lưu bản mã,
 * chỉ thành viên đọc được (xem {@code GroupCrypto}).
 * Danh sách bạn bè lấy từ {@code FriendService.listFriends}; "Tạo nhóm" gọi {@code GroupService.createGroup}
 * (quy tắc kiểm tra ở service, lỗi hiện thành hộp thoại và dialog giữ nguyên để sửa).
 * Mở từ màn Bạn bè đang online (nút "+ Tạo nhóm") và khung chat:
 * <pre>
 * CreateGroupDialog dialog = new CreateGroupDialog(SwingUtilities.getWindowAncestor(this));
 * dialog.setOnCreated(group -> { ... });   // tuỳ chọn: việc cần làm sau khi tạo xong
 * dialog.setVisible(true);
 * </pre>
 */
public class CreateGroupDialog extends BaseDialog {

    private static final int COL_CHECK = 0;
    private static final int COL_USERNAME = 1;
    private static final int COL_FULLNAME = 2;

    private final JTextField groupNameField;
    private final JTextField searchField;
    private final DefaultTableModel model;
    private final JTable table;
    private final JLabel selectedLabel = UiUtil.muted("");
    private final JCheckBox encryptedBox = new JCheckBox("Mã hoá đầu cuối (chỉ thành viên đọc được tin nhắn)");

    /** Bạn bè đang hiện, cùng thứ tự với các dòng của model. */
    private final List<User> friends = new ArrayList<>();
    private Consumer<GroupSummary> onCreated;
    /** Người cần tích sẵn khi danh sách bạn bè tải xong (mở từ "Tìm người" hoặc "Bạn bè đang online"). */
    private final java.util.Set<Integer> preselected = new java.util.HashSet<>();

    public CreateGroupDialog(Window owner) {
        super(owner, "Tạo nhóm chat", "Chọn tối thiểu 1 thành viên");

        FormPanel form = new FormPanel();
        groupNameField = form.addField("Tên nhóm", UiUtil.textField("vd: Nhóm đồ án Java", 20));
        searchField = form.addField("Tìm bạn bè", UiUtil.textField("Tìm theo tên", 20));
        encryptedBox.setOpaque(false);
        encryptedBox.setToolTipText("Máy chủ chỉ lưu bản mã. Ai bị xoá khỏi nhóm sẽ không đọc được tin gửi sau đó."
                + " Không tắt được sau khi tạo nhóm.");
        form.addFullRow(encryptedBox);

        // Bảng chọn thành viên: cột đầu là ô tích (sửa được), 2 cột còn lại chỉ để xem
        model = new DefaultTableModel(new Object[]{"", "Tên đăng nhập", "Họ tên"}, 0) {
            @Override
            public Class<?> getColumnClass(int c) {
                return c == COL_CHECK ? Boolean.class : String.class;
            }

            @Override
            public boolean isCellEditable(int r, int c) {
                return c == COL_CHECK;
            }
        };
        table = new JTable(model);
        table.setRowHeight(Theme.ROW_HEIGHT);
        table.getTableHeader().setFont(Theme.FONT_BOLD);
        table.getTableHeader().setReorderingAllowed(false);
        table.setFillsViewportHeight(true);
        table.getColumnModel().getColumn(COL_CHECK).setMaxWidth(40);
        TableRowSorter<DefaultTableModel> sorter = new TableRowSorter<>(model);
        table.setRowSorter(sorter);

        searchField.getDocument().addDocumentListener(new DocumentListener() {
            public void insertUpdate(DocumentEvent e) { filter(sorter); }
            public void removeUpdate(DocumentEvent e) { filter(sorter); }
            public void changedUpdate(DocumentEvent e) { filter(sorter); }
        });
        model.addTableModelListener(e -> updateSelectedLabel());
        updateSelectedLabel();

        JScrollPane scroll = new JScrollPane(table);
        scroll.setBorder(BorderFactory.createLineBorder(Theme.BORDER));
        scroll.setPreferredSize(new Dimension(Theme.DIALOG_WIDTH, 170));

        JPanel content = new JPanel(new BorderLayout(0, Theme.GAP));
        content.setOpaque(false);
        content.add(form, BorderLayout.NORTH);
        content.add(scroll, BorderLayout.CENTER);
        content.add(selectedLabel, BorderLayout.SOUTH);

        setContent(content);
        setPrimaryText("Tạo nhóm");
        getPrimaryButton().addActionListener(e -> createGroup());
        finish();
        loadFriends();
    }

    /** Việc cần làm sau khi nhóm được tạo (ví dụ tải lại danh sách hội thoại). */
    public void setOnCreated(Consumer<GroupSummary> handler) {
        this.onCreated = handler;
    }

    /**
     * Tích sẵn người này trong danh sách chọn. Chỉ bạn bè mới có trong danh sách, người khác thì bỏ qua.
     * Gọi ngay sau khi tạo dialog, trước khi hiện.
     */
    public void preselect(int userId) {
        preselected.add(userId);
        for (int r = 0; r < friends.size() && r < model.getRowCount(); r++) {
            if (friends.get(r).getId() == userId) {
                model.setValueAt(true, r, COL_CHECK);
            }
        }
    }

    /** Thêm 1 người bạn vào danh sách chọn (dùng khi xem thử giao diện không có đăng nhập). */
    public void addFriend(boolean selected, String username, String fullName) {
        model.addRow(new Object[]{selected, username, fullName});
    }

    /** Tải bạn bè của mình (luồng nền) vào bảng chọn. */
    private void loadFriends() {
        if (!Session.isLoggedIn()) {
            return;
        }
        Async.run(() -> Services.friend().listFriends(""), list -> {
            friends.clear();
            friends.addAll(list);
            model.setRowCount(0);
            for (User u : list) {
                model.addRow(new Object[]{preselected.contains(u.getId()), u.getUsername(), u.getFullName()});
            }
        });
    }

    private void createGroup() {
        String name = groupNameField.getText().trim();
        List<Integer> memberIds = new ArrayList<>();
        for (int r = 0; r < model.getRowCount() && r < friends.size(); r++) {
            if (Boolean.TRUE.equals(model.getValueAt(r, COL_CHECK))) {
                memberIds.add(friends.get(r).getId());
            }
        }
        getPrimaryButton().setEnabled(false);
        boolean encrypted = encryptedBox.isSelected();
        Async.run(() -> Services.group().createGroup(name, memberIds, encrypted), group -> {
            dispose();
            if (onCreated != null) {
                onCreated.accept(group);
            }
        }, error -> {
            getPrimaryButton().setEnabled(true);
            Async.showError(error);
        });
    }

    private void filter(TableRowSorter<DefaultTableModel> sorter) {
        String text = searchField.getText().trim();
        sorter.setRowFilter(text.isEmpty() ? null
                : RowFilter.regexFilter("(?iu)" + Pattern.quote(text), COL_USERNAME, COL_FULLNAME));
    }

    private void updateSelectedLabel() {
        int n = 0;
        for (int r = 0; r < model.getRowCount(); r++) {
            if (Boolean.TRUE.equals(model.getValueAt(r, COL_CHECK))) {
                n++;
            }
        }
        selectedLabel.setText("Đã chọn " + n + " thành viên");
    }

    // Getter để gắn sự kiện thêm
    public JTextField getGroupNameField() { return groupNameField; }
    public JTextField getSearchField() { return searchField; }
    public JTable getTable() { return table; }
    public JCheckBox getEncryptedBox() { return encryptedBox; }
}
