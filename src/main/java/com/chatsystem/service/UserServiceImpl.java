package com.chatsystem.service;

import com.chatsystem.common.Session;
import com.chatsystem.common.crypto.CryptoUtil;
import com.chatsystem.common.db.DbException;
import com.chatsystem.dao.GroupKeyDao;
import com.chatsystem.dao.UserDao;
import com.chatsystem.model.User;

import java.time.LocalDate;
import java.util.regex.Pattern;

/**
 * Thông tin cá nhân của người dùng. Đổi mật khẩu nằm ở {@link AuthService#changePassword}.
 */
public class UserServiceImpl implements UserService {

    private static final Pattern EMAIL = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    private final UserDao userDao;
    private final GroupKeyDao keyDao = new GroupKeyDao();
    private final GroupKeyService keyService = new GroupKeyService();

    public UserServiceImpl() {
        this(new UserDao());
    }

    public UserServiceImpl(UserDao userDao) {
        this.userDao = userDao;
    }

    /** Đọc lại thông tin mới nhất của một tài khoản. */
    @Override
    public User getById(int userId) {
        return userDao.findById(userId)
                .orElseThrow(() -> new ServiceException("Không tìm thấy tài khoản."));
    }

    /**
     * Người dùng tự cập nhật thông tin cá nhân (không đổi được tên đăng nhập).
     *
     * @return tài khoản sau khi cập nhật (đọc lại từ CSDL)
     * @throws ServiceException dữ liệu không hợp lệ hoặc email đã có người khác dùng
     */
    @Override
    public User updateProfile(int userId, String fullName, String address, LocalDate dob,
                              User.Gender gender, String email) {
        fullName = trim(fullName);
        address = trim(address);
        email = trim(email);

        if (fullName.isEmpty()) {
            throw new ServiceException("Vui lòng nhập họ tên.");
        }
        if (!EMAIL.matcher(email).matches()) {
            throw new ServiceException("Email không hợp lệ.");
        }
        if (fullName.length() > 100 || email.length() > 100 || address.length() > 255) {
            throw new ServiceException("Họ tên và email tối đa 100 ký tự, địa chỉ tối đa 255 ký tự.");
        }
        if (dob != null && dob.isAfter(LocalDate.now())) {
            throw new ServiceException("Ngày sinh không được ở tương lai.");
        }
        if (userDao.existsByEmailOtherThan(email, userId)) {
            throw new ServiceException("Email đã được dùng cho tài khoản khác.");
        }

        User u = new User();
        u.setId(userId);
        u.setFullName(fullName);
        u.setAddress(address.isEmpty() ? null : address);
        u.setDob(dob);
        u.setGender(gender);
        u.setEmail(email);
        try {
            if (!userDao.updateProfile(u)) {
                throw new ServiceException("Không tìm thấy tài khoản.");
            }
        } catch (DbException e) {
            if (e.isDuplicateKey()) {
                throw new ServiceException("Email đã được dùng cho tài khoản khác.", e);
            }
            throw e;
        }
        return getById(userId);
    }

    /**
     * Admin khoá hoặc mở khoá một tài khoản người dùng. Tài khoản bị khoá không đăng nhập được
     * (xem {@link AuthService#login}). Dùng chung cho màn Báo cáo spam và dialog Khoá/Mở khoá.
     *
     * @throws ServiceException không tìm thấy tài khoản, tài khoản là admin, hoặc đã ở đúng trạng thái đó
     */
    @Override
    public void setLocked(int userId, boolean locked) {
        User u = getById(userId);
        checkCanLock(u, locked);
        userDao.setLocked(userId, locked);
        if (locked) {
            notifyLocked(userId);
        }
    }

    /**
     * Báo cho người vừa bị khoá nếu họ đang online (issue #83): máy chủ chặn kết nối của họ và ứng dụng
     * về màn đăng nhập. Dùng chung cho nút Khoá ở Quản lý người dùng và ở Báo cáo spam.
     */
    static void notifyLocked(int userId) {
        PushPublisher.toUsers(java.util.List.of(userId),
                new com.chatsystem.net.PushEvent(com.chatsystem.net.PushEvent.ACCOUNT_LOCKED, null));
    }

    @Override
    public void savePublicKey(String publicKey) {
        int me = Session.currentUserId();
        String key = publicKey == null ? "" : publicKey.strip();
        try {
            CryptoUtil.publicKeyFromBase64(key);
        } catch (CryptoUtil.CryptoException e) {
            throw new ServiceException("Khoá công khai không hợp lệ.");
        }
        if (key.equals(keyDao.publicKeyOf(me))) {
            return;   // không đổi: không cần đổi khoá nhóm
        }
        keyDao.updatePublicKey(me, key);
        keyService.rekeyGroupsOf(me);
    }

    /** Quy tắc khoá / mở khoá, tách riêng để StatsService dùng lại trong giao dịch của nó. */
    static void checkCanLock(User u, boolean locked) {
        if (u.getRole() == User.Role.ADMIN) {
            throw new ServiceException("Không thể khoá hoặc mở khoá tài khoản quản trị.");
        }
        if (u.isLocked() == locked) {
            throw new ServiceException("Tài khoản " + u.getUsername()
                    + (locked ? " đã bị khoá." : " đang không bị khoá."));
        }
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }
}
