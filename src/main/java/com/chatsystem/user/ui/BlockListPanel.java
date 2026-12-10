package com.chatsystem.user.ui;

import com.chatsystem.common.Session;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.BlockedUser;
import com.chatsystem.service.FriendService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Màn "Đã chặn": danh sách người mình đã chặn (tên đăng nhập, họ tên, ngày chặn), tìm theo tên,
 * sắp xếp theo ngày chặn / tên, nút Làm mới và Bỏ chặn (có hộp xác nhận).
 * Chặn thêm người thì dùng màn Bạn bè, Tìm người hoặc menu trong khung chat. Tự tải lại mỗi lần mở màn.
 */
public class BlockListPanel extends BaseTablePanel {

    public static final int COL_USERNAME = 0;
    public static final int COL_FULLNAME = 1;
    public static final int COL_BLOCKED_AT = 2;

    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final FriendService friendService = Services.friend();
    private final JButton refreshButton;
    private final JButton unblockButton;

    /** Các dòng đang hiện, cùng thứ tự với model của bảng (để biết dòng chọn là ai). */
    private List<BlockedUser> rows = new ArrayList<>();

    public BlockListPanel() {
        super("Đã chặn", new String[]{"Tên đăng nhập", "Họ tên", "Ngày chặn"});

        setSearchPlaceholder("Tìm theo tên đăng nhập hoặc họ tên");
        setSearchColumns(COL_USERNAME, COL_FULLNAME);
        addSortOption("Mới chặn nhất", COL_BLOCKED_AT, SortOrder.DESCENDING);
        addSortOption("Tên (A-Z)", COL_FULLNAME, SortOrder.ASCENDING);

        refreshButton = addAction("Làm mới");
        unblockButton = addAction(UiUtil.dangerButton("Bỏ chặn"));

        setColumnWidth(COL_USERNAME, 180);
        setColumnWidth(COL_FULLNAME, 280);
        setColumnWidth(COL_BLOCKED_AT, 160);

        refreshButton.addActionListener(e -> reload());
        unblockButton.addActionListener(e -> unblockSelected());
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                reload();
            }
        });
    }

    /** Tải lại danh sách người đã chặn (luồng nền), xong thì vẽ lại bảng. */
    public void reload() {
        if (!Session.isLoggedIn()) {
            return;
        }
        Async.run(friendService::listBlocked, list -> {
            rows = list;
            List<Object[]> data = new ArrayList<>();
            for (BlockedUser u : list) {
                data.add(new Object[]{u.getUsername(), u.getFullName(),
                        u.getBlockedAt() == null ? "" : u.getBlockedAt().format(DATE_FMT)});
            }
            setRows(data);
        });
    }

    private void unblockSelected() {
        int row = getSelectedModelRow();
        if (row < 0 || row >= rows.size()) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một người trong danh sách.", "Đã chặn",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        BlockedUser u = rows.get(row);
        UnblockDialog dialog = new UnblockDialog(SwingUtilities.getWindowAncestor(this), u.getUsername(), u.getFullName());
        dialog.setVisible(true);   // dialog modal: chờ người dùng bấm
        if (dialog.isConfirmed()) {
            Async.runVoid(() -> friendService.unblock(u.getId()), this::reload);
        }
    }

    public JButton getRefreshButton() { return refreshButton; }
    public JButton getUnblockButton() { return unblockButton; }
}
