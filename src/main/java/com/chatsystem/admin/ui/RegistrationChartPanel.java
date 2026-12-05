package com.chatsystem.admin.ui;

import com.chatsystem.common.ui.Async;
import com.chatsystem.service.StatsService;
import com.chatsystem.service.Services;

import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;

/**
 * Admin 6. Biểu đồ số lượng người đăng ký mới theo năm.
 * Chọn năm rồi bấm "Xem": trục hoành là tháng, trục tung là số người đăng ký mới (không tính admin).
 * Danh sách năm lấy từ CSDL (các năm có người đăng ký), không gõ cứng.
 * Dữ liệu lấy qua {@link StatsService#registrationYears()} và {@link StatsService#registrationsByMonth(int)}.
 */
public class RegistrationChartPanel extends YearChartPanel {

    private final StatsService statsService = Services.stats();

    public RegistrationChartPanel() {
        super("Biểu đồ đăng ký mới theo năm", "Số người đăng ký");

        getViewButton().addActionListener(e -> loadChart());
        // Mỗi lần mở màn: lấy lại danh sách năm (giữ năm đang chọn nếu còn), rồi vẽ biểu đồ năm đó
        addComponentListener(new ComponentAdapter() {
            @Override
            public void componentShown(ComponentEvent e) {
                Async.run(statsService::registrationYears, years -> {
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
        Async.run(() -> statsService.registrationsByMonth(year), months -> {
            setMonthlyData(year, months);
            getViewButton().setEnabled(true);
        }, error -> {
            getViewButton().setEnabled(true);
            Async.showError(error);
        });
    }
}
