package com.chatsystem.dao;

import com.chatsystem.common.db.Db;
import com.chatsystem.model.Conversation;
import com.chatsystem.model.ConversationSummary;
import com.chatsystem.model.Message;
import com.chatsystem.model.MessageSearchResult;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Hội thoại và tin nhắn: bảng {@code conversations}, {@code conversation_members}, {@code messages},
 * {@code message_hidden}. Chỉ chứa SQL (câu đã chạy thử nằm trong {@code docs/notes/friends-chat-queries.md}).
 * Quy tắc (phải là thành viên mới được đọc / gửi, tin không rỗng, không nhắn khi bị chặn...) nằm ở {@code ChatService}.
 */
public class MessageDao {

    /** Cột của tin nhắn, kèm họ tên người gửi ({@code s} là bảng users nối theo sender_id). */
    private static final String COLUMNS =
            "m.id, m.conversation_id, m.sender_id, m.content, m.iv, m.key_version, m.sent_at, s.full_name AS sender_name";

    /** Tin {@code m} còn hiện với thành viên {@code cm}: chưa xoá phía mình và gửi sau mốc "Xoá toàn bộ lịch sử". */
    private static final String VISIBLE_TO_MEMBER =
            "(cm.cleared_at IS NULL OR m.sent_at > cm.cleared_at) "
                    + "AND NOT EXISTS (SELECT 1 FROM message_hidden h WHERE h.user_id = cm.user_id AND h.message_id = m.id)";

    // ------------------------------------------------------------------ hội thoại

    /** Id cuộc chat riêng theo {@code private_key} ("<id nhỏ>_<id lớn>"), rỗng nếu 2 người chưa chat lần nào. */
    public Optional<Integer> findPrivateConversationId(String privateKey) {
        return Db.queryOne("SELECT id FROM conversations WHERE type = 'PRIVATE' AND private_key = ?",
                ps -> ps.setString(1, privateKey), rs -> rs.getInt("id"));
    }

    /** Thông tin 1 cuộc chat (loại, tên, có mã hoá không). */
    public Optional<Conversation> findConversation(int conversationId) {
        return Db.queryOne(
                "SELECT id, type, name, private_key, is_encrypted, key_version, created_by, created_at "
                        + "FROM conversations WHERE id = ?",
                ps -> ps.setInt(1, conversationId),
                rs -> {
                    Conversation c = new Conversation();
                    c.setId(rs.getInt("id"));
                    c.setType(Conversation.Type.valueOf(rs.getString("type")));
                    c.setName(rs.getString("name"));
                    c.setPrivateKey(rs.getString("private_key"));
                    c.setEncrypted(rs.getBoolean("is_encrypted"));
                    c.setKeyVersion(rs.getInt("key_version"));
                    int creator = rs.getInt("created_by");
                    c.setCreatedBy(rs.wasNull() ? null : creator);
                    c.setCreatedAt(toLocal(rs.getTimestamp("created_at")));
                    return c;
                });
    }

    /**
     * Tạo chat riêng giữa {@code creatorId} và {@code otherId} (gọi trong transaction của service).
     * Hai người cùng bấm một lúc thì UNIQUE(private_key) giữ lại đúng 1 cuộc chat: người đến sau không thêm
     * dòng mới ({@code ON CONFLICT DO NOTHING}) mà lấy id cuộc chat đã có.
     * Thành viên mới có {@code last_read_at} = lúc tạo, nên chỉ tin gửi sau đó mới tính là chưa đọc.
     *
     * @return id cuộc chat (mới tạo hoặc đã có)
     */
    public int createPrivateConversation(Connection c, int creatorId, int otherId) throws SQLException {
        String key = Conversation.privateKeyOf(creatorId, otherId);
        List<Integer> created = Db.query(c,
                "INSERT INTO conversations (type, private_key, created_by) VALUES ('PRIVATE', ?, ?) "
                        + "ON CONFLICT (private_key) DO NOTHING RETURNING id",
                ps -> {
                    ps.setString(1, key);
                    ps.setInt(2, creatorId);
                },
                rs -> rs.getInt(1));
        int id;
        if (!created.isEmpty()) {
            id = created.get(0);
        } else {
            id = Db.query(c, "SELECT id FROM conversations WHERE private_key = ?",
                    ps -> ps.setString(1, key), rs -> rs.getInt(1)).get(0);
        }
        Db.update(c,
                "INSERT INTO conversation_members (conversation_id, user_id, role, last_read_at) "
                        + "VALUES (?, ?, 'MEMBER', LOCALTIMESTAMP(3)), (?, ?, 'MEMBER', LOCALTIMESTAMP(3)) "
                        + "ON CONFLICT DO NOTHING",
                ps -> {
                    ps.setInt(1, id);
                    ps.setInt(2, creatorId);
                    ps.setInt(3, id);
                    ps.setInt(4, otherId);
                });
        return id;
    }

