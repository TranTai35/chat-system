package com.chatsystem.admin.ui;

import com.chatsystem.common.ui.Async;
import com.chatsystem.service.Services;
import com.chatsystem.service.StatsService;

import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;

/**
 * Admin 9. Biểu đồ số lượng người hoạt động theo năm.
 * Chọn năm rồi bấm "Xem": trục hoành là tháng, trục tung là số người có mở ứng dụng trong tháng
 * (bảng app_sessions, một người mở nhiều lần trong tháng chỉ đếm 1).
 * Danh sách năm lấy từ CSDL, không gõ cứng.
 * Dữ liệu lấy qua {@link StatsService#activityYears()} và {@link StatsService#activeUsersByMonth(int)}.
 */
public class ActivityChartPanel extends YearChartPanel {

    private final StatsService statsService = Services.stats();

    public ActivityChartPanel() {
        super("Biểu đồ hoạt động theo năm", "Số người hoạt động");

        getViewButton().addActionListener(e -> loadChart());
        // Mỗi lần mở màn: lấy lại danh sách năm (giữ năm đang chọn nếu còn), rồi vẽ biểu đồ năm đó
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                Async.run(statsService::activityYears, years -> {
                    setYears(years);
                    loadChart();
                });
            }
        });
    }

    /** Vẽ biểu đồ cho năm đang chọn ở ô Năm. */
    private void loadChart() {
        Integer year = getSelectedYear();
        if (year == null) {
            return;
        }
        getViewButton().setEnabled(false);
        Async.run(() -> statsService.activeUsersByMonth(year), months -> {
            setMonthlyData(year, months);
            getViewButton().setEnabled(true);
        }, error -> {
            getViewButton().setEnabled(true);
            Async.showError(error);
        });
    }
}
