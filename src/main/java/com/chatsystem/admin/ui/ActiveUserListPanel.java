package com.chatsystem.admin.ui;

import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.UserStats;
import com.chatsystem.service.Services;
import com.chatsystem.service.StatsService;

import javax.swing.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.text.Collator;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Admin 8. Danh sách người dùng hoạt động trong một khoảng thời gian.
 * - Cột: số lần mở ứng dụng, số người đã chat, số nhóm đã chat (trong khoảng Từ / Đến)
 * - Sắp xếp theo tên / thời gian tạo
 * - Lọc theo tên (ô tìm kiếm), lọc theo cột "Mở ứng dụng": chọn =, &lt;, &gt; và nhập số
 * Chọn khoảng ngày / phép lọc rồi bấm "Xem" (hoặc Enter). Ô ngày để trống = không giới hạn;
 * ô "Đến" lấy hết ngày cuối. "Số người đã chat" đếm số cuộc chat riêng có tin do người đó gửi.
 * Dữ liệu lấy qua {@link StatsService#listActiveUsers}, tải lại mỗi lần mở màn.
 */
public class ActiveUserListPanel extends BaseTablePanel {

    public static final int COL_USERNAME = 0;
    public static final int COL_FULLNAME = 1;
    public static final int COL_CREATED = 2;
    public static final int COL_APP_OPENS = 3;
    public static final int COL_PEOPLE_CHATTED = 4;
    public static final int COL_GROUPS_CHATTED = 5;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final StatsService statsService = Services.stats();

    private final JTextField fromField;
    private final JTextField toField;
    private final JComboBox<String> operatorBox;
    private final JTextField countField;
    private final JButton viewButton;

    public ActiveUserListPanel() {
        super("Người dùng hoạt động", new String[]{
                "Tên đăng nhập", "Họ tên", "Ngày tạo", "Mở ứng dụng", "Số người đã chat", "Số nhóm đã chat"});

        // ----- Bộ lọc -----
        setSearchPlaceholder("Tìm theo tên");
        setSearchColumns(COL_USERNAME, COL_FULLNAME);
        fromField = addFilter("Từ:", UiUtil.textField("yyyy-MM-dd", 10));
        toField = addFilter("Đến:", UiUtil.textField("yyyy-MM-dd", 10));
        operatorBox = addFilter("Số hoạt động:", new JComboBox<>(new String[]{"=", "<", ">"}));
        countField = addFilter(null, UiUtil.textField("Số", 5));

        // ----- Sắp xếp (họ tên so sánh theo tiếng Việt) -----
        getSorter().setComparator(COL_FULLNAME, Collator.getInstance(Locale.forLanguageTag("vi-VN")));
        addSortOption("Tên (A-Z)", COL_FULLNAME, SortOrder.ASCENDING);
        addSortOption("Tên (Z-A)", COL_FULLNAME, SortOrder.DESCENDING);
        addSortOption("Mới tạo nhất", COL_CREATED, SortOrder.DESCENDING);
        addSortOption("Cũ nhất", COL_CREATED, SortOrder.ASCENDING);

        // ----- Nút thao tác -----
        viewButton = addAction(UiUtil.primaryButton("Xem"));

        setColumnWidth(COL_USERNAME, 120);
        setColumnWidth(COL_FULLNAME, 200);
        setColumnWidth(COL_CREATED, 100);
        setColumnWidth(COL_APP_OPENS, 110);
        setColumnWidth(COL_PEOPLE_CHATTED, 130);
        setColumnWidth(COL_GROUPS_CHATTED, 130);

        // ----- Sự kiện: Xem / Enter ở ô ngày, ô số thì tải lại -----
        viewButton.addActionListener(e -> loadData());
        fromField.addActionListener(e -> loadData());
        toField.addActionListener(e -> loadData());
        countField.addActionListener(e -> loadData());
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                loadData();
            }
        });
    }

    /** Tải danh sách ở luồng nền. Ngày sai dạng, "Từ" sau "Đến", ô số sai: service báo lỗi, hiện hộp thoại. */
    private void loadData() {
        String from = fromField.getText();
        String to = toField.getText();
        String operator = (String) operatorBox.getSelectedItem();
        String count = countField.getText();
        viewButton.setEnabled(false);
        Async.run(() -> statsService.listActiveUsers(from, to, null, operator, count), list -> {
            List<Object[]> rows = new ArrayList<>();
            for (UserStats u : list) {
                rows.add(new Object[]{u.getUsername(), u.getFullName(), u.getCreatedAt().format(DATE),
                        u.getAppOpens(), u.getPeopleChatted(), u.getGroupsChatted()});
            }
            setRows(rows);
            viewButton.setEnabled(true);
        }, error -> {
            viewButton.setEnabled(true);
            Async.showError(error);
        });
    }

    public JTextField getFromField() { return fromField; }
    public JTextField getToField() { return toField; }
    public JComboBox<String> getOperatorBox() { return operatorBox; }
    public JTextField getCountField() { return countField; }
    public JButton getViewButton() { return viewButton; }
}