    /**
     * Danh sách hội thoại của {@code userId}, cuộc chat có tin mới nhất lên đầu. Mỗi dòng có tin cuối mình
     * còn thấy (bỏ tin đã xoá phía mình và trước mốc xoá lịch sử), số tin chưa đọc (tin của người khác gửi
     * sau {@code last_read_at}, chưa mở lần nào thì tính từ lúc vào cuộc chat), và với chat riêng là
     * người bên kia kèm trạng thái online theo điều kiện chung {@link UserDao#onlineSql(String)}.
     */
    public List<ConversationSummary> findConversations(int userId) {
        return Db.query(
                "SELECT c.id, c.type, c.name, c.is_encrypted, c.created_at, "
                        + "(SELECT COUNT(*) FROM conversation_members x WHERE x.conversation_id = c.id) AS member_count, "
                        + "o.id AS other_id, o.username AS other_username, o.full_name AS other_full_name, "
                        + UserDao.onlineSql("o") + " AS other_online, "
                        + "lm.content AS last_content, lm.iv AS last_iv, lm.sender_id AS last_sender_id, "
                        + "lm.sent_at AS last_at, ls.full_name AS last_sender_name, "
                        + "(SELECT COUNT(*) FROM messages m WHERE m.conversation_id = c.id "
                        + "   AND (m.sender_id IS NULL OR m.sender_id <> cm.user_id) "
                        + "   AND m.sent_at > COALESCE(cm.last_read_at, cm.joined_at) "
                        + "   AND " + VISIBLE_TO_MEMBER + ") AS unread "
                        + "FROM conversation_members cm "
                        + "JOIN conversations c ON c.id = cm.conversation_id "
                        + "LEFT JOIN conversation_members om ON c.type = 'PRIVATE' "
                        + "     AND om.conversation_id = c.id AND om.user_id <> cm.user_id "
                        + "LEFT JOIN users o ON o.id = om.user_id "
                        + "LEFT JOIN LATERAL (SELECT m.content, m.iv, m.sender_id, m.sent_at FROM messages m "
                        + "     WHERE m.conversation_id = c.id AND " + VISIBLE_TO_MEMBER
                        + "     ORDER BY m.id DESC LIMIT 1) lm ON TRUE "
                        + "LEFT JOIN users ls ON ls.id = lm.sender_id "
                        + "WHERE cm.user_id = ? "
                        + "ORDER BY COALESCE(lm.sent_at, c.created_at) DESC, c.id DESC",
                ps -> ps.setInt(1, userId),
                rs -> {
                    ConversationSummary s = new ConversationSummary();
                    s.setId(rs.getInt("id"));
                    s.setGroup("GROUP".equals(rs.getString("type")));
                    s.setEncrypted(rs.getBoolean("is_encrypted"));
                    s.setCreatedAt(toLocal(rs.getTimestamp("created_at")));
                    s.setMemberCount(rs.getInt("member_count"));
                    int other = rs.getInt("other_id");
                    if (!rs.wasNull()) {
                        s.setOtherUserId(other);
                        s.setOtherUsername(rs.getString("other_username"));
                        s.setOtherOnline(rs.getBoolean("other_online"));
                    }
                    s.setTitle(s.isGroup() ? rs.getString("name")
                            : rs.getString("other_full_name") != null ? rs.getString("other_full_name")
                            : "Người dùng đã bị xoá");
                    s.setLastContent(rs.getString("last_content"));
                    s.setLastEncrypted(rs.getString("last_iv") != null);
                    int lastSender = rs.getInt("last_sender_id");
                    s.setLastSenderId(rs.wasNull() ? null : lastSender);
                    s.setLastSenderName(rs.getString("last_sender_name"));
                    s.setLastAt(toLocal(rs.getTimestamp("last_at")));
                    s.setUnreadCount(rs.getInt("unread"));
                    return s;
                });
    }

    /** Mã của mọi thành viên trong cuộc chat. */
    public List<Integer> memberIds(int conversationId) {
        return Db.query("SELECT user_id FROM conversation_members WHERE conversation_id = ?",
                ps -> ps.setInt(1, conversationId),
                rs -> rs.getInt(1));
    }

