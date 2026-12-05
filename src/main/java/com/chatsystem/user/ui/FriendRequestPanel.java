package com.chatsystem.user.ui;

import com.chatsystem.common.Session;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.FriendRequest;
import com.chatsystem.service.FriendService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Người dùng. Danh sách lời mời kết bạn đang chờ.
 * - Cột: tên đăng nhập, họ tên, thời gian gửi (yyyy-MM-dd HH:mm)
 * - Lọc theo tên; sắp xếp theo thời gian gửi
 * - Đồng ý (thêm 2 dòng friendships, xoá lời mời) / Từ chối (xoá lời mời)
 * Dữ liệu: lời mời gửi tới người đang đăng nhập qua {@link FriendService}.
 * Tải lại mỗi lần mở màn và sau mỗi lần đồng ý / từ chối.
 */
public class FriendRequestPanel extends BaseTablePanel {

    // Thứ tự cột
    public static final int COL_USERNAME = 0;
    public static final int COL_FULLNAME = 1;
    public static final int COL_SENT_AT = 2;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final FriendService friendService = Services.friend();

    private final JButton rejectButton;
    private final JButton acceptButton;

    /** Lời mời đang hiện, cùng thứ tự với các dòng của model (để biết dòng chọn là ai). */
    private final List<FriendRequest> shown = new ArrayList<>();

    public FriendRequestPanel() {
        super("Lời mời kết bạn", new String[]{"Tên đăng nhập", "Họ tên", "Thời gian gửi"});

        // ----- Bộ lọc -----
        setSearchPlaceholder("Tìm theo tên");
        setSearchColumns(COL_USERNAME, COL_FULLNAME);

        // ----- Sắp xếp: mặc định lời mời mới nhất lên đầu -----
        addSortOption("Mới nhất", COL_SENT_AT, SortOrder.DESCENDING);
        addSortOption("Cũ nhất", COL_SENT_AT, SortOrder.ASCENDING);
        addSortOption("Tên (A-Z)", COL_FULLNAME, SortOrder.ASCENDING);

        // ----- Nút thao tác: nút nguy hiểm trước, nút chính ngoài cùng bên phải -----
        rejectButton = addAction(UiUtil.dangerButton("Từ chối"));
        acceptButton = addAction(UiUtil.primaryButton("Đồng ý"));

        setColumnWidth(COL_USERNAME, 180);
        setColumnWidth(COL_FULLNAME, 280);
        setColumnWidth(COL_SENT_AT, 160);

        // ----- Sự kiện -----
        acceptButton.addActionListener(e -> acceptSelected());
        rejectButton.addActionListener(e -> rejectSelected());
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                reload();   // mở màn thì tải lại, có thể vừa có lời mời mới
            }
        });

        reload();
    }

    /** Tải lại lời mời gửi tới người đang đăng nhập (luồng nền). */
    public void reload() {
        if (!Session.isLoggedIn()) {
            return;
        }
        Async.run(friendService::listIncomingRequests, this::showRequests);
    }

    private void showRequests(List<FriendRequest> requests) {
        shown.clear();
        shown.addAll(requests);
        List<Object[]> rows = new ArrayList<>();
        for (FriendRequest r : requests) {
            rows.add(new Object[]{r.getSender().getUsername(), r.getSender().getFullName(),
                    r.getCreatedAt() == null ? "" : r.getCreatedAt().format(TIME)});
        }
        setRows(rows);
    }

    /** Lời mời ở dòng đang chọn; chưa chọn thì báo và trả về null. */
    private FriendRequest selectedRequest() {
        int row = getSelectedModelRow();
        if (row < 0 || row >= shown.size()) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một lời mời.", "Lời mời kết bạn",
                    JOptionPane.INFORMATION_MESSAGE);
            return null;
        }
        return shown.get(row);
    }

    private void acceptSelected() {
        FriendRequest r = selectedRequest();
        if (r == null) {
            return;
        }
        int senderId = r.getSender().getId();
        // Lỗi (lời mời không còn...) vẫn hiện hộp thoại, rồi tải lại cho đúng
        Async.run(() -> {
            friendService.acceptRequest(senderId);
            return null;
        }, ok -> {
            reload();
            JOptionPane.showMessageDialog(this, "Bạn và " + r.getSender().getFullName() + " đã là bạn bè.",
                    "Lời mời kết bạn", JOptionPane.INFORMATION_MESSAGE);
        }, err -> {
            Async.showError(err);
            reload();
        });
    }

    private void rejectSelected() {
        FriendRequest r = selectedRequest();
        if (r == null) {
            return;
        }
        int senderId = r.getSender().getId();
        Async.runVoid(() -> friendService.rejectRequest(senderId), this::reload);
    }

    // Getter để các màn khác gắn thêm sự kiện
    public JButton getRejectButton() { return rejectButton; }
    public JButton getAcceptButton() { return acceptButton; }
}
