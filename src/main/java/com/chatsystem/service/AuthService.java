package com.chatsystem.service;

import com.chatsystem.common.db.Db;
import com.chatsystem.model.User;
import java.time.LocalDate;

/**
 * Service mẫu: đăng ký, đăng nhập, đổi mật khẩu. Khang và Nhân viết service của mình theo khuôn này:
 * <ul>
 *   <li>Màn hình chỉ gọi service, <b>không gọi DAO trực tiếp</b>. Service gọi DAO.</li>
 *   <li>Mọi <b>quy tắc của đề</b> nằm ở service (kiểm tra dữ liệu, quyền, điều kiện), không nằm trong
 *       màn hình và không nằm trong DAO. DAO chỉ đọc ghi dữ liệu.</li>
 *   <li>Vi phạm quy tắc thì ném {@link ServiceException} với thông báo tiếng Việt; màn hình bắt và hiện ra.</li>
 *   <li>Không có mã giao diện trong service (không JOptionPane, không Swing).</li>
 *   <li>Nhận DAO qua constructor để dễ thay bản giả khi thử, constructor không tham số dùng DAO thật.</li>
 *   <li>Việc cần nhiều bước phải thành công cùng nhau thì gói vào {@code Db.transaction(...)}.</li>
 * </ul>
 * Gọi từ màn hình, trong luồng nền:
 * <pre>{@code
 * Async.run(() -> authService.login(user, pass, User.Role.USER), u -> openMainFrame(u));
 * }</pre>
 * {@code login} (phân hệ người dùng) còn ghi {@code login_history}, mở {@code app_sessions}, bật
 * {@code is_online} và ghi {@code last_seen}; {@code heartbeat} gọi mỗi 30 giây; {@code logout} làm ngược lại.
 */
public interface AuthService {

    int MIN_PASSWORD_LENGTH = 6;

    /** Chu kỳ gửi tín hiệu "còn sống". Phải nhỏ hơn nhiều so với UserDao.ONLINE_TIMEOUT_MINUTES (3 phút). */
    int HEARTBEAT_SECONDS = 30;

    /**
     * Đăng ký tài khoản người dùng thường.
     *
     * @return tài khoản vừa tạo (đã có id)
     * @throws ServiceException dữ liệu không hợp lệ, hoặc trùng tên đăng nhập / email
     */
    User register(String username, String rawPassword, String fullName, String address,
                             LocalDate dob, User.Gender gender, String email);

    /**
     * Kiểm tra đăng nhập.
     *
     * @param requiredRole {@code USER} khi gọi từ phân hệ người dùng, {@code ADMIN} từ phân hệ quản trị
     * @throws ServiceException sai thông tin, tài khoản bị khoá hoặc không đúng phân hệ
     */
    User login(String username, String rawPassword, User.Role requiredRole);

    /**
     * Tín hiệu "còn sống" (gọi mỗi {@value #HEARTBEAT_SECONDS} giây khi ứng dụng đang mở).
     *
     * @return false nếu tài khoản không còn ở trạng thái đăng nhập
     */
    boolean heartbeat(int userId);

    /** Đăng xuất hoặc đóng ứng dụng: đóng lượt dùng ứng dụng và đặt offline. */
    void logout(int userId);

    /**
     * Quên mật khẩu: tạo mật khẩu ngẫu nhiên mới và gửi về email của tài khoản. Gọi được khi chưa đăng nhập.
     * Để người lạ không dò được tài khoản nào tồn tại, tên/email không có thật, tài khoản quản trị, tài khoản
     * bị khoá hay xin quá {@value #RESET_COOLDOWN_SECONDS} giây một lần đều <b>không báo lỗi</b> (chỉ không gửi gì).
     * Gửi email không được thì giữ nguyên mật khẩu cũ.
     *
     * @param accountOrEmail tên đăng nhập hoặc email
     * @throws ServiceException chưa nhập, hoặc máy chủ chưa cấu hình email / gửi email lỗi
     */
    void resetPassword(String accountOrEmail);

    /** Khoảng cách tối thiểu giữa 2 lần xin mật khẩu mới của cùng một tài khoản. */
    int RESET_COOLDOWN_SECONDS = 60;

    /**
     * Người dùng tự đổi mật khẩu: phải nhập đúng mật khẩu cũ.
     *
     * @throws ServiceException mật khẩu cũ sai hoặc mật khẩu mới không hợp lệ
     */
    void changePassword(int userId, String oldRaw, String newRaw);
}
