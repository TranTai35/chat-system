package com.chatsystem.user.ui;

import com.chatsystem.common.Session;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.User;
import com.chatsystem.service.FriendService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.util.ArrayList;
import java.util.List;

/**
 * Người dùng. Danh sách bạn bè.
 * - Cột: chấm trạng thái, tên đăng nhập, họ tên, trạng thái (Online / Offline)
 * - Lọc theo tên, lọc theo trạng thái; sắp xếp theo tên
 * - Nhắn tin, huỷ kết bạn, chặn (chặn thì huỷ kết bạn luôn, người đó không gửi lời mời lại được)
 * Dữ liệu: bạn bè của người đang đăng nhập qua {@link FriendService}; trạng thái online tính theo
 * last_seen (UserDao.onlineSql). Tải lại mỗi lần mở màn và sau khi huỷ kết bạn / chặn.
 */
public class FriendListPanel extends BaseTablePanel {

    // Thứ tự cột
    public static final int COL_DOT = 0;
    public static final int COL_USERNAME = 1;
    public static final int COL_FULLNAME = 2;
    public static final int COL_STATUS = 3;

    public static final String ONLINE = StatusCellRenderer.ONLINE;
    public static final String OFFLINE = StatusCellRenderer.OFFLINE;
    private static final String ALL = "Tất cả";

    private final FriendService friendService = Services.friend();

    private final JComboBox<String> statusFilter;
    private final JButton chatButton;
    private final JButton unfriendButton;
    private final JButton blockButton;

    /** Bạn bè vừa tải từ CSDL. */
    private List<User> friends = new ArrayList<>();
    /** Bạn bè đang hiện trên bảng, cùng thứ tự với các dòng của model (để biết dòng chọn là ai). */
    private final List<User> shown = new ArrayList<>();

    public FriendListPanel() {
        super("Bạn bè", new String[]{"", "Tên đăng nhập", "Họ tên", "Trạng thái"});

        // ----- Bộ lọc -----
        setSearchPlaceholder("Tìm theo tên");
        setSearchColumns(COL_USERNAME, COL_FULLNAME);
        statusFilter = addFilter("Trạng thái:", new JComboBox<>(new String[]{ALL, ONLINE, OFFLINE}));

        // ----- Sắp xếp -----
        addSortOption("Tên (A-Z)", COL_FULLNAME, SortOrder.ASCENDING);
        addSortOption("Tên (Z-A)", COL_FULLNAME, SortOrder.DESCENDING);

        // ----- Nút thao tác: nút thường trước, nút nguy hiểm sau -----
        chatButton = addAction("Nhắn tin");   // chat riêng làm ở đợt sau
        unfriendButton = addAction(UiUtil.dangerButton("Huỷ kết bạn"));
        blockButton = addAction(UiUtil.dangerButton("Chặn"));

        // ----- Cột trạng thái: chấm màu + chữ màu -----
        StatusCellRenderer.installDotColumn(getTable(), COL_DOT);
        getTable().getColumnModel().getColumn(COL_STATUS).setCellRenderer(StatusCellRenderer.text());

        setColumnWidth(COL_USERNAME, 180);
        setColumnWidth(COL_FULLNAME, 280);
        setColumnWidth(COL_STATUS, 120);

        // ----- Sự kiện -----
        statusFilter.addActionListener(e -> showFriends());
        unfriendButton.addActionListener(e -> unfriendSelected());
        blockButton.addActionListener(e -> blockSelected());
        // Mỗi lần mở màn (bấm "Bạn bè" trên menu) thì tải lại, vì trạng thái online có thể đã đổi
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                reload();
            }
        });

        reload();
    }

    /** Tải lại bạn bè của người đang đăng nhập (luồng nền), xong thì vẽ lại bảng. */
    public void reload() {
        if (!Session.isLoggedIn()) {
            return;
        }
        Async.run(() -> friendService.listFriends(""), list -> {
            friends = list;
            showFriends();
        });
    }

    /** Đổ danh sách bạn bè lên bảng theo bộ lọc trạng thái; ô tìm theo tên lọc tiếp trên bảng. */
    private void showFriends() {
        Object status = statusFilter.getSelectedItem();
        shown.clear();
        List<Object[]> rows = new ArrayList<>();
        for (User u : friends) {
            String s = StatusCellRenderer.of(u.isOnline());
            if (ALL.equals(status) || s.equals(status)) {
                shown.add(u);
                rows.add(new Object[]{s, u.getUsername(), u.getFullName(), s});
            }
        }
        setRows(rows);
    }

    /** Người bạn ở dòng đang chọn; chưa chọn thì báo và trả về null. */
    private User selectedFriend() {
        int row = getSelectedModelRow();
        if (row < 0 || row >= shown.size()) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một người bạn.", "Bạn bè",
                    JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        return shown.get(row);
    }

    private void unfriendSelected() {
        User friend = selectedFriend();
        if (friend == null || !confirm("Huỷ kết bạn với " + friend.getFullName() + " (" + friend.getUsername() + ")?",
                "Huỷ kết bạn")) {
            return;
        }
        Async.runVoid(() -> friendService.unfriend(friend.getId()), this::reload);
    }

    private void blockSelected() {
        User friend = selectedFriend();
        if (friend == null || !confirm("Chặn " + friend.getFullName() + " (" + friend.getUsername() + ")?\n"
                + "Hai bạn sẽ không còn là bạn bè và người này không gửi lại lời mời kết bạn được.", "Chặn")) {
            return;
        }
        Async.runVoid(() -> friendService.block(friend.getId()), this::reload);
    }

    private boolean confirm(String message, String title) {
        return JOptionPane.showConfirmDialog(this, message, title, JOptionPane.YES_NO_OPTION,
                JOptionPane.WARNING_MESSAGE) == JOptionPane.YES_OPTION;
    }

    // Getter để các màn khác gắn thêm sự kiện (Nhắn tin: chat riêng ở đợt sau)
    public JComboBox<String> getStatusFilter() { return statusFilter; }
    public JButton getChatButton() { return chatButton; }
    public JButton getUnfriendButton() { return unfriendButton; }
    public JButton getBlockButton() { return blockButton; }
}
