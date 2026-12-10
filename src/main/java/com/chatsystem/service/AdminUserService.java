package com.chatsystem.service;

import com.chatsystem.dao.UserDao;
import com.chatsystem.model.FriendEntry;
import com.chatsystem.model.LoginRecord;
import com.chatsystem.model.User;
import java.time.LocalDate;
import java.util.List;

/**
 * Quản lý người dùng của admin. Màn hình chỉ gọi lớp này, không gọi {@link UserDao} trực tiếp.
 */
public interface AdminUserService {

    /** Bộ lọc trạng thái của màn Quản lý người dùng. */
    enum StatusFilter { ALL, ACTIVE, LOCKED }

    /** Danh sách người dùng (không gồm tài khoản admin) theo trạng thái, mới tạo xếp trước. */
    List<User> listUsers(StatusFilter filter);

    /**
     * Admin thêm người dùng (quyền USER). Cùng quy tắc với đăng ký: tên đăng nhập 3 đến 50 ký tự,
     * mật khẩu từ 6 ký tự, email hợp lệ, không trùng tên đăng nhập hoặc email.
     *
     * @throws ServiceException dữ liệu không hợp lệ hoặc bị trùng
     */
    User createUser(String username, String rawPassword, String fullName, String address,
                    LocalDate dob, User.Gender gender, String email);

    /**
     * Admin sửa thông tin một người dùng (không đổi tên đăng nhập, mật khẩu, quyền).
     *
     * @throws ServiceException dữ liệu không hợp lệ, email đã có người khác dùng, hoặc là tài khoản admin
     */
    User updateUser(int userId, String fullName, String address, LocalDate dob, User.Gender gender, String email);

    /**
     * Admin xoá tài khoản cùng bạn bè, lời mời và lịch sử đăng nhập của họ.
     *
     * @throws ServiceException không tìm thấy tài khoản hoặc là tài khoản admin
     */
    void deleteUser(int userId);

    /**
     * Admin đặt mật khẩu mới cho một người dùng (tối thiểu 6 ký tự).
     *
     * @throws ServiceException mật khẩu quá ngắn, không tìm thấy tài khoản hoặc là tài khoản admin
     */
    void setPassword(int userId, String newPassword);

    /**
     * Khởi tạo lại mật khẩu: tạo mật khẩu ngẫu nhiên, đổi cho người dùng và gửi tới email của họ.
     * Gửi email không được thì mật khẩu cũ được giữ nguyên.
     *
     * @throws ServiceException chưa cấu hình email gửi đi, không gửi được hoặc không tìm thấy tài khoản
     */
    void resetPassword(int userId);

    /** Lịch sử đăng nhập của một người dùng, mới nhất trước. */
    List<LoginRecord> listLogins(int userId);

    /** Bạn bè của một người dùng kèm ngày kết bạn, mới kết bạn trước. */
    List<FriendEntry> listFriends(int userId);
}
