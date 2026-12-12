package com.chatsystem.user.ui;

import com.chatsystem.common.Session;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.PersonResult;
import com.chatsystem.service.FriendService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * User. Tìm người dùng khác theo tên đăng nhập hoặc họ tên (wireframe user/12-find-people).
 * - Cột: tên đăng nhập, họ tên, quan hệ (Chưa kết bạn / Bạn bè / Đã gửi lời mời / Đã mời bạn / Đã chặn)
 * - Nút: Nhắn tin, + Tạo nhóm (với người đang chọn nếu là bạn), Chặn, Báo cáo spam, + Kết bạn (nút chính, ngoài cùng bên phải)
 * Tìm bằng nút "Tìm" hoặc phím Enter: máy chủ tìm không phân biệt hoa thường và dấu, không trả về người
 * đã chặn mình. Ô tìm chỉ để nhập từ khoá, không lọc lại các dòng đang hiện.
 */
public class FindPeoplePanel extends BaseTablePanel {

    // Thứ tự cột
    public static final int COL_USERNAME = 0;
    public static final int COL_FULLNAME = 1;
    public static final int COL_RELATION = 2;

    public static final String NOT_FRIEND = "Chưa kết bạn";
    public static final String FRIEND = "Bạn bè";
    public static final String REQUEST_SENT = "Đã gửi lời mời";
    public static final String REQUEST_RECEIVED = "Đã mời bạn";
    public static final String BLOCKED = "Đã chặn";

    private final FriendService friendService = Services.friend();

    private final JButton searchButton;
    private final JButton chatButton;
    private final JButton blockButton;
    private final JButton createGroupButton;
    private final JButton reportButton;
    private final JButton addFriendButton;

    /** Người đang hiện, cùng thứ tự với các dòng của model. */
    private final List<PersonResult> shown = new ArrayList<>();
    private Consumer<PersonResult> openChatHandler;

    public FindPeoplePanel() {
        super("Tìm người", new String[]{"Tên đăng nhập", "Họ tên", "Quan hệ"});

        // ----- Ô tìm + nút Tìm -----
        setSearchPlaceholder("Nhập tên đăng nhập hoặc họ tên");
        setLocalSearchEnabled(false);   // máy chủ tìm, bảng không lọc lại
        searchButton = addFilter(null, UiUtil.button("Tìm"));

        // ----- Nút thao tác: nút thường, nút nguy hiểm, nút chính ngoài cùng bên phải -----
        chatButton = addAction("Nhắn tin");
        createGroupButton = addAction("+ Tạo nhóm");
        blockButton = addAction(UiUtil.dangerButton("Chặn"));
        reportButton = addAction(UiUtil.dangerButton("Báo cáo spam"));
        addFriendButton = addAction(UiUtil.primaryButton("+ Kết bạn"));

        setColumnWidth(COL_USERNAME, 180);
        setColumnWidth(COL_FULLNAME, 280);
        setColumnWidth(COL_RELATION, 160);

        searchButton.addActionListener(e -> search());
        getSearchField().addActionListener(e -> search());   // Enter trong ô tìm
        chatButton.addActionListener(e -> chatWithSelected());
        createGroupButton.addActionListener(e -> createGroupWithSelected());
        blockButton.addActionListener(e -> blockSelected());
        reportButton.addActionListener(e -> reportSelected());
        addFriendButton.addActionListener(e -> addFriendSelected());
    }

    /**
     * Việc cần làm khi bấm "Nhắn tin": nhận người được chọn.
     * UserMainFrame dùng để chuyển sang màn "Tin nhắn" và mở chat riêng với người đó.
     */
    public void setOpenChatHandler(Consumer<PersonResult> handler) {
        this.openChatHandler = handler;
    }

    /** Tìm theo từ khoá đang nhập (luồng nền). */
    private void search() {
        if (!Session.isLoggedIn()) {
            return;
        }
        String keyword = getSearchField().getText().trim();
        if (keyword.isEmpty()) {
            shown.clear();
            setRows(new ArrayList<>());
            return;
        }
        searchButton.setEnabled(false);
        Async.run(() -> friendService.searchPeople(keyword), list -> {
            searchButton.setEnabled(true);
            shown.clear();
            shown.addAll(list);
            List<Object[]> rows = new ArrayList<>();
            for (PersonResult p : list) {
                rows.add(new Object[]{p.getUsername(), p.getFullName(), relationText(p.getRelation())});
            }
            setRows(rows);
        }, error -> {
            searchButton.setEnabled(true);
            Async.showError(error);
        });
    }

