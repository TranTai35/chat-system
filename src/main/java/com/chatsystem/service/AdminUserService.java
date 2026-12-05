package com.chatsystem.service;

import com.chatsystem.dao.UserDao;
import com.chatsystem.model.User;
import java.util.List;

/**
 * Quản lý người dùng của admin. Màn hình chỉ gọi lớp này, không gọi {@link UserDao} trực tiếp.
 */
public interface AdminUserService {

    /** Bộ lọc trạng thái của màn Quản lý người dùng. */
    enum StatusFilter { ALL, ACTIVE, LOCKED }

    /** Danh sách người dùng (không gồm tài khoản admin) theo trạng thái, mới tạo xếp trước. */
    List<User> listUsers(StatusFilter filter);
}
