package com.chatsystem.dao;

import com.chatsystem.common.db.Db;
import com.chatsystem.model.GroupMember;
import com.chatsystem.model.GroupSummary;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.util.List;
import java.util.Optional;

/**
 * Nhóm chat phía người dùng: bảng {@code conversations} (type = 'GROUP') và {@code conversation_members}.
 * Chỉ chứa SQL (câu đã chạy thử nằm trong {@code docs/notes/group-queries.md}).
 * Quy tắc (chỉ admin nhóm được đổi tên, nhóm luôn còn ít nhất 1 admin...) nằm ở {@code GroupService}.
 *
 * <p>Các hàm nhận {@link Connection} để {@code GroupService} gom nhiều lệnh vào 1 transaction
 * ({@code Db.transaction}).
 */
public class GroupDao {

    /** Cột của GroupSummary; tham số ? đầu tiên là id người xem (để biết người đó có là admin nhóm không). */
    private static final String SUMMARY_COLUMNS = "c.id, c.name, c.is_encrypted, c.created_at, cu.username AS creator, "
            + "(SELECT COUNT(*) FROM conversation_members m WHERE m.conversation_id = c.id) AS member_count, "
            + "(SELECT COUNT(*) FROM conversation_members m WHERE m.conversation_id = c.id AND m.role = 'ADMIN') AS admin_count, "
            + "EXISTS (SELECT 1 FROM conversation_members m WHERE m.conversation_id = c.id "
            + "        AND m.user_id = ? AND m.role = 'ADMIN') AS viewer_admin ";

    // ------------------------------------------------------------------ đọc

    /** Các nhóm mà {@code userId} đang là thành viên, xếp theo tên. */
    public List<GroupSummary> findGroupsOf(int userId) {
        String sql = "SELECT " + SUMMARY_COLUMNS
                + "FROM conversations c "
                + "JOIN conversation_members me ON me.conversation_id = c.id AND me.user_id = ? "
                + "LEFT JOIN users cu ON cu.id = c.created_by "
                + "WHERE c.type = 'GROUP' "
                + "ORDER BY c.name, c.id";
        return Db.query(sql, ps -> {
            ps.setInt(1, userId);
            ps.setInt(2, userId);
        }, GroupDao::mapSummary);
    }

    /** Một nhóm theo id (rỗng nếu không có hoặc không phải nhóm); {@code viewerId} để điền "mình là admin". */
    public Optional<GroupSummary> findGroup(int groupId, int viewerId) {
        String sql = "SELECT " + SUMMARY_COLUMNS
                + "FROM conversations c LEFT JOIN users cu ON cu.id = c.created_by "
                + "WHERE c.id = ? AND c.type = 'GROUP'";
        return Db.queryOne(sql, ps -> {
            ps.setInt(1, viewerId);
            ps.setInt(2, groupId);
        }, GroupDao::mapSummary);
    }

    /** Vai trò của {@code userId} trong nhóm: ADMIN / MEMBER; rỗng nếu không phải thành viên (hoặc không phải nhóm). */
    public Optional<GroupMember.Role> findRole(int groupId, int userId) {
        return Db.queryOne("SELECT m.role FROM conversation_members m "
                        + "JOIN conversations c ON c.id = m.conversation_id AND c.type = 'GROUP' "
                        + "WHERE m.conversation_id = ? AND m.user_id = ?",
                ps -> {
                    ps.setInt(1, groupId);
                    ps.setInt(2, userId);
                }, rs -> GroupMember.Role.valueOf(rs.getString("role")));
    }

    /** Có phải nhóm (type = 'GROUP') không. */
    public boolean isGroup(int conversationId) {
        return Db.queryOne("SELECT 1 FROM conversations WHERE id = ? AND type = 'GROUP'",
                ps -> ps.setInt(1, conversationId), rs -> 1).isPresent();
    }

    /** Mã mọi thành viên của nhóm. */
    public List<Integer> memberIds(int groupId) {
        return Db.query("SELECT user_id FROM conversation_members WHERE conversation_id = ?",
                ps -> ps.setInt(1, groupId), rs -> rs.getInt(1));
    }

    /** Người dùng có tồn tại và không bị khoá. */
    public boolean isActiveUser(int userId) {
        return Db.queryOne("SELECT 1 FROM users WHERE id = ? AND is_locked = FALSE",
                ps -> ps.setInt(1, userId), rs -> 1).isPresent();
    }

    // ------------------------------------------------------------------ ghi (trong transaction)

    /**
     * Khoá dòng nhóm đến hết transaction ({@code SELECT ... FOR UPDATE}) để 2 admin thao tác cùng lúc
     * không làm nhóm mất admin cuối cùng.
     *
     * @return false nếu không có nhóm này (hoặc id là chat riêng)
     */
    public boolean lockGroup(Connection c, int groupId) throws SQLException {
        return !Db.query(c, "SELECT id FROM conversations WHERE id = ? AND type = 'GROUP' FOR UPDATE",
                ps -> ps.setInt(1, groupId), rs -> 1).isEmpty();
    }

    /** Vai trò của thành viên, đọc trong transaction (sau {@link #lockGroup}). */
    public Optional<GroupMember.Role> findRole(Connection c, int groupId, int userId) throws SQLException {
        List<GroupMember.Role> roles = Db.query(c,
                "SELECT role FROM conversation_members WHERE conversation_id = ? AND user_id = ?",
                ps -> {
                    ps.setInt(1, groupId);
                    ps.setInt(2, userId);
                }, rs -> GroupMember.Role.valueOf(rs.getString("role")));
        return roles.stream().findFirst();
    }