    /** Người đang chọn, hoặc null (đã nhắc người dùng chọn). */
    private PersonResult selected() {
        int row = getSelectedModelRow();
        if (row < 0 || row >= shown.size()) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một người trong danh sách.");
            return null;
        }
        return shown.get(row);
    }

    private void chatWithSelected() {
        PersonResult p = selected();
        if (p != null && openChatHandler != null) {
            openChatHandler.accept(p);
        }
    }

    /** Mở dialog tạo nhóm, tích sẵn người đang chọn. Nhóm chỉ thêm được bạn bè nên người lạ thì nhắc kết bạn trước. */
    private void createGroupWithSelected() {
        PersonResult p = selected();
        if (p == null) {
            return;
        }
        if (p.getRelation() != PersonResult.Relation.FRIEND) {
            JOptionPane.showMessageDialog(this,
                    "Chỉ thêm được bạn bè vào nhóm. Hãy kết bạn với " + p.getFullName() + " trước.",
                    "Tạo nhóm", JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        CreateGroupDialog dialog = new CreateGroupDialog(SwingUtilities.getWindowAncestor(this));
        dialog.preselect(p.getId());
        dialog.setVisible(true);
    }

    private void reportSelected() {
        PersonResult p = selected();
        if (p != null) {
            ReportSpamDialog.open(SwingUtilities.getWindowAncestor(this), p.getId(), p.getUsername(), p.getFullName());
        }
    }

    private void blockSelected() {
        PersonResult p = selected();
        if (p == null) {
            return;
        }
        if (p.getRelation() == PersonResult.Relation.BLOCKED) {
            JOptionPane.showMessageDialog(this, "Bạn đã chặn " + p.getFullName() + " rồi.");
            return;
        }
        int ok = JOptionPane.showConfirmDialog(this,
                "Chặn " + p.getFullName() + "? Hai bạn sẽ huỷ kết bạn và không nhắn tin cho nhau được.",
                "Chặn", JOptionPane.OK_CANCEL_OPTION, JOptionPane.WARNING_MESSAGE);
        if (ok != JOptionPane.OK_OPTION) {
            return;
        }
        Async.run(() -> {
            friendService.block(p.getId());
            return p;
        }, blocked -> {
            blocked.setRelation(PersonResult.Relation.BLOCKED);
            refreshRelation(blocked);
        });
    }

    /** "+ Kết bạn": gửi lời mời tới người đang chọn (lỗi hiện thành hộp thoại). */
    private void addFriendSelected() {
        PersonResult p = selected();
        if (p == null) {
            return;
        }
        Async.run(() -> {
            friendService.sendRequest(p.getId());
            return p;
        }, sent -> {
            sent.setRelation(PersonResult.Relation.REQUEST_SENT);
            refreshRelation(sent);
            JOptionPane.showMessageDialog(this, "Đã gửi lời mời kết bạn tới " + sent.getFullName() + ".",
                    "Kết bạn", JOptionPane.INFORMATION_MESSAGE);
        });
    }

    private void refreshRelation(PersonResult p) {
        int row = shown.indexOf(p);
        if (row >= 0) {
            getModel().setValueAt(relationText(p.getRelation()), row, COL_RELATION);
        }
    }

    private static String relationText(PersonResult.Relation r) {
        return switch (r) {
            case FRIEND -> FRIEND;
            case REQUEST_SENT -> REQUEST_SENT;
            case REQUEST_RECEIVED -> REQUEST_RECEIVED;
            case BLOCKED -> BLOCKED;
            default -> NOT_FRIEND;
        };
    }

    // Getter để gắn sự kiện thêm
    public JButton getSearchButton() { return searchButton; }
    public JButton getChatButton() { return chatButton; }
    public JButton getBlockButton() { return blockButton; }
    public JButton getCreateGroupButton() { return createGroupButton; }
    public JButton getReportButton() { return reportButton; }
    public JButton getAddFriendButton() { return addFriendButton; }
}
