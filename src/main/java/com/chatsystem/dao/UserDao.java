package com.chatsystem.dao;

import com.chatsystem.common.db.Db;
import com.chatsystem.model.FriendEntry;
import com.chatsystem.model.LoginRecord;
import com.chatsystem.model.User;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

/**
 * DAO mẫu cho bảng {@code users}. Khang và Nhân viết DAO của mình theo đúng khuôn này:
 * <ul>
 *   <li>một lớp {@code XxxDao} không giữ trạng thái, đặt trong package {@code dao};</li>
 *   <li>mọi truy vấn đi qua {@link Db}, dùng dấu ? và {@code Binder}, không cộng chuỗi SQL;</li>
 *   <li>một hàm {@code map(ResultSet)} đổi một dòng kết quả thành đối tượng model;</li>
 *   <li>không có mã giao diện trong DAO (không JOptionPane, không Swing);</li>
 *   <li>không quyết định quy tắc của đề (ai được làm gì, dữ liệu hợp lệ hay không): việc đó ở lớp {@code service}.</li>
 * </ul>
 * Màn hình không gọi DAO trực tiếp: màn hình gọi service, service gọi DAO (xem {@code service/AuthService}).
 */
public class UserDao {

    /** Quá bao nhiêu phút không có tín hiệu "còn sống" thì coi là offline. */
    public static final int ONLINE_TIMEOUT_MINUTES = 3;

    /**
     * Điều kiện SQL "đang online" cho bảng users có bí danh {@code alias}, dùng chung cho mọi truy vấn.
     * Ví dụ DAO bạn bè: {@code "SELECT u.id, " + UserDao.onlineSql("u") + " AS online FROM friendships f JOIN users u ..."}
     * hoặc lọc: {@code "... WHERE " + UserDao.onlineSql("u")}. Không tự viết lại điều kiện ở chỗ khác.
     */
    public static String onlineSql(String alias) {
        String p = alias == null || alias.isEmpty() ? "" : alias + ".";
        return "(" + p + "is_online AND " + p + "last_seen >= LOCALTIMESTAMP - INTERVAL '"
                + ONLINE_TIMEOUT_MINUTES + " minutes')";
    }

    /** Danh sách cột dùng chung cho mọi câu SELECT, để {@link #map} luôn khớp. Cột online đã tính theo last_seen. */
    private static final String COLUMNS =
            "id, username, password_hash, full_name, address, dob, gender, email, role, "
                    + "is_locked, " + onlineSql(null) + " AS online_now, last_seen, "
                    + "public_key, private_key_enc, created_at";

    public Optional<User> findById(int id) {
        return Db.queryOne("SELECT " + COLUMNS + " FROM users WHERE id = ?",
                ps -> ps.setInt(1, id), UserDao::map);
    }

    public Optional<User> findByUsername(String username) {
        return Db.queryOne("SELECT " + COLUMNS + " FROM users WHERE username = ?",
                ps -> ps.setString(1, username), UserDao::map);
    }

    /** Tìm theo email, không phân biệt hoa thường (khớp chỉ mục LOWER(email)). */
    public Optional<User> findByEmail(String email) {
        return Db.queryOne("SELECT " + COLUMNS + " FROM users WHERE LOWER(email) = LOWER(?)",
                ps -> ps.setString(1, email), UserDao::map);
    }

    public boolean existsByUsername(String username) {
        return Db.queryOne("SELECT 1 FROM users WHERE username = ?",
                ps -> ps.setString(1, username), rs -> 1).isPresent();
    }

    public boolean existsByEmail(String email) {
        return Db.queryOne("SELECT 1 FROM users WHERE email = ?",
                ps -> ps.setString(1, email), rs -> 1).isPresent();
    }