    /** Số admin hiện có của nhóm. */
    public int countAdmins(Connection c, int groupId) throws SQLException {
        return Db.query(c, "SELECT COUNT(*) FROM conversation_members WHERE conversation_id = ? AND role = 'ADMIN'",
                ps -> ps.setInt(1, groupId), rs -> rs.getInt(1)).get(0);
    }

    /** Số thành viên hiện có của nhóm. */
    public int countMembers(Connection c, int groupId) throws SQLException {
        return Db.query(c, "SELECT COUNT(*) FROM conversation_members WHERE conversation_id = ?",
                ps -> ps.setInt(1, groupId), rs -> rs.getInt(1)).get(0);
    }

    /** Thành viên vào nhóm sớm nhất (trừ {@code exceptUserId}), để chuyển quyền admin khi admin cuối rời nhóm. */
    public Optional<Integer> findOldestMember(Connection c, int groupId, int exceptUserId) throws SQLException {
        return Db.query(c, "SELECT user_id FROM conversation_members WHERE conversation_id = ? AND user_id <> ? "
                        + "ORDER BY joined_at, user_id LIMIT 1",
                ps -> {
                    ps.setInt(1, groupId);
                    ps.setInt(2, exceptUserId);
                }, rs -> rs.getInt(1)).stream().findFirst();
    }

    /** Tạo nhóm mới (chưa có thành viên, không mã hoá), trả về id. */
    public int insertGroup(Connection c, String name, int createdBy) throws SQLException {
        return insertGroup(c, name, createdBy, false);
    }

    /** Tạo nhóm mới (chưa có thành viên), {@code encrypted} = nhóm mã hoá đầu cuối; trả về id. */
    public int insertGroup(Connection c, String name, int createdBy, boolean encrypted) throws SQLException {
        return (int) Db.insert(c, "INSERT INTO conversations (type, name, created_by, is_encrypted) VALUES ('GROUP', ?, ?, ?)",
                ps -> {
                    ps.setString(1, name);
                    ps.setInt(2, createdBy);
                    ps.setBoolean(3, encrypted);
                });
    }

    /** Thêm thành viên; đã là thành viên thì bỏ qua. Trả về 1 nếu thêm mới, 0 nếu đã có. */
    public int insertMember(Connection c, int groupId, int userId, GroupMember.Role role) throws SQLException {
        return Db.update(c, "INSERT INTO conversation_members (conversation_id, user_id, role) VALUES (?, ?, ?) "
                        + "ON CONFLICT (conversation_id, user_id) DO NOTHING",
                ps -> {
                    ps.setInt(1, groupId);
                    ps.setInt(2, userId);
                    ps.setString(3, role.name());
                });
    }

    /** Xoá thành viên khỏi nhóm. Trả về số dòng xoá (0 nếu không phải thành viên). */
    public int deleteMember(Connection c, int groupId, int userId) throws SQLException {
        return Db.update(c, "DELETE FROM conversation_members WHERE conversation_id = ? AND user_id = ?",
                ps -> {
                    ps.setInt(1, groupId);
                    ps.setInt(2, userId);
                });
    }

    /** Đổi vai trò (ADMIN / MEMBER) của một thành viên. */
    public int updateRole(Connection c, int groupId, int userId, GroupMember.Role role) throws SQLException {
        return Db.update(c, "UPDATE conversation_members SET role = ? WHERE conversation_id = ? AND user_id = ?",
                ps -> {
                    ps.setString(1, role.name());
                    ps.setInt(2, groupId);
                    ps.setInt(3, userId);
                });
    }

    /** Đổi tên nhóm. */
    public int updateName(Connection c, int groupId, String name) throws SQLException {
        return Db.update(c, "UPDATE conversations SET name = ? WHERE id = ? AND type = 'GROUP'",
                ps -> {
                    ps.setString(1, name);
                    ps.setInt(2, groupId);
                });
    }

    /** Tăng {@code key_version} khi thành viên thay đổi (nhóm mã hoá đổi khoá theo, xem {@code GroupKeyService}). */
    public int bumpKeyVersion(Connection c, int groupId) throws SQLException {
        return Db.update(c, "UPDATE conversations SET key_version = key_version + 1 WHERE id = ?",
                ps -> ps.setInt(1, groupId));
    }

    /** Xoá hẳn nhóm (khi người cuối cùng rời nhóm); thành viên, tin nhắn, khoá nhóm xoá theo (CASCADE). */
    public int deleteGroup(Connection c, int groupId) throws SQLException {
        return Db.update(c, "DELETE FROM conversations WHERE id = ? AND type = 'GROUP'", ps -> ps.setInt(1, groupId));
    }

    // ------------------------------------------------------------------ đọc kết quả

    private static GroupSummary mapSummary(java.sql.ResultSet rs) throws SQLException {
        GroupSummary g = new GroupSummary();
        g.setId(rs.getInt("id"));
        g.setName(rs.getString("name"));
        g.setEncrypted(rs.getBoolean("is_encrypted"));
        Timestamp created = rs.getTimestamp("created_at");
        g.setCreatedAt(created == null ? null : created.toLocalDateTime());
        g.setCreatorUsername(rs.getString("creator"));
        g.setMemberCount(rs.getInt("member_count"));
        g.setAdminCount(rs.getInt("admin_count"));
        g.setViewerAdmin(rs.getBoolean("viewer_admin"));
        return g;
    }
}
