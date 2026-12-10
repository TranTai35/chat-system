package com.chatsystem.service;

import com.chatsystem.common.PasswordUtil;
import com.chatsystem.common.mail.MailSender;
import com.chatsystem.dao.UserDao;
import com.chatsystem.model.FriendEntry;
import com.chatsystem.model.LoginRecord;
import com.chatsystem.model.User;

import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.List;

/**
 * Quản lý người dùng của admin. Màn hình chỉ gọi lớp này, không gọi {@link UserDao} trực tiếp.
 */
public class AdminUserServiceImpl implements AdminUserService {

    private static final String PASSWORD_CHARS = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final int RESET_PASSWORD_LENGTH = 10;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserDao userDao;
    private final AuthServiceImpl authService;
    private final UserServiceImpl userService;

    public AdminUserServiceImpl() {
        this(new UserDao());
    }

    public AdminUserServiceImpl(UserDao userDao) {
        this.userDao = userDao;
        this.authService = new AuthServiceImpl(userDao);
        this.userService = new UserServiceImpl(userDao);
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

    @Override
    public User createUser(String username, String rawPassword, String fullName, String address,
                           LocalDate dob, User.Gender gender, String email) {
        return authService.register(username, rawPassword, fullName, address, dob, gender, email);
    }

    @Override
    public User updateUser(int userId, String fullName, String address, LocalDate dob,
                           User.Gender gender, String email) {
        requireNormalUser(userId);
        return userService.updateProfile(userId, fullName, address, dob, gender, email);
    }

    @Override
    public void deleteUser(int userId) {
        requireNormalUser(userId);
        if (!userDao.delete(userId)) {
            throw new ServiceException("Không tìm thấy tài khoản.");
        }
    }

    @Override
    public void setPassword(int userId, String newPassword) {
        User u = requireNormalUser(userId);
        AuthServiceImpl.checkNewPassword(newPassword);
        if (PasswordUtil.matches(newPassword, u.getPasswordHash())) {
            throw new ServiceException("Mật khẩu mới phải khác mật khẩu hiện tại.");
        }
        userDao.updatePassword(userId, PasswordUtil.hash(newPassword));
    }

    @Override
    public void resetPassword(int userId) {
        User u = requireNormalUser(userId);
        if (!MailSender.isConfigured()) {
            throw new ServiceException("Máy chủ chưa cấu hình email gửi đi nên chưa cấp lại mật khẩu được.");
        }
        String newPassword = randomPassword();
        String oldHash = u.getPasswordHash();
        userDao.updatePassword(userId, PasswordUtil.hash(newPassword));
        try {
            MailSender.send(u.getEmail(), "Mật khẩu mới cho tài khoản Chat System",
                    "Xin chào " + u.getFullName() + ",\n\n"
                            + "Quản trị viên đã đặt lại mật khẩu cho tài khoản " + u.getUsername() + ".\n"
                            + "Mật khẩu mới của bạn: " + newPassword + "\n\n"
                            + "Hãy đăng nhập rồi đổi mật khẩu ngay trong mục Đổi mật khẩu.\n");
        } catch (RuntimeException e) {
            userDao.updatePassword(userId, oldHash);   // gửi không được thì giữ mật khẩu cũ, người dùng khỏi bị khoá ngoài
            throw e;
        }
    }

    @Override
    public List<LoginRecord> listLogins(int userId) {
        return userDao.findLogins(userId);
    }

    @Override
    public List<FriendEntry> listFriends(int userId) {
        return userDao.findFriendEntries(userId);
    }

    /** Tài khoản phải có thật và không phải admin (admin không bị sửa, xoá hay đổi mật khẩu ở màn này). */
    private User requireNormalUser(int userId) {
        User u = userDao.findById(userId).orElseThrow(() -> new ServiceException("Không tìm thấy tài khoản."));
        if (u.getRole() == User.Role.ADMIN) {
            throw new ServiceException("Không thể thao tác trên tài khoản quản trị.");
        }
        return u;
    }

    /** Mật khẩu ngẫu nhiên 10 ký tự chữ và số, bỏ các ký tự dễ nhầm (0, O, 1, l, I). */
    static String randomPassword() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < RESET_PASSWORD_LENGTH; i++) {
            sb.append(PASSWORD_CHARS.charAt(RANDOM.nextInt(PASSWORD_CHARS.length())));
        }
        return sb.toString();
    }
}