    /** Có tài khoản <b>khác</b> {@code userId} đang dùng email này không (dùng khi người dùng đổi email). */
    public boolean existsByEmailOtherThan(String email, int userId) {
        return Db.queryOne("SELECT 1 FROM users WHERE email = ? AND id <> ?",
                ps -> {
                    ps.setString(1, email);
                    ps.setInt(2, userId);
                }, rs -> 1).isPresent();
    }

    /** Người này có đang online không (is_online = true và có tín hiệu trong {@value #ONLINE_TIMEOUT_MINUTES} phút). */
    public boolean isOnline(int userId) {
        return Db.queryOne("SELECT 1 FROM users WHERE id = ? AND " + onlineSql(null),
                ps -> ps.setInt(1, userId), rs -> 1).isPresent();
    }

    /**
     * Danh sách tài khoản người dùng (không gồm admin) cho màn quản lý của admin, mới đăng ký xếp trước.
     * {@code locked} = null: tất cả; true: chỉ bị khoá; false: chỉ đang hoạt động.
     */
    public List<User> findForAdmin(Boolean locked) {
        String sql = "SELECT " + COLUMNS + " FROM users WHERE role = 'USER'"
                + (locked == null ? "" : " AND is_locked = ?")
                + " ORDER BY created_at DESC, id DESC";
        return Db.query(sql, locked == null ? null : ps -> ps.setBoolean(1, locked), UserDao::map);
    }

    /** Tất cả tài khoản, mới đăng ký xếp trước. */
    public List<User> findAll() {
        return Db.query("SELECT " + COLUMNS + " FROM users ORDER BY created_at DESC, id DESC",
                null, UserDao::map);
    }

