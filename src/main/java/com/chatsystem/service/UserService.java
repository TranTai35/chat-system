package com.chatsystem.service;

import com.chatsystem.model.User;
import java.time.LocalDate;

/**
 * Thông tin cá nhân của người dùng. Đổi mật khẩu nằm ở {@link AuthService#changePassword}.
 */
public interface UserService {

    /** Đọc lại thông tin mới nhất của một tài khoản. */
    User getById(int userId);

    /**
     * Người dùng tự cập nhật thông tin cá nhân (không đổi được tên đăng nhập).
     *
     * @return tài khoản sau khi cập nhật (đọc lại từ CSDL)
     * @throws ServiceException dữ liệu không hợp lệ hoặc email đã có người khác dùng
     */
    User updateProfile(int userId, String fullName, String address, LocalDate dob,
                                  User.Gender gender, String email);

    /**
     * Admin khoá hoặc mở khoá một tài khoản người dùng. Tài khoản bị khoá không đăng nhập được
     * (xem {@link AuthService#login}). Dùng chung cho màn Báo cáo spam và dialog Khoá/Mở khoá.
     *
     * @throws ServiceException không tìm thấy tài khoản, tài khoản là admin, hoặc đã ở đúng trạng thái đó
     */
    void setLocked(int userId, boolean locked);

    /**
     * Nhóm mã hoá: lưu khoá công khai RSA (Base64, dạng X.509) của <b>người đang đăng nhập</b> vào
     * {@code users.public_key} (không nhận id nên không ghi được khoá của người khác).
     * Khoá đổi thì máy chủ đổi khoá các nhóm mã hoá của người này để họ đọc được tin mới.
     * Màn hình không gọi trực tiếp mà gọi {@code GroupCrypto.ensureKeyPair(username)} sau khi đăng nhập / đăng ký.
     *
     * @throws ServiceException chưa đăng nhập, khoá không hợp lệ
     */
    void savePublicKey(String publicKey);
}
