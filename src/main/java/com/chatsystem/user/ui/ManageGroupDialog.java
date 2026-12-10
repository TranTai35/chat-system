package com.chatsystem.user.ui;

import com.chatsystem.common.Session;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseDialog;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.common.ui.FormPanel;
import com.chatsystem.common.ui.Theme;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.GroupMember;
import com.chatsystem.model.User;
import com.chatsystem.net.PushEvent;
import com.chatsystem.service.FriendService;
import com.chatsystem.service.GroupService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.*;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * User. Dialog quản lý nhóm chat (wireframe user/03-manage-group-dialog).
 * Mọi người trong nhóm xem được danh sách thành viên và rời nhóm; chỉ admin của nhóm được đổi tên,
 * thêm / xoá thành viên, gán hoặc bỏ admin (service kiểm tra, nút chỉ bị khoá cho gọn giao diện).
 * Mỗi thao tác gửi lên {@code GroupService} ngay, không cần bấm "Đóng" để lưu.
 * Mở từ khung chat:
 * <pre>
 * ManageGroupDialog dialog = new ManageGroupDialog(window, groupId, "Nhóm đồ án Java", false);
 * dialog.setVisible(true);
 * if (dialog.hasLeft()) { ... }   // mình vừa rời nhóm
 * </pre>
 */
public class ManageGroupDialog extends BaseDialog {

    // Thứ tự cột
    public static final int COL_USERNAME = 0;
    public static final int COL_FULLNAME = 1;
    public static final int COL_ROLE = 2;

    public static final String ADMIN = "Admin";
    public static final String MEMBER = "Thành viên";

    private final GroupService groupService = Services.group();
    private final FriendService friendService = Services.friend();
    private final int groupId;

    private final JTextField groupNameField;
    private final JButton renameButton;
    private final JCheckBox encryptBox;
    private final BaseTablePanel members;
    private final JButton addMemberButton;
    private final JButton makeAdminButton;
    private final JButton removeButton;
    private final JButton blockButton;
    private final JButton leaveButton;

    /** Thành viên đang hiện, cùng thứ tự với các dòng của model. */
    private final List<GroupMember> shown = new ArrayList<>();
    private boolean left;

    /** Hàm nghe sự kiện nhóm, gắn ở constructor (xem {@link #onGroupPush}). */
    private Consumer<PushEvent> pushListener;

    /** Xem thử giao diện (dữ liệu giả, không gọi máy chủ). */
    public ManageGroupDialog(Window owner, String groupName) {
        this(owner, 0, groupName, true);
    }

    public ManageGroupDialog(Window owner, int groupId, String groupName, boolean encrypted) {
        super(owner, "Quản lý nhóm", "Chỉ admin của nhóm được sửa");
        this.groupId = groupId;

        // ----- Tên nhóm (kèm nút Đổi tên) và Mã hoá -----
        FormPanel form = new FormPanel();
        groupNameField = UiUtil.textField("", 20);
        groupNameField.setText(groupName);
        renameButton = UiUtil.button("Đổi tên");
        JPanel nameRow = new JPanel(new BorderLayout(Theme.GAP, 0));
        nameRow.setOpaque(false);
        nameRow.add(groupNameField, BorderLayout.CENTER);
        nameRow.add(renameButton, BorderLayout.EAST);
        form.addField("Tên nhóm", nameRow);

        // Trạng thái mã hoá chỉ để xem; bật mã hoá thuộc phần mã hoá nhóm làm sau
        encryptBox = new JCheckBox("Nhóm mã hoá đầu cuối", encrypted);
        encryptBox.setOpaque(false);
        encryptBox.setEnabled(false);
        JPanel encryptRow = new JPanel(new FlowLayout(FlowLayout.LEFT, Theme.GAP, 0));
        encryptRow.setOpaque(false);
        encryptRow.add(encryptBox);
        encryptRow.add(UiUtil.muted("(biểu tượng khoá hiện ở danh sách hội thoại)"));
        form.addField("Mã hoá", encryptRow);

        // ----- Bảng thành viên: tiêu đề và các nút cùng hàng, nút nguy hiểm sau cùng -----
        members = new BaseTablePanel("Thành viên", new String[]{"Tên đăng nhập", "Họ tên", "Vai trò"});
        members.setSearchPlaceholder("Tìm theo tên");
        members.setSearchColumns(COL_USERNAME, COL_FULLNAME);
        members.setBorder(BorderFactory.createEmptyBorder());   // dialog đã có lề
        members.setOpaque(false);
        members.setColumnWidth(COL_FULLNAME, 220);
        addMemberButton = members.addAction("+ Thêm thành viên");
        makeAdminButton = members.addAction("Gán / bỏ admin");
        removeButton = members.addAction(UiUtil.dangerButton("Xoá khỏi nhóm"));
        blockButton = members.addAction(UiUtil.dangerButton("Chặn"));
        leaveButton = members.addAction(UiUtil.dangerButton("Rời nhóm"));
        members.setPreferredSize(new Dimension(700, 270));

        JPanel content = new JPanel(new BorderLayout(0, Theme.GAP));
        content.setOpaque(false);
        content.add(form, BorderLayout.NORTH);
        content.add(members, BorderLayout.CENTER);

        setContent(content);
        setViewOnly();   // mọi thao tác lưu ngay, nút chính chỉ còn "Đóng"
        finish();

        renameButton.addActionListener(e -> rename());
        addMemberButton.addActionListener(e -> addMember());
        makeAdminButton.addActionListener(e -> toggleAdmin());
        removeButton.addActionListener(e -> removeSelected());
        blockButton.addActionListener(e -> blockSelected());
        leaveButton.addActionListener(e -> leave());

        if (groupId > 0 && Session.isLoggedIn()) {
            setAdminControls(false);   // chờ biết mình có là admin nhóm không
            reload();
            pushListener = this::onGroupPush;
            Services.addPushListener(pushListener);
        } else {
            loadMockData();
        }
    }