    /**
     * Thêm tài khoản mới và trả về id. {@code passwordHash} phải là kết quả của
     * {@code PasswordUtil.hash(...)}. Trùng tên đăng nhập hoặc email thì ném
     * {@code DbException} có {@code isDuplicateKey() == true}.
     */
    public int insert(User u) {
        long id = Db.insert(
                "INSERT INTO users (username, password_hash, full_name, address, dob, gender, email, role) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                ps -> {
                    ps.setString(1, u.getUsername());
                    ps.setString(2, u.getPasswordHash());
                    ps.setString(3, u.getFullName());
                    ps.setString(4, u.getAddress());
                    ps.setDate(5, u.getDob() == null ? null : Date.valueOf(u.getDob()));
                    ps.setString(6, u.getGender() == null ? null : u.getGender().name());
                    ps.setString(7, u.getEmail());
                    ps.setString(8, u.getRole().name());
                });
        return (int) id;
    }

    /**
     * Cập nhật thông tin cá nhân: họ tên, địa chỉ, ngày sinh, giới tính, email.
     * Không đụng tên đăng nhập, mật khẩu, quyền. Trùng email thì ném {@code DbException}
     * có {@code isDuplicateKey() == true}.
     */
    public boolean updateProfile(User u) {
        return Db.update("UPDATE users SET full_name = ?, address = ?, dob = ?, gender = ?, email = ? WHERE id = ?",
                ps -> {
                    ps.setString(1, u.getFullName());
                    ps.setString(2, u.getAddress());
                    ps.setDate(3, u.getDob() == null ? null : Date.valueOf(u.getDob()));
                    ps.setString(4, u.getGender() == null ? null : u.getGender().name());
                    ps.setString(5, u.getEmail());
                    ps.setInt(6, u.getId());
                }) > 0;
    }

    /** Đổi mật khẩu (đã băm). Trả về true nếu có tài khoản được cập nhật. */
    public boolean updatePassword(int userId, String newPasswordHash) {
        return Db.update("UPDATE users SET password_hash = ? WHERE id = ?", ps -> {
            ps.setString(1, newPasswordHash);
            ps.setInt(2, userId);
        }) > 0;
    }

    /**
     * Khoá / mở khoá tài khoản (cột is_locked). Bản có {@link java.sql.Connection} để service gom vào
     * một giao dịch (ví dụ khoá từ màn Báo cáo spam thì đánh dấu luôn các báo cáo đã xử lý).
     * Trả về true nếu có tài khoản được cập nhật.
     */
    public boolean setLocked(java.sql.Connection c, int userId, boolean locked) throws SQLException {
        return Db.update(c, "UPDATE users SET is_locked = ? WHERE id = ?", ps -> {
            ps.setBoolean(1, locked);
            ps.setInt(2, userId);
        }) > 0;
    }

    /** Khoá / mở khoá tài khoản, không cần giao dịch (dialog Khoá/Mở khoá của Quản lý người dùng). */
    public boolean setLocked(int userId, boolean locked) {
        return Db.update("UPDATE users SET is_locked = ? WHERE id = ?", ps -> {
            ps.setBoolean(1, locked);
            ps.setInt(2, userId);
        }) > 0;
    }

    /** Xoá tài khoản; bạn bè, lời mời, lịch sử đăng nhập... xoá theo (ON DELETE CASCADE). */
    public boolean delete(int userId) {
        return Db.update("DELETE FROM users WHERE id = ?", ps -> ps.setInt(1, userId)) > 0;
    }

    /** Lịch sử đăng nhập của một người, mới nhất trước. */
    public List<LoginRecord> findLogins(int userId) {
        return Db.query("SELECT id, login_at, ip_address FROM login_history WHERE user_id = ? ORDER BY login_at DESC, id DESC",
                ps -> ps.setInt(1, userId),
                rs -> {
                    LoginRecord r = new LoginRecord();
                    r.setId(rs.getLong("id"));
                    r.setUserId(userId);
                    Timestamp t = rs.getTimestamp("login_at");
                    r.setLoginAt(t == null ? null : t.toLocalDateTime());
                    r.setIpAddress(rs.getString("ip_address"));
                    return r;
                });
    }

    /** Bạn bè của một người kèm ngày kết bạn, mới kết bạn trước. */
    public List<FriendEntry> findFriendEntries(int userId) {
        return Db.query("SELECT u.id, u.username, u.full_name, f.created_at FROM friendships f "
                        + "JOIN users u ON u.id = f.friend_id WHERE f.user_id = ? ORDER BY f.created_at DESC, u.username",
                ps -> ps.setInt(1, userId),
                rs -> {
                    FriendEntry e = new FriendEntry();
                    e.setId(rs.getInt("id"));
                    e.setUsername(rs.getString("username"));
                    e.setFullName(rs.getString("full_name"));
                    Timestamp t = rs.getTimestamp("created_at");
                    e.setSince(t == null ? null : t.toLocalDateTime());
                    return e;
                });
    }

    // ------------------------------------------------------------------ ánh xạ

    private static User map(ResultSet rs) throws SQLException {
        User u = new User();
        u.setId(rs.getInt("id"));
        u.setUsername(rs.getString("username"));
        u.setPasswordHash(rs.getString("password_hash"));
        u.setFullName(rs.getString("full_name"));
        u.setAddress(rs.getString("address"));
        Date dob = rs.getDate("dob");
        u.setDob(dob == null ? null : dob.toLocalDate());
        String gender = rs.getString("gender");
        u.setGender(gender == null ? null : User.Gender.valueOf(gender));
        u.setEmail(rs.getString("email"));
        u.setRole(User.Role.valueOf(rs.getString("role")));
        u.setLocked(rs.getBoolean("is_locked"));
        u.setOnline(rs.getBoolean("online_now"));
        Timestamp lastSeen = rs.getTimestamp("last_seen");
        u.setLastSeen(lastSeen == null ? null : lastSeen.toLocalDateTime());
        u.setPublicKey(rs.getString("public_key"));
        u.setPrivateKeyEnc(rs.getString("private_key_enc"));
        Timestamp created = rs.getTimestamp("created_at");
        u.setCreatedAt(created == null ? null : created.toLocalDateTime());
        return u;
    }
}
