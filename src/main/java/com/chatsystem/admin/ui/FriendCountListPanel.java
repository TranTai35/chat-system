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
 * Admin 7. Danh sách người dùng và số lượng bạn bè.
 * - Cột số bạn bè trực tiếp và số bạn bè tính cả bạn của bạn (view {@code v_user_friend_counts})
 * - Sắp xếp theo tên / thời gian tạo
 * - Lọc theo tên (ô tìm kiếm), lọc theo số bạn trực tiếp: chọn =, &lt;, &gt; và nhập số rồi Enter
 *   (để trống ô số = không lọc). Quy tắc lọc nằm ở {@link StatsService#listFriendCounts}.
 * Dữ liệu lấy qua {@code Services.stats()}, tải lại mỗi lần mở màn.
 */
public class FriendCountListPanel extends BaseTablePanel {

    public static final int COL_USERNAME = 0;
    public static final int COL_FULLNAME = 1;
    public static final int COL_CREATED = 2;
    public static final int COL_DIRECT = 3;
    public static final int COL_WITH_FOF = 4;

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final StatsService statsService = Services.stats();

    private final JComboBox<String> operatorBox;
    private final JTextField countField;

    public FriendCountListPanel() {
        super("Người dùng và số lượng bạn bè", new String[]{
                "Tên đăng nhập", "Họ tên", "Ngày tạo", "Số bạn trực tiếp", "Số bạn (gồm bạn của bạn)"});

        // ----- Bộ lọc -----
        setSearchPlaceholder("Tìm theo tên");
        setSearchColumns(COL_USERNAME, COL_FULLNAME);
        operatorBox = addFilter("Số bạn:", new JComboBox<>(new String[]{"=", "<", ">"}));
        countField = addFilter(null, UiUtil.textField("Số", 5));

        // ----- Sắp xếp (họ tên so sánh theo tiếng Việt) -----
        getSorter().setComparator(COL_FULLNAME, Collator.getInstance(Locale.forLanguageTag("vi-VN")));
        addSortOption("Tên (A-Z)", COL_FULLNAME, SortOrder.ASCENDING);
        addSortOption("Tên (Z-A)", COL_FULLNAME, SortOrder.DESCENDING);
        addSortOption("Mới tạo nhất", COL_CREATED, SortOrder.DESCENDING);
        addSortOption("Cũ nhất", COL_CREATED, SortOrder.ASCENDING);

        setColumnWidth(COL_USERNAME, 130);
        setColumnWidth(COL_FULLNAME, 220);
        setColumnWidth(COL_CREATED, 110);
        setColumnWidth(COL_DIRECT, 130);
        setColumnWidth(COL_WITH_FOF, 200);

        // ----- Sự kiện: đổi phép so sánh hoặc Enter ở ô số thì lọc lại -----
        countField.addActionListener(e -> loadData());
        operatorBox.addActionListener(e -> {
            if (!countField.getText().isBlank()) {
                loadData();
            }
        });
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                loadData();
            }
        });
    }

    /** Tải danh sách ở luồng nền. Ô số không phải số nguyên / âm: service báo lỗi, hiện hộp thoại. */
    private void loadData() {
        String operator = (String) operatorBox.getSelectedItem();
        String count = countField.getText();
        Async.run(() -> statsService.listFriendCounts(null, operator, count), list -> {
            List<Object[]> rows = new ArrayList<>();
            for (UserStats u : list) {
                rows.add(new Object[]{u.getUsername(), u.getFullName(), u.getCreatedAt().format(DATE),
                        u.getDirectFriends(), u.getFriendsWithFof()});
            }
            setRows(rows);
        });
    }

    public JComboBox<String> getOperatorBox() { return operatorBox; }
    public JTextField getCountField() { return countField; }
}
