package com.chatsystem.admin.ui;

import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.UserStats;
import com.chatsystem.service.StatsService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.text.Collator;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Admin 5. Danh sách người dùng đăng ký mới.
 * - Chọn khoảng thời gian (Từ / Đến dạng yyyy-MM-dd) rồi bấm "Xem"; ô để trống = không giới hạn
 *   (mở màn lần đầu hiện tất cả). Ô "Đến" lấy hết ngày cuối (truy vấn dùng {@code < ngày_đến + 1 ngày}).
 * - Sắp xếp theo tên / thời gian tạo, lọc theo tên (ô tìm kiếm)
 * Dữ liệu lấy qua {@link StatsService#listNewUsers} (không gọi DAO trực tiếp).
 */
public class NewUserListPanel extends BaseTablePanel {

    public static final int COL_USERNAME = 0;
    public static final int COL_FULLNAME = 1;
    public static final int COL_EMAIL = 2;
    public static final int COL_CREATED = 3;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final StatsService statsService = Services.stats();

    private final JTextField fromField;
    private final JTextField toField;
    private final JButton viewButton;

    public NewUserListPanel() {
        super("Người dùng đăng ký mới", new String[]{"Tên đăng nhập", "Họ tên", "Email", "Ngày tạo"});

        // ----- Bộ lọc (không gán sẵn ngày cố định) -----
        setSearchPlaceholder("Tìm theo tên hoặc email");
        setSearchColumns(COL_USERNAME, COL_FULLNAME, COL_EMAIL);
        fromField = addFilter("Từ:", UiUtil.textField("yyyy-MM-dd", 10));
        toField = addFilter("Đến:", UiUtil.textField("yyyy-MM-dd", 10));

        // ----- Sắp xếp (họ tên so sánh theo tiếng Việt) -----
        getSorter().setComparator(COL_FULLNAME, Collator.getInstance(Locale.forLanguageTag("vi-VN")));
        addSortOption("Mới tạo nhất", COL_CREATED, SortOrder.DESCENDING);
        addSortOption("Cũ nhất", COL_CREATED, SortOrder.ASCENDING);
        addSortOption("Tên (A-Z)", COL_FULLNAME, SortOrder.ASCENDING);
        addSortOption("Tên (Z-A)", COL_FULLNAME, SortOrder.DESCENDING);
        addSortOption("Email (A-Z)", COL_EMAIL, SortOrder.ASCENDING);
        addSortOption("Email (Z-A)", COL_EMAIL, SortOrder.DESCENDING);

        // ----- Nút thao tác -----
        viewButton = addAction(UiUtil.primaryButton("Xem"));

        setColumnWidth(COL_USERNAME, 140);
        setColumnWidth(COL_FULLNAME, 220);
        setColumnWidth(COL_EMAIL, 220);
        setColumnWidth(COL_CREATED, 120);

        // ----- Sự kiện: Xem / Enter ở ô ngày thì tải theo khoảng ngày -----
        viewButton.addActionListener(e -> loadData());
        fromField.addActionListener(e -> loadData());
        toField.addActionListener(e -> loadData());
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                loadData();
            }
        });
    }

    /** Tải danh sách ở luồng nền. Ngày sai dạng hoặc "Từ" sau "Đến": service báo lỗi, hiện hộp thoại. */
    private void loadData() {
        String from = fromField.getText();
        String to = toField.getText();
        viewButton.setEnabled(false);
        Async.run(() -> statsService.listNewUsers(from, to, null), list -> {
            List<Object[]> rows = new ArrayList<>();
            for (UserStats u : list) {
                rows.add(new Object[]{u.getUsername(), u.getFullName(), u.getEmail(), u.getCreatedAt().format(DATE)});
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
    public JButton getViewButton() { return viewButton; }
}
