package com.chatsystem.admin.ui;

import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.BaseTablePanel;
import com.chatsystem.common.ui.UiUtil;
import com.chatsystem.model.SpamReport;
import com.chatsystem.service.StatsService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Admin 4. Danh sách báo cáo spam.
 * - Sắp xếp theo thời gian / tên đăng nhập
 * - Lọc theo khoảng thời gian (ô Từ / Đến dạng yyyy-MM-dd, Enter hoặc rời ô để lọc), theo tên đăng nhập hoặc email (ô tìm kiếm)
 * - Khoá tài khoản người bị báo cáo (khoá thật, đăng nhập lại bị chặn)
 * Dữ liệu lấy qua {@link StatsService} (không gọi DAO trực tiếp), tải lại mỗi lần mở màn.
 */
public class SpamReportListPanel extends BaseTablePanel {

    public static final int COL_TIME = 0;
    public static final int COL_REPORTED = 1;
    public static final int COL_REPORTED_NAME = 2;
    public static final int COL_REPORTED_EMAIL = 3;
    public static final int COL_REPORTER = 4;
    public static final int COL_STATUS = 5;

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final StatsService statsService = Services.stats();

    /** Báo cáo theo đúng thứ tự dòng trong model của bảng, để nút Khoá biết đang chọn ai. */
    private final List<SpamReport> reports = new ArrayList<>();

    private final JTextField fromField;
    private final JTextField toField;
    private final JButton lockButton;

    /** Khoảng ngày của lần tải gần nhất, để rời ô ngày mà không đổi gì thì không tải lại. */
    private String loadedRange = null;

    public SpamReportListPanel() {
        super("Danh sách báo cáo spam", new String[]{
                "Thời gian", "Tên đăng nhập bị báo cáo", "Họ tên", "Email", "Người báo cáo", "Trạng thái tài khoản"});

        // ----- Bộ lọc -----
        setSearchPlaceholder("Tìm theo tên đăng nhập hoặc email");
        setSearchColumns(COL_REPORTED, COL_REPORTED_EMAIL, COL_REPORTER);
        fromField = addFilter("Từ:", UiUtil.textField("yyyy-MM-dd", 10));
        toField = addFilter("Đến:", UiUtil.textField("yyyy-MM-dd", 10));

        // ----- Sắp xếp -----
        addSortOption("Mới nhất", COL_TIME, SortOrder.DESCENDING);
        addSortOption("Cũ nhất", COL_TIME, SortOrder.ASCENDING);
        addSortOption("Tên đăng nhập (A-Z)", COL_REPORTED, SortOrder.ASCENDING);
        addSortOption("Tên đăng nhập (Z-A)", COL_REPORTED, SortOrder.DESCENDING);

        // ----- Nút thao tác -----
        lockButton = addAction(UiUtil.dangerButton("Khoá tài khoản"));

        setColumnWidth(COL_TIME, 150);
        setColumnWidth(COL_REPORTED, 190);
        setColumnWidth(COL_REPORTED_NAME, 190);
        setColumnWidth(COL_REPORTED_EMAIL, 220);
        setColumnWidth(COL_REPORTER, 140);
        setColumnWidth(COL_STATUS, 150);

        // ----- Sự kiện -----
        lockButton.addActionListener(e -> confirmLock());
        fromField.addActionListener(e -> loadData());
        toField.addActionListener(e -> loadData());
        FocusAdapter reloadIfChanged = new FocusAdapter() {
            @Override
            public void focusLost(FocusEvent e) {
                if (!currentRange().equals(loadedRange)) {
                    loadData();
                }
            }
        };
        fromField.addFocusListener(reloadIfChanged);
        toField.addFocusListener(reloadIfChanged);
        // Mỗi lần chọn màn này ở menu thì tải lại để thấy báo cáo mới
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                loadData();
            }
        });
    }

    private String currentRange() {
        return fromField.getText().trim() + "|" + toField.getText().trim();
    }

    /** Tải danh sách ở luồng nền. Ngày sai dạng hoặc "Từ" sau "Đến": service báo lỗi, hiện hộp thoại. */
    private void loadData() {
        String from = fromField.getText();
        String to = toField.getText();
        loadedRange = currentRange();
        Async.run(() -> statsService.listSpamReports(from, to, null), list -> {
            reports.clear();
            reports.addAll(list);
            List<Object[]> rows = new ArrayList<>();
            for (SpamReport r : list) {
                rows.add(new Object[]{r.getCreatedAt().format(TIME), r.getReportedUsername(), r.getReportedFullName(),
                        r.getReportedEmail(), r.getReporterUsername(), r.isReportedLocked() ? "Bị khoá" : "Hoạt động"});
            }
            setRows(rows);
        });
    }

    /** Nút "Khoá tài khoản": hỏi xác nhận rồi khoá người bị báo cáo ở dòng đang chọn. */
    private void confirmLock() {
        int row = getSelectedModelRow();
        if (row < 0 || row >= reports.size()) {
            JOptionPane.showMessageDialog(this, "Vui lòng chọn một báo cáo.", "Thông báo",
                    JOptionPane.INFORMATION_MESSAGE);
            return;
        }
        SpamReport report = reports.get(row);
        ConfirmDialog dialog = ConfirmDialog.lock(SwingUtilities.getWindowAncestor(this), report.getReportedUsername());
        dialog.getPrimaryButton().addActionListener(e -> {
            dialog.dispose();
            lockButton.setEnabled(false);
            Async.run(() -> {
                statsService.lockReportedUser(report);
                return report.getReportedUsername();
            }, username -> {
                lockButton.setEnabled(true);
                JOptionPane.showMessageDialog(this, "Đã khoá tài khoản " + username + ".", "Thông báo",
                        JOptionPane.INFORMATION_MESSAGE);
                loadData();
            }, error -> {
                lockButton.setEnabled(true);
                Async.showError(error);
            });
        });
        dialog.setVisible(true);
    }

    public JTextField getFromField() { return fromField; }
    public JTextField getToField() { return toField; }
    public JButton getLockButton() { return lockButton; }
}