    public boolean isMember(int conversationId, int userId) {
        return Db.queryOne("SELECT 1 FROM conversation_members WHERE conversation_id = ? AND user_id = ?",
                ps -> {
                    ps.setInt(1, conversationId);
                    ps.setInt(2, userId);
                }, rs -> 1).isPresent();
    }

    /** Đánh dấu đã đọc tới lúc này (mở cuộc chat, hoặc đang mở thì có tin mới). */
    public void markRead(int conversationId, int userId) {
        Db.update("UPDATE conversation_members SET last_read_at = LOCALTIMESTAMP(3) "
                        + "WHERE conversation_id = ? AND user_id = ?",
                ps -> {
                    ps.setInt(1, conversationId);
                    ps.setInt(2, userId);
                });
    }

    /**
     * "Xoá toàn bộ lịch sử" phía {@code userId}: ẩn mọi tin gửi tới lúc này, người kia vẫn thấy.
     * Dùng giờ của CSDL ({@code LOCALTIMESTAMP(3)}) giống {@code messages.sent_at} để so sánh cùng một đồng hồ.
     */
    public int clearHistory(int conversationId, int userId) {
        return Db.update("UPDATE conversation_members SET cleared_at = LOCALTIMESTAMP(3), last_read_at = LOCALTIMESTAMP(3) "
                        + "WHERE conversation_id = ? AND user_id = ?",
                ps -> {
                    ps.setInt(1, conversationId);
                    ps.setInt(2, userId);
                });
    }

    // ------------------------------------------------------------------ tin nhắn

    /**
     * Tin của một cuộc chat mà {@code viewerId} được thấy, có {@code id > afterId}, theo thứ tự gửi.
     * {@code afterId = 0} để tải toàn bộ lịch sử; khung chat hỏi mỗi giây với id tin cuối đang có.
     * Bỏ tin người xem đã xoá phía mình ({@code message_hidden}) và tin trước mốc {@code cleared_at}.
     * Người không phải thành viên thì nhận danh sách rỗng.
     */
    public List<Message> findVisibleAfter(int conversationId, int viewerId, long afterId) {
        return Db.query(
                "SELECT " + COLUMNS + " FROM messages m "
                        + "JOIN conversation_members cm ON cm.conversation_id = m.conversation_id AND cm.user_id = ? "
                        + "LEFT JOIN users s ON s.id = m.sender_id "
                        + "WHERE m.conversation_id = ? AND m.id > ? AND " + VISIBLE_TO_MEMBER + " "
                        + "ORDER BY m.id",
                ps -> {
                    ps.setInt(1, viewerId);
                    ps.setInt(2, conversationId);
                    ps.setLong(3, afterId);
                },
                MessageDao::map);
    }

    /** Một tin theo id (kèm họ tên người gửi), không lọc theo người xem. */
    public Optional<Message> findById(long messageId) {
        return Db.queryOne(
                "SELECT " + COLUMNS + " FROM messages m LEFT JOIN users s ON s.id = m.sender_id WHERE m.id = ?",
                ps -> ps.setLong(1, messageId),
                MessageDao::map);
    }

    /** Thêm 1 tin và trả về id. Tin thường thì {@code iv}, {@code keyVersion} để {@code null}. */
    public long insert(Message m) {
        return Db.insert(INSERT_SQL, ps -> bindInsert(ps, m));
    }

    /** Như {@link #insert(Message)} nhưng trong transaction đang chạy (gửi tin mã hoá). */
    public long insert(Connection c, Message m) throws SQLException {
        return Db.insert(c, INSERT_SQL, ps -> bindInsert(ps, m));
    }

    private static final String INSERT_SQL =
            "INSERT INTO messages (conversation_id, sender_id, content, iv, key_version) VALUES (?, ?, ?, ?, ?)";

    private static void bindInsert(java.sql.PreparedStatement ps, Message m) throws SQLException {
        ps.setInt(1, m.getConversationId());
        ps.setInt(2, m.getSenderId());
        ps.setString(3, m.getContent());
        ps.setString(4, m.getIv());
        if (m.getKeyVersion() == null) {
            ps.setNull(5, Types.INTEGER);
        } else {
            ps.setInt(5, m.getKeyVersion());
        }
    }

