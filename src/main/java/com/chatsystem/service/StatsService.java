package com.chatsystem.service;

import com.chatsystem.dao.AdminStatsDao;
import com.chatsystem.dao.UserDao;
import com.chatsystem.model.LoginRecord;
import com.chatsystem.model.SpamReport;
import com.chatsystem.model.UserStats;
import java.util.List;

/**
 * Các màn thống kê của admin: A2 Danh sách đăng nhập, A4 Báo cáo spam, A5 Đăng ký mới, A6 biểu đồ đăng ký,
 * A7 Số lượng bạn bè, A8 Người dùng hoạt động, A9 biểu đồ hoạt động. Nhóm chat (A3) ở {@link GroupService}.
 *
 * <p>Theo khuôn {@link AuthService}: màn hình chỉ gọi lớp này (qua {@code Async.run}), lớp này gọi
 * {@link AdminStatsDao}. Quy tắc kiểm tra dữ liệu nhập nằm ở đây:
 * <ul>
 *   <li>ngày nhập theo dạng yyyy-MM-dd, ô trống = không giới hạn; "Từ" không được sau "Đến";</li>
 *   <li>bộ lọc số lượng chỉ nhận "=", "&lt;", "&gt;" và số nguyên không âm.</li>
 * </ul>
 * <pre>{@code
 * Async.run(() -> statsService.listLogins(fromField.getText(), toField.getText(), keyword),
 *           rows -> rows.forEach(r -> addRow(r.getLoginAt(), r.getUsername(), r.getFullName())));
 * }</pre>
 */
public interface StatsService {

    /** Danh sách đăng nhập, mới nhất lên đầu. Ngày dạng yyyy-MM-dd, để trống = không giới hạn. */
    List<LoginRecord> listLogins(String from, String to, String keyword);

    /** Danh sách báo cáo spam, lọc theo khoảng ngày và tên đăng nhập người bị báo cáo. */
    List<SpamReport> listSpamReports(String from, String to, String keyword);

    /**
     * Nút "Khoá tài khoản" của màn A4: đặt users.is_locked (hàm dùng chung {@code UserDao.setLocked}) và đánh dấu
     * các báo cáo về người này là đã xử lý, trong cùng một giao dịch. Sau đó người này không đăng nhập được.
     *
     * @throws ServiceException chưa chọn báo cáo, tài khoản không còn, là admin, hoặc đã bị khoá sẵn
     */
    void lockReportedUser(SpamReport report);

    /** Người dùng đăng ký mới trong khoảng ngày. Ô để trống = không giới hạn (để trống cả hai = tất cả). */
    List<UserStats> listNewUsers(String from, String to, String keyword);

    /** Các năm cho ô chọn năm của biểu đồ đăng ký mới. Chưa có dữ liệu thì trả về năm hiện tại. */
    List<Integer> registrationYears();

    /** 12 số liệu (tháng 1 → 12) cho {@code YearChartPanel.setMonthlyData}. */
    int[] registrationsByMonth(int year);

    /**
     * Người dùng và số lượng bạn bè. Lọc theo cột "Số bạn trực tiếp".
     *
     * @param operator "=", "&lt;" hoặc "&gt;"
     * @param count    ô số; để trống = không lọc
     */
    List<UserStats> listFriendCounts(String keyword, String operator, String count);

    /** Người dùng hoạt động trong khoảng ngày (ô trống = không giới hạn), lọc theo cột "Mở ứng dụng". */
    List<UserStats> listActiveUsers(String from, String to, String keyword, String operator, String count);

    /** Các năm cho ô chọn năm của biểu đồ hoạt động. */
    List<Integer> activityYears();

    /** 12 số liệu (tháng 1 → 12): số người có mở ứng dụng trong tháng. */
    int[] activeUsersByMonth(int year);
}