    /**
     * Người khác sửa nhóm lúc dialog đang mở (gán / bỏ admin, thêm / xoá thành viên): máy chủ đẩy
     * {@code GROUP_CHANGED} nên tải lại thành viên và quyền của mình; bị xoá khỏi nhóm thì đóng dialog.
     * Chạy ở luồng socket nên cập nhật giao diện qua {@code invokeLater}.
     */
    private void onGroupPush(PushEvent event) {
        if (!Integer.valueOf(groupId).equals(event.payload())) {
            return;
        }
        if (PushEvent.GROUP_CHANGED.equals(event.type())) {
            SwingUtilities.invokeLater(this::reload);
        } else if (PushEvent.GROUP_REMOVED.equals(event.type())) {
            SwingUtilities.invokeLater(() -> {
                left = true;
                dispose();
                JOptionPane.showMessageDialog(getOwner(), "Bạn không còn ở trong nhóm này.");
            });
        }
    }

    @Override
    public void dispose() {
        if (pushListener != null) {
            Services.removePushListener(pushListener);
        }
        super.dispose();
    }

    /** Mình đã rời nhóm (hoặc bị xoá khỏi nhóm) trong dialog này chưa. */
    public boolean hasLeft() {
        return left;
    }

    /** Thêm 1 thành viên vào bảng (dùng khi xem thử giao diện). */
    public void addMember(String username, String fullName, String role) {
        members.addRow(username, fullName, role);
    }

    /** Dữ liệu giả khớp wireframe: 3 thành viên, 1 admin. */
    private void loadMockData() {
        addMember("taitp", "Trần Phước Tài", ADMIN);
        addMember("khangndh", "Nguyễn Đặng Hoàng Khang", MEMBER);
        addMember("nhanntt", "Nguyễn Trần Trung Nhân", MEMBER);
    }

    // ------------------------------------------------------------------ dữ liệu

    /** Tải lại thành viên (luồng nền) và bật / khoá nút theo việc mình có là admin nhóm không. */
    private void reload() {
        Async.run(() -> groupService.listMembers(groupId, false), list -> {
            shown.clear();
            shown.addAll(list);
            int me = Session.currentUserId();
            boolean admin = false;
            List<Object[]> rows = new ArrayList<>();
            for (GroupMember m : list) {
                rows.add(new Object[]{m.getUsername(), m.getFullName(), m.isAdmin() ? ADMIN : MEMBER});
                if (m.getUserId() == me && m.isAdmin()) {
                    admin = true;
                }
            }
            members.setRows(rows);
            setAdminControls(admin);
        }, error -> {
            // Không còn là thành viên (bị xoá lúc đang mở dialog): đóng lại
            left = true;
            dispose();
            Async.showError(error);
        });
    }

    private void setAdminControls(boolean admin) {
        groupNameField.setEditable(admin);
        renameButton.setEnabled(admin);
        addMemberButton.setEnabled(admin);
        makeAdminButton.setEnabled(admin);
        removeButton.setEnabled(admin);
    }

