package com.chatsystem.service;

import com.chatsystem.dao.UserDao;
import com.chatsystem.model.User;

import java.util.List;

/**
 * Quản lý người dùng của admin. Màn hình chỉ gọi lớp này, không gọi {@link UserDao} trực tiếp.
 */
public class AdminUserServiceImpl implements AdminUserService {

    private final UserDao userDao;

    public AdminUserServiceImpl() {
        this(new UserDao());
    }

    public AdminUserServiceImpl(UserDao userDao) {
        this.userDao = userDao;
    }

    /** Danh sách người dùng (không gồm tài khoản admin) theo trạng thái, mới tạo xếp trước. */
    @Override
    public List<User> listUsers(StatusFilter filter) {
        Boolean locked = switch (filter == null ? StatusFilter.ALL : filter) {
            case ALL -> null;
            case ACTIVE -> Boolean.FALSE;
            case LOCKED -> Boolean.TRUE;
        };
        return userDao.findForAdmin(locked);
    }
}
