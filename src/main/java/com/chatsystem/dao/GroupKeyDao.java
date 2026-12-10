package com.chatsystem.dao;

import com.chatsystem.common.db.Db;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Khoá của nhóm mã hoá: bảng {@code group_keys}, cột {@code conversations.is_encrypted / key_version}
 * và {@code users.public_key}. Chỉ chứa SQL; quy tắc nằm ở {@code GroupKeyService} và {@code ChatService}.
 */
public class GroupKeyDao {

    /** Trạng thái mã hoá của 1 nhóm. */
    public record GroupKeyState(boolean encrypted, int keyVersion) {
    }

    /** Thành viên nhóm cùng khoá công khai ({@code null} nếu người đó chưa có khoá). */
    public record MemberKey(int userId, String publicKey) {
    }

    /**
     * Khoá dòng nhóm (FOR UPDATE) và đọc trạng thái mã hoá; rỗng nếu không phải nhóm.
     * Dùng khi đổi khoá: chặn gửi tin mã hoá cho đến hết transaction.
     */
    public Optional<GroupKeyState> lockForUpdate(Connection c, int groupId) throws SQLException {
        return state(c, groupId, "FOR UPDATE");
    }

    /**
     * Khoá chia sẻ dòng nhóm (FOR SHARE) và đọc trạng thái mã hoá. Dùng khi gửi tin mã hoá: nhiều người gửi
     * cùng lúc được, nhưng phải chờ nếu nhóm đang đổi khoá, nên tin không bao giờ dùng khoá vừa bị thay.
     */
    public Optional<GroupKeyState> lockForShare(Connection c, int groupId) throws SQLException {
        return state(c, groupId, "FOR SHARE");
    }

    private Optional<GroupKeyState> state(Connection c, int groupId, String lock) throws SQLException {
        return Db.query(c, "SELECT is_encrypted, key_version FROM conversations WHERE id = ? AND type = 'GROUP' " + lock,
                ps -> ps.setInt(1, groupId),
                rs -> new GroupKeyState(rs.getBoolean("is_encrypted"), rs.getInt("key_version")))
                .stream().findFirst();
    }

    /** Thành viên hiện tại của nhóm và khoá công khai của họ. */
    public List<MemberKey> memberKeys(Connection c, int groupId) throws SQLException {
        return Db.query(c, "SELECT u.id, u.public_key FROM conversation_members m JOIN users u ON u.id = m.user_id "
                        + "WHERE m.conversation_id = ? ORDER BY u.id",
                ps -> ps.setInt(1, groupId),
                rs -> new MemberKey(rs.getInt("id"), rs.getString("public_key")));
    }

    /** Phiên bản khoá {@code keyVersion} của nhóm đã có khoá cho ai chưa. */
    public boolean hasKeys(Connection c, int groupId, int keyVersion) throws SQLException {
        return !Db.query(c, "SELECT 1 FROM group_keys WHERE conversation_id = ? AND key_version = ? LIMIT 1",
                ps -> {
                    ps.setInt(1, groupId);
                    ps.setInt(2, keyVersion);
                }, rs -> 1).isEmpty();
    }

    /** Có khoá của {@code userId} ở phiên bản {@code keyVersion} không. */
    public boolean hasKey(Connection c, int groupId, int userId, int keyVersion) throws SQLException {
        return !Db.query(c, "SELECT 1 FROM group_keys WHERE conversation_id = ? AND user_id = ? AND key_version = ?",
                ps -> {
                    ps.setInt(1, groupId);
                    ps.setInt(2, userId);
                    ps.setInt(3, keyVersion);
                }, rs -> 1).isEmpty();
    }

    /** Tăng {@code key_version} và trả về giá trị mới. */
    public int bumpKeyVersion(Connection c, int groupId) throws SQLException {
        return Db.query(c, "UPDATE conversations SET key_version = key_version + 1 WHERE id = ? RETURNING key_version",
                ps -> ps.setInt(1, groupId), rs -> rs.getInt(1)).get(0);
    }

    /** Lưu khoá nhóm đã bọc cho 1 thành viên. */
    public void insertKey(Connection c, int groupId, int userId, int keyVersion, String encryptedKey) throws SQLException {
        Db.update(c, "INSERT INTO group_keys (conversation_id, user_id, key_version, encrypted_key) VALUES (?, ?, ?, ?)",
                ps -> {
                    ps.setInt(1, groupId);
                    ps.setInt(2, userId);
                    ps.setInt(3, keyVersion);
                    ps.setString(4, encryptedKey);
                });
    }

    /** Mọi khoá (đã bọc) của {@code userId} trong nhóm: phiên bản khoá -> khoá đã bọc, tăng dần theo phiên bản. */
    public Map<Integer, String> keysOf(int groupId, int userId) {
        Map<Integer, String> result = new LinkedHashMap<>();
        Db.query("SELECT key_version, encrypted_key FROM group_keys WHERE conversation_id = ? AND user_id = ? "
                        + "ORDER BY key_version",
                ps -> {
                    ps.setInt(1, groupId);
                    ps.setInt(2, userId);
                }, rs -> result.put(rs.getInt("key_version"), rs.getString("encrypted_key")));
        return result;
    }

    /** Id các nhóm mã hoá mà {@code userId} đang tham gia. */
    public List<Integer> encryptedGroupsOf(int userId) {
        return Db.query("SELECT c.id FROM conversations c JOIN conversation_members m ON m.conversation_id = c.id "
                        + "WHERE m.user_id = ? AND c.type = 'GROUP' AND c.is_encrypted ORDER BY c.id",
                ps -> ps.setInt(1, userId), rs -> rs.getInt(1));
    }

    /** Khoá công khai hiện tại của {@code userId} ({@code null} nếu chưa có). */
    public String publicKeyOf(int userId) {
        List<String> rows = Db.query("SELECT public_key FROM users WHERE id = ?", ps -> ps.setInt(1, userId),
                rs -> rs.getString(1));
        return rows.isEmpty() ? null : rows.get(0);   // queryOne không nhận giá trị null
    }

    /** Lưu khoá công khai của {@code userId}. */
    public boolean updatePublicKey(int userId, String publicKey) {
        return Db.update("UPDATE users SET public_key = ? WHERE id = ?", ps -> {
            ps.setString(1, publicKey);
            ps.setInt(2, userId);
        }) > 0;
    }
}