    /** "Xoá 1 tin" phía {@code userId}: chỉ ẩn với người này. Đã ẩn rồi thì bỏ qua. */
    public void hide(int userId, long messageId) {
        Db.update("INSERT INTO message_hidden (user_id, message_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                ps -> {
                    ps.setInt(1, userId);
                    ps.setLong(2, messageId);
                });
    }

    /**
     * "Xoá nhiều tin" phía {@code userId} trong transaction đang chạy. Tin đã ẩn rồi thì bỏ qua.
     *
     * @return số tin vừa ẩn thêm
     */
    public int hideAll(Connection c, int userId, Collection<Long> messageIds) throws SQLException {
        int n = 0;
        for (long id : messageIds) {
            n += Db.update(c, "INSERT INTO message_hidden (user_id, message_id) VALUES (?, ?) ON CONFLICT DO NOTHING",
                    ps -> {
                        ps.setInt(1, userId);
                        ps.setLong(2, id);
                    });
        }
        return n;
    }

    /**
     * Cuộc chat chứa từng tin (id tin -> id cuộc chat). Tin không còn trong CSDL thì không có trong kết quả.
     */
    public Map<Long, Integer> conversationOf(Collection<Long> messageIds) {
        Map<Long, Integer> out = new LinkedHashMap<>();
        for (long id : messageIds) {
            Db.queryOne("SELECT conversation_id FROM messages WHERE id = ?", ps -> ps.setLong(1, id),
                    rs -> rs.getInt(1)).ifPresent(conv -> out.put(id, conv));
        }
        return out;
    }

    /**
     * Tìm tin chứa {@code keyword} trong mọi cuộc chat của {@code userId}, không phân biệt hoa thường và dấu
     * ({@code unaccent(...) ILIKE unaccent(...)}). Bỏ tin đã xoá phía mình, tin trước mốc xoá lịch sử và
     * nhóm mã hoá (máy chủ chỉ có bản mã). Mới nhất trước, tối đa {@code limit} dòng.
     * Ký tự {@code %}, {@code _}, {@code \} trong từ khoá được tìm đúng như gõ.
     */
    public List<MessageSearchResult> search(int userId, String keyword, int limit) {
        String pattern = "%" + keyword.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return Db.query(
                "SELECT m.id, m.conversation_id, m.sender_id, s.full_name AS sender_name, m.content, m.sent_at, "
                        + "c.type, c.name, o.full_name AS other_full_name "
                        + "FROM conversation_members cm "
                        + "JOIN conversations c ON c.id = cm.conversation_id AND NOT c.is_encrypted "
                        + "JOIN messages m ON m.conversation_id = c.id "
                        + "LEFT JOIN users s ON s.id = m.sender_id "
                        + "LEFT JOIN conversation_members om ON c.type = 'PRIVATE' "
                        + "     AND om.conversation_id = c.id AND om.user_id <> cm.user_id "
                        + "LEFT JOIN users o ON o.id = om.user_id "
                        + "WHERE cm.user_id = ? AND m.iv IS NULL "
                        + "  AND unaccent(m.content) ILIKE unaccent(?) "
                        + "  AND " + VISIBLE_TO_MEMBER + " "
                        + "ORDER BY m.sent_at DESC, m.id DESC LIMIT ?",
                ps -> {
                    ps.setInt(1, userId);
                    ps.setString(2, pattern);
                    ps.setInt(3, limit);
                },
                rs -> {
                    MessageSearchResult r = new MessageSearchResult();
                    r.setMessageId(rs.getLong("id"));
                    r.setConversationId(rs.getInt("conversation_id"));
                    int sender = rs.getInt("sender_id");
                    r.setSenderId(rs.wasNull() ? null : sender);
                    r.setSenderName(rs.getString("sender_name"));
                    r.setContent(rs.getString("content"));
                    r.setSentAt(toLocal(rs.getTimestamp("sent_at")));
                    r.setGroup("GROUP".equals(rs.getString("type")));
                    r.setConversationTitle(r.isGroup() ? rs.getString("name")
                            : rs.getString("other_full_name") != null ? rs.getString("other_full_name")
                            : "Người dùng đã bị xoá");
                    return r;
                });
    }

    // ------------------------------------------------------------------ nội bộ

    private static Message map(ResultSet rs) throws SQLException {
        Message m = new Message();
        m.setId(rs.getLong("id"));
        m.setConversationId(rs.getInt("conversation_id"));
        int sender = rs.getInt("sender_id");
        m.setSenderId(rs.wasNull() ? null : sender);
        m.setContent(rs.getString("content"));
        m.setIv(rs.getString("iv"));
        int keyVersion = rs.getInt("key_version");
        m.setKeyVersion(rs.wasNull() ? null : keyVersion);
        m.setSentAt(toLocal(rs.getTimestamp("sent_at")));
        m.setSenderName(rs.getString("sender_name"));
        return m;
    }

    private static LocalDateTime toLocal(Timestamp t) {
        return t == null ? null : t.toLocalDateTime();
    }
}