    private GroupMember selectedMember() {
        int row = members.getSelectedModelRow();
        if (row < 0 || row >= shown.size()) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một thành viên.");
            return null;
        }
        return shown.get(row);
    }

    // ------------------------------------------------------------------ thao tác

    private void rename() {
        String newName = groupNameField.getText().trim();
        Async.run(() -> groupService.renameGroup(groupId, newName), group -> {
            groupNameField.setText(group.getName());
            JOptionPane.showMessageDialog(this, "Đã đổi tên nhóm.", "Quản lý nhóm", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    /** Chọn bạn bè chưa ở trong nhóm rồi thêm vào. */
    private void addMember() {
        Async.run(() -> Services.friend().listFriends(""), friends -> {
            Set<Integer> inGroup = new HashSet<>();
            for (GroupMember m : shown) {
                inGroup.add(m.getUserId());
            }
            List<User> candidates = new ArrayList<>();
            for (User u : friends) {
                if (!inGroup.contains(u.getId())) {
                    candidates.add(u);
                }
            }
            if (candidates.isEmpty()) {
                JOptionPane.showMessageDialog(this, "Tất cả bạn bè của bạn đã ở trong nhóm.");
                return;
            }
            String[] labels = new String[candidates.size()];
            for (int i = 0; i < labels.length; i++) {
                labels[i] = candidates.get(i).getFullName() + " (" + candidates.get(i).getUsername() + ")";
            }
            JList<String> list = new JList<>(labels);
            JScrollPane scroll = new JScrollPane(list);
            scroll.setPreferredSize(new Dimension(320, 180));
            int ok = JOptionPane.showConfirmDialog(this, scroll, "Chọn bạn bè để thêm vào nhóm",
                    JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
            if (ok != JOptionPane.OK_OPTION || list.isSelectionEmpty()) {
                return;
            }
            List<Integer> ids = new ArrayList<>();
            for (int index : list.getSelectedIndices()) {
                ids.add(candidates.get(index).getId());
            }
            Async.run(() -> groupService.addMembers(groupId, ids), group -> reload());
        });
    }

    /** Người chưa là admin thì gán, đã là admin thì bỏ quyền (service chặn bỏ admin cuối cùng). */
    private void toggleAdmin() {
        GroupMember m = selectedMember();
        if (m == null) {
            return;
        }
        boolean makeAdmin = !m.isAdmin();
        Async.run(() -> {
            groupService.setAdmin(groupId, m.getUserId(), makeAdmin);
            return Boolean.TRUE;
        }, ok -> reload());
    }

    private void removeSelected() {
        GroupMember m = selectedMember();
        if (m == null) {
            return;
        }
        if (m.getUserId() == Session.currentUserId()) {
            leave();
            return;
        }
        int ok = JOptionPane.showConfirmDialog(this, "Xoá " + m.getFullName() + " khỏi nhóm?",
                "Xoá khỏi nhóm", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (ok != JOptionPane.OK_OPTION) {
            return;
        }
        Async.run(() -> {
            groupService.removeMember(groupId, m.getUserId());
            return Boolean.TRUE;
        }, done -> reload());
    }

    /** Chặn thành viên đang chọn (ai trong nhóm cũng chặn được, không cần là admin). Người bị chặn vẫn ở trong nhóm. */
    private void blockSelected() {
        GroupMember m = selectedMember();
        if (m == null) {
            return;
        }
        if (groupId <= 0) {
            return;   // xem thử giao diện, không có máy chủ
        }
        if (m.getUserId() == Session.currentUserId()) {
            JOptionPane.showMessageDialog(this, "Bạn không thể tự chặn chính mình.");
            return;
        }
        int ok = JOptionPane.showConfirmDialog(this, "Chặn " + m.getFullName() + " (" + m.getUsername() + ")?\n"
                + "Hai bạn sẽ không còn là bạn bè và không nhắn riêng hay gửi lời mời kết bạn cho nhau được.\n"
                + "Người này vẫn ở trong nhóm. Xem lại ở mục \"Đã chặn\".",
                "Chặn", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (ok != JOptionPane.OK_OPTION) {
            return;
        }
        Async.runVoid(() -> friendService.block(m.getUserId()), () ->
                JOptionPane.showMessageDialog(this, "Đã chặn " + m.getFullName() + ".", "Chặn",
                        JOptionPane.INFORMATION_MESSAGE));
    }

    private void leave() {
        int ok = JOptionPane.showConfirmDialog(this, "Rời khỏi nhóm này?",
                "Rời nhóm", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (ok != JOptionPane.OK_OPTION) {
            return;
        }
        Async.run(() -> {
            groupService.leaveGroup(groupId);
            return Boolean.TRUE;
        }, done -> {
            left = true;
            dispose();
        });
    }

    // Getter để gắn sự kiện thêm
    public JTextField getGroupNameField() { return groupNameField; }
    public JButton getRenameButton() { return renameButton; }
    public JCheckBox getEncryptBox() { return encryptBox; }
    public BaseTablePanel getMembersPanel() { return members; }
    public JButton getAddMemberButton() { return addMemberButton; }
    public JButton getMakeAdminButton() { return makeAdminButton; }
    public JButton getRemoveButton() { return removeButton; }
    public JButton getBlockButton() { return blockButton; }
    public JButton getLeaveButton() { return leaveButton; }
}
