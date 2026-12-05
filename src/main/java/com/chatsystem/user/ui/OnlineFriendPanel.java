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
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Người dùng. Danh sách bạn bè đang online.
 * - Cột: chấm online, tên đăng nhập, họ tên
 * - Lọc theo tên
 * - Nhắn tin (mở khung chat riêng), + Tạo nhóm (mở dialog tạo nhóm với người đang chọn)
 * Dữ liệu: bạn bè đang online của người đang đăng nhập qua {@link FriendService}
 * (is_online + last_seen trong 3 phút, điều kiện chung UserDao.onlineSql). Tải lại mỗi lần mở màn.
 */
public class OnlineFriendPanel extends BaseTablePanel {

    // Thứ tự cột
    public static final int COL_DOT = 0;
    public static final int COL_USERNAME = 1;
    public static final int COL_FULLNAME = 2;

    private final FriendService friendService = Services.friend();

    private final JButton createGroupButton;
    private final JButton chatButton;

    /** Bạn đang hiện, cùng thứ tự với các dòng của model. */
    private final List<User> shown = new ArrayList<>();
    private Consumer<User> openChatHandler;

    public OnlineFriendPanel() {
        super("Bạn bè đang online", new String[]{"", "Tên đăng nhập", "Họ tên"});

        // ----- Bộ lọc -----
        setSearchPlaceholder("Tìm theo tên");
        setSearchColumns(COL_USERNAME, COL_FULLNAME);

        // ----- Nút thao tác: nút chính "Nhắn tin" ngoài cùng bên phải -----
        createGroupButton = addAction("+ Tạo nhóm");
        chatButton = addAction(UiUtil.primaryButton("Nhắn tin"));

        StatusCellRenderer.installDotColumn(getTable(), COL_DOT);
        setColumnWidth(COL_USERNAME, 180);
        setColumnWidth(COL_FULLNAME, 280);

        // Mở dialog tạo nhóm (logic tạo nhóm do Khang nối)
        createGroupButton.addActionListener(e ->
                new CreateGroupDialog(SwingUtilities.getWindowAncestor(this)).setVisible(true));

        // Nhắn tin: nút hoặc bấm đúp 1 dòng
        chatButton.addActionListener(e -> openChatWithSelected());
        getTable().addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2) {
                    openChatWithSelected();
                }
            }
        });
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                reload();   // trạng thái online đổi liên tục, mở màn là tải lại
            }
        });

        reload();
    }

    /**
     * Việc cần làm khi bấm "Nhắn tin": nhận người bạn được chọn.
     * UserMainFrame dùng để chuyển sang màn "Tin nhắn" và mở chat riêng với người đó.
     */
    public void setOpenChatHandler(Consumer<User> handler) {
        this.openChatHandler = handler;
    }

    /** Tải lại bạn bè đang online (luồng nền). */
    public void reload() {
        if (!Session.isLoggedIn()) {
            return;
        }
        Async.run(friendService::listOnlineFriends, list -> {
            shown.clear();
            shown.addAll(list);
            List<Object[]> rows = new ArrayList<>();
            for (User u : list) {
                rows.add(new Object[]{StatusCellRenderer.ONLINE, u.getUsername(), u.getFullName()});
            }
            setRows(rows);
        });
    }

    private void openChatWithSelected() {
        int row = getSelectedModelRow();
        if (row < 0 || row >= shown.size()) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một người bạn.", "Bạn bè đang online",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        if (openChatHandler != null) {
            openChatHandler.accept(shown.get(row));
        }
    }

    // Getter để các màn khác gắn thêm sự kiện
    public JButton getCreateGroupButton() { return createGroupButton; }
    public JButton getChatButton() { return chatButton; }
}
