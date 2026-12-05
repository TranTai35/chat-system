package com.chatsystem.admin.ui;

import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.LoginRecord;
import com.chatsystem.service.StatsService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Admin 2. Danh sách đăng nhập theo thứ tự thời gian (mới nhất lên đầu).
 * Cột: thời gian, tên đăng nhập, họ tên.
 * <ul>
 *   <li>Lọc theo khoảng ngày (ô Từ / Đến dạng yyyy-MM-dd, để trống = không giới hạn): bấm "Làm mới" hoặc Enter.</li>
 *   <li>Lọc theo tên / tên đăng nhập: gõ vào ô tìm kiếm, lọc ngay trên bảng.</li>
 * </ul>
 * Dữ liệu lấy qua {@link StatsService#listLogins} (không gọi DAO trực tiếp), tải lại mỗi lần mở màn.
 * Chỉ có lượt đăng nhập của người dùng thường (phân hệ quản trị không ghi login_history).
 */
public class LoginListPanel extends BaseTablePanel {

    public static final int COL_TIME = 0;
    public static final int COL_USERNAME = 1;
    public static final int COL_FULLNAME = 2;

    /** Thời gian dạng yyyy-MM-dd HH:mm: sắp xếp theo chuỗi cũng đúng thứ tự thời gian. */
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final StatsService statsService = Services.stats();

    private final JTextField fromField;
    private final JTextField toField;
    private final JButton refreshButton;

    public LoginListPanel() {
        super("Danh sách đăng nhập", new String[]{"Thời gian", "Tên đăng nhập", "Họ tên"});

        // ----- Bộ lọc -----
        setSearchPlaceholder("Tìm theo tên / tên đăng nhập");
        setSearchColumns(COL_USERNAME, COL_FULLNAME);
        fromField = addFilter("Từ:", UiUtil.textField("yyyy-MM-dd", 10));
        toField = addFilter("Đến:", UiUtil.textField("yyyy-MM-dd", 10));

        // ----- Sắp xếp: mặc định mới nhất lên đầu -----
        addSortOption("Mới nhất", COL_TIME, SortOrder.DESCENDING);
        addSortOption("Cũ nhất", COL_TIME, SortOrder.ASCENDING);

        // ----- Nút thao tác -----
        refreshButton = addAction("Làm mới");

        setColumnWidth(COL_TIME, 160);
        setColumnWidth(COL_USERNAME, 140);
        setColumnWidth(COL_FULLNAME, 240);

        // ----- Sự kiện: Làm mới / Enter ở ô ngày thì tải lại theo khoảng ngày -----
        refreshButton.addActionListener(e -> loadData());
        fromField.addActionListener(e -> loadData());
        toField.addActionListener(e -> loadData());
        // Mỗi lần chọn màn này ở menu (CardLayout hiện panel) thì tải lại để thấy lượt đăng nhập mới
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                loadData();
            }
        });
    }

    /** Tải danh sách ở luồng nền. Ngày sai dạng hoặc "Từ" sau "Đến": service báo lỗi, Async hiện hộp thoại. */
    private void loadData() {
        String from = fromField.getText();
        String to = toField.getText();
        refreshButton.setEnabled(false);
        Async.run(() -> statsService.listLogins(from, to, null), list -> {
            List<Object[]> rows = new ArrayList<>();
            for (LoginRecord r : list) {
                rows.add(new Object[]{r.getLoginAt().format(TIME), r.getUsername(), r.getFullName()});
            }
            setRows(rows);
            refreshButton.setEnabled(true);
        }, error -> {
            refreshButton.setEnabled(true);
            Async.showError(error);
        });
    }

    public JTextField getFromField() { return fromField; }
    public JTextField getToField() { return toField; }
    public JButton getRefreshButton() { return refreshButton; }
}
