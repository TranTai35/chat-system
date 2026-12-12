# Truy vấn bạn bè và chat (Phiên bản 2)

Phụ trách: Nguyễn Trần Trung Nhân (24127476). Issue #36.

Các câu SQL dưới đây đã chạy thử trên **PostgreSQL 14** với `script/create_db.sql` + `script/sample_data.sql` (issue #57; bản MySQL cũ ở issue #36). Người đang đăng nhập trong ví dụ là `nhanntt` (id 4). Câu có thay đổi dữ liệu được chạy trong `BEGIN ... ROLLBACK` để đếm số dòng mà không làm hỏng dữ liệu mẫu.

Trong Java các câu này nằm ở `dao/FriendDao` và `dao/MessageDao` (dùng dấu `?`), quy tắc của đề nằm ở `service/FriendService` và `service/ChatService`.

## Bạn bè

### 1. Danh sách bạn bè, lọc theo tên
`FriendDao.findFriends(userId, keyword)`. Bạn bè lưu 2 chiều nên chỉ cần `WHERE f.user_id = ?`.

```sql
SELECT u.id, u.username, u.full_name,
       (u.is_online AND u.last_seen >= LOCALTIMESTAMP - INTERVAL '3 minutes') AS online
  FROM friendships f
  JOIN users u ON u.id = f.friend_id
 WHERE f.user_id = 4
   AND ('lan' = '' OR unaccent(u.username) ILIKE unaccent('%lan%')
                   OR unaccent(u.full_name) ILIKE unaccent('%lan%'))
 ORDER BY u.full_name, u.username;
```

| Thử | Kết quả |
| --- | --- |
| Không lọc | 3 dòng: `minhlq`, `lanpt`, `taitp` |
| Lọc `lan` | 1 dòng: `lanpt` |
| Lọc `pham thi` (không dấu) | 1 dòng: `lanpt` (nhờ `unaccent`) |
| Lọc `TAI` (chữ hoa) | 1 dòng: `taitp` (nhờ `ILIKE`) |

Cột `online` không tự viết điều kiện: Java ghép chuỗi từ hàm chung `UserDao.onlineSql("u")` của Tài (`is_online AND last_seen >= LOCALTIMESTAMP - INTERVAL '3 minutes'`).
MySQL so sánh không dấu nhờ collation `ai_ci`; PostgreSQL không có sẵn nên dùng `unaccent(...) ILIKE unaccent(...)` (extension `unaccent` tạo trong `create_db.sql`).

### 1b. Bạn bè đang online
`FriendDao.findOnlineFriends(userId)` (issue #48): câu trên, bỏ phần lọc tên, thêm điều kiện online vào `WHERE`.

```sql
SELECT u.id, u.username, u.full_name
  FROM friendships f
  JOIN users u ON u.id = f.friend_id
 WHERE f.user_id = 2
   AND (u.is_online AND u.last_seen >= LOCALTIMESTAMP - INTERVAL '3 minutes')
 ORDER BY u.full_name, u.username;
```
Ngay sau khi chạy `sample_data.sql`: 3 dòng (`myltk`, `nhanntt`, `lanpt`). `ducnm` có `is_online = TRUE` nhưng `last_seen` cũ (ứng dụng bị tắt ngang) nên không có. Sau 3 phút không ai gửi tín hiệu thì 0 dòng.

### 2. Lời mời đang chờ gửi tới mình
`FriendDao.findIncomingRequests(receiverId)`, mới nhất trước.

```sql
SELECT u.id, u.username, u.full_name,
       (u.is_online AND u.last_seen >= LOCALTIMESTAMP - INTERVAL '3 minutes') AS online, r.receiver_id, r.created_at
  FROM friend_requests r
  JOIN users u ON u.id = r.sender_id
 WHERE r.receiver_id = 4
 ORDER BY r.created_at DESC;
```
Kết quả: 2 dòng, `myltk` (16/11 20:10) rồi `phucvh` (15/11 08:44).

### 3. Gửi lời mời
Trước khi gửi, service kiểm tra 3 điều (mỗi câu trả về 1 dòng hoặc 0 dòng):

```sql
-- đã là bạn?
SELECT 1 FROM friendships WHERE user_id = 4 AND friend_id = 11;
-- có ai chặn ai không (chiều nào cũng tính)?
SELECT 1 FROM blocks WHERE (blocker_id = 4 AND blocked_id = 11) OR (blocker_id = 11 AND blocked_id = 4);
-- đã có lời mời đang chờ? (kiểm tra cả 2 chiều, mỗi chiều 1 câu)
SELECT 1 FROM friend_requests WHERE sender_id = 4 AND receiver_id = 11;

INSERT INTO friend_requests (sender_id, receiver_id) VALUES (4, 11);
```

| Thử | Kết quả |
| --- | --- |
| `nhanntt` → `anhht` (11) | 3 câu kiểm tra đều 0 dòng; `INSERT` thêm 1 dòng |
| `minhlq` (6) → `myltk` (12) | câu kiểm tra chặn ra 1 dòng (`myltk` đã chặn `minhlq`), service báo lỗi |

### 4. Đồng ý lời mời (1 transaction)
```sql
BEGIN;
DELETE FROM friend_requests WHERE sender_id = 12 AND receiver_id = 4;      -- 1 dòng (0 = lời mời không còn, báo lỗi)
INSERT INTO friendships (user_id, friend_id) VALUES (4, 12), (12, 4);      -- 2 dòng
COMMIT;
```
Sau khi đồng ý, `nhanntt` có 4 bạn (trước đó 3).

### 5. Từ chối lời mời
```sql
DELETE FROM friend_requests WHERE sender_id = 13 AND receiver_id = 4;      -- 1 dòng
```

### 6. Huỷ kết bạn
```sql
DELETE FROM friendships
 WHERE (user_id = 4 AND friend_id = 5) OR (user_id = 5 AND friend_id = 4);  -- 2 dòng
```

### 7. Chặn (huỷ kết bạn luôn, 1 transaction)
```sql
BEGIN;
INSERT INTO blocks (blocker_id, blocked_id) VALUES (4, 2) ON CONFLICT DO NOTHING;          -- 1 dòng (đã chặn rồi: 0 dòng, không lỗi)
DELETE FROM friendships
 WHERE (user_id = 4 AND friend_id = 2) OR (user_id = 2 AND friend_id = 4);                 -- 2 dòng
DELETE FROM friend_requests
 WHERE (sender_id = 4 AND receiver_id = 2) OR (sender_id = 2 AND receiver_id = 4);         -- 0 dòng (không có lời mời)
COMMIT;
```
Sau khi chặn, câu kiểm tra chặn ở mục 3 ra 1 dòng nên `taitp` không gửi lại lời mời được.

## Chat

### 8. Tìm chat riêng giữa 2 người
Chat riêng có `private_key = "<id nhỏ>_<id lớn>"` (UNIQUE), xem `Conversation.privateKeyOf(...)`.

```sql
SELECT id FROM conversations WHERE type = 'PRIVATE' AND private_key = '4_5';
```
Kết quả: 1 dòng, id 1 (chat `nhanntt` – `lanpt`). `4_11` (chưa chat với `anhht`): 0 dòng. Tạo chat mới làm ở đợt 3.

### 9. Lấy tin nhắn (lịch sử và tin mới theo `id > id_cuối`)
`MessageDao.findVisibleAfter(conversationId, viewerId, afterId)`. Lần đầu mở cuộc chat truyền `afterId = 0`; sau đó khung chat cứ khoảng 1 giây hỏi lại với id tin cuối đang có. JOIN `conversation_members` để người không phải thành viên nhận 0 dòng; bỏ tin đã xoá phía mình và tin trước mốc "Xoá toàn bộ lịch sử".

```sql
SELECT m.id, m.conversation_id, m.sender_id, m.content, m.iv, m.key_version, m.sent_at
  FROM messages m
  JOIN conversation_members cm ON cm.conversation_id = m.conversation_id AND cm.user_id = 4
 WHERE m.conversation_id = 1 AND m.id > 0
   AND (cm.cleared_at IS NULL OR m.sent_at > cm.cleared_at)
   AND NOT EXISTS (SELECT 1 FROM message_hidden h WHERE h.user_id = 4 AND h.message_id = m.id)
 ORDER BY m.id;
```

| Thử | Kết quả |
| --- | --- |
| Chat 1, `id > 0` | 8 dòng (toàn bộ lịch sử) |
| Chat 1, `id > 7` | 1 dòng (tin id 8 "Ok bạn, mai gửi nhé") |
| Nhóm "Lớp 24CTT3" (12), `nhanntt` đã xoá 1 tin phía mình | 6 / 7 tin |
| Chat 4, `huongvt` (7) đã xoá toàn bộ lịch sử | 0 / 2 tin |
| Chat 1, người ngoài `khangndh` (3) | 0 dòng |

Lấy tin theo `id` (tự tăng) chứ không theo `sent_at` để không sót tin khi 2 tin gửi cùng một mili giây.

### 10. Gửi tin
```sql
INSERT INTO messages (conversation_id, sender_id, content) VALUES (1, 4, 'Tin thử');   -- 1 dòng, trả về id mới
```
Tin nhóm mã hoá thì thêm `iv` và `key_version` (đợt 5).

## Chat riêng thời gian thực (issue #61)

### 11. Danh sách hội thoại
`MessageDao.findConversations(userId)`. Mỗi cuộc chat của mình kèm: người bên kia (chat riêng) và có online không (điều kiện chung `UserDao.onlineSql`), tin cuối mình còn thấy (`LATERAL ... ORDER BY m.id DESC LIMIT 1`, đã trừ tin xoá phía mình và trước `cleared_at`), số tin chưa đọc (tin của người khác gửi sau `last_read_at`, chưa mở lần nào thì tính từ `joined_at`).

```sql
SELECT c.id, c.type, c.name, c.is_encrypted,
       o.id AS other_id, o.full_name, (o.is_online AND o.last_seen >= LOCALTIMESTAMP - INTERVAL '3 minutes') AS other_online,
       lm.content, lm.sent_at,
       (SELECT COUNT(*) FROM messages m WHERE m.conversation_id = c.id
           AND (m.sender_id IS NULL OR m.sender_id <> cm.user_id)
           AND m.sent_at > COALESCE(cm.last_read_at, cm.joined_at)
           AND (cm.cleared_at IS NULL OR m.sent_at > cm.cleared_at)
           AND NOT EXISTS (SELECT 1 FROM message_hidden h WHERE h.user_id = cm.user_id AND h.message_id = m.id)) AS unread
  FROM conversation_members cm
  JOIN conversations c ON c.id = cm.conversation_id
  LEFT JOIN conversation_members om ON c.type = 'PRIVATE' AND om.conversation_id = c.id AND om.user_id <> cm.user_id
  LEFT JOIN users o ON o.id = om.user_id
  LEFT JOIN LATERAL (SELECT m.content, m.sent_at FROM messages m
                      WHERE m.conversation_id = c.id
                        AND (cm.cleared_at IS NULL OR m.sent_at > cm.cleared_at)
                        AND NOT EXISTS (SELECT 1 FROM message_hidden h WHERE h.user_id = cm.user_id AND h.message_id = m.id)
                      ORDER BY m.id DESC LIMIT 1) lm ON TRUE
 WHERE cm.user_id = 4
 ORDER BY COALESCE(lm.sent_at, c.created_at) DESC, c.id DESC;
```
Dữ liệu mẫu: `nhanntt` có 5 cuộc chat (3 riêng, 2 nhóm); chat với `lanpt` có 1 tin chưa đọc ("Ok bạn, mai gửi nhé"). `sample_data.sql` đặt `last_read_at` của mọi người bằng tin cuối (đã đọc hết), trừ ví dụ này.

### 12. Tạo chat riêng khi hai người chưa chat lần nào (1 transaction)
```sql
BEGIN;
INSERT INTO conversations (type, private_key, created_by) VALUES ('PRIVATE', '4_11', 4)
ON CONFLICT (private_key) DO NOTHING RETURNING id;            -- 1 dòng; người đến sau: 0 dòng -> SELECT id theo private_key
INSERT INTO conversation_members (conversation_id, user_id, role, last_read_at)
VALUES (17, 4, 'MEMBER', LOCALTIMESTAMP(3)), (17, 11, 'MEMBER', LOCALTIMESTAMP(3))
ON CONFLICT DO NOTHING;                                        -- 2 dòng
COMMIT;
```
Thử 8 luồng cùng mở chat giữa `thaonp` và `tuanpm`: chỉ có 1 dòng `conversations`, 2 thành viên, không luồng nào lỗi.

### 13. Đã đọc, xoá 1 tin, xoá toàn bộ lịch sử (phía mình)
```sql
UPDATE conversation_members SET last_read_at = LOCALTIMESTAMP(3) WHERE conversation_id = 17 AND user_id = 4;
INSERT INTO message_hidden (user_id, message_id) VALUES (4, 62) ON CONFLICT DO NOTHING;
UPDATE conversation_members SET cleared_at = LOCALTIMESTAMP(3), last_read_at = LOCALTIMESTAMP(3)
 WHERE conversation_id = 17 AND user_id = 11;
```
Mốc thời gian lấy bằng giờ CSDL (`LOCALTIMESTAMP(3)`), cùng đồng hồ với `messages.sent_at`. Gửi tin xong service đọc lại tin theo id để giờ gửi trả về cũng là giờ CSDL.

## Chat nhóm, tìm tin nhắn, xoá nhiều tin (issue #68)

### 14. Tìm trong tin nhắn của mọi cuộc chat
`MessageDao.search(userId, keyword, 200)`. Không phân biệt hoa thường và dấu (`unaccent` + `ILIKE`); `%`, `_`, `\` trong từ khoá được thoát nên tìm đúng như gõ. Bỏ tin đã xoá phía mình, tin trước `cleared_at` và nhóm mã hoá (máy chủ chỉ có bản mã).
```sql
SELECT m.id, m.conversation_id, s.full_name AS sender_name, m.content, m.sent_at,
       CASE WHEN c.type = 'GROUP' THEN c.name ELSE o.full_name END AS conversation_title
  FROM conversation_members cm
  JOIN conversations c ON c.id = cm.conversation_id AND NOT c.is_encrypted
  JOIN messages m ON m.conversation_id = c.id
  LEFT JOIN users s ON s.id = m.sender_id
  LEFT JOIN conversation_members om ON c.type = 'PRIVATE' AND om.conversation_id = c.id AND om.user_id <> cm.user_id
  LEFT JOIN users o ON o.id = om.user_id
 WHERE cm.user_id = 4 AND m.iv IS NULL
   AND unaccent(m.content) ILIKE unaccent('%do an%')
   AND (cm.cleared_at IS NULL OR m.sent_at > cm.cleared_at)
   AND NOT EXISTS (SELECT 1 FROM message_hidden h WHERE h.user_id = cm.user_id AND h.message_id = m.id)
 ORDER BY m.sent_at DESC, m.id DESC
 LIMIT 200;
```
Dữ liệu mẫu: `nhanntt` tìm "do an" hoặc "ĐỒ ÁN" đều ra 3 tin (2 tin ở nhóm Lớp 24CTT3, 1 tin trong chat riêng với `taitp`), không ra tin của nhóm mã hoá "Nhóm đồ án Java".
Tìm trong 1 nhóm mã hoá thì dùng ô tìm trong cuộc chat: tìm ở máy mình trên nội dung đã giải mã.

### 15. Xoá nhiều tin phía mình (1 transaction)
Service kiểm tra mọi tin đều còn và thuộc cuộc chat mình là thành viên, rồi mới ẩn cả lô; có 1 tin không hợp lệ thì không ẩn tin nào.
```sql
BEGIN;
INSERT INTO message_hidden (user_id, message_id) VALUES (4, 61) ON CONFLICT DO NOTHING;
INSERT INTO message_hidden (user_id, message_id) VALUES (4, 62) ON CONFLICT DO NOTHING;
COMMIT;
```

## Quy tắc kiểm tra ở service

Bản PostgreSQL có thêm `CHECK` ở CSDL cho "không tự kết bạn / gửi lời mời / chặn / báo cáo chính mình" (MySQL không cho `CHECK` trên cột khoá ngoại có `CASCADE`). Service vẫn kiểm tra trước để báo lỗi dễ hiểu thay vì lỗi CSDL.

| Quy tắc | Chỗ kiểm tra |
| --- | --- |
| Không tự kết bạn, không tự chặn mình, không nhắn cho chính mình | `FriendService.sendRequest`, `block`; `ChatService.findPrivateConversation` |
| Không gửi lời mời khi đã là bạn, đã có lời mời (chiều nào cũng vậy), hoặc bị chặn | `FriendService.sendRequest` |
| Chặn thì huỷ kết bạn và xoá lời mời giữa 2 người, trong 1 transaction | `FriendService.block` |
| Đồng ý lời mời: xoá lời mời + thêm 2 dòng bạn bè trong 1 transaction | `FriendService.acceptRequest` |
| Chỉ thành viên mới được đọc và gửi tin; tin không rỗng, tối đa 2000 ký tự | `ChatService.loadMessages`, `sendText` |
| Chat riêng: một trong hai người đã chặn người kia thì không gửi được tin; chưa có cuộc chat thì không tạo được (có rồi vẫn mở xem lịch sử) | `ChatService.sendText`, `openPrivateConversation` |
| Không nhắn cho chính mình, cho admin hay người không tồn tại | `ChatService.openPrivateConversation` |
| Nhóm mã hoá không nhận tin bản rõ (mã hoá nhóm làm ở đợt sau) | `ChatService.sendText` |
| Xoá tin / xoá lịch sử / đánh dấu đã đọc chỉ trong cuộc chat mình là thành viên | `ChatService.hideMessage`, `clearHistory`, `markRead` |
| Xoá nhiều tin: 1–500 tin, tin nào cũng phải còn và thuộc cuộc chat của mình, nếu không thì không ẩn tin nào | `ChatService.hideMessages` |
| Tìm tin: từ khoá không rỗng, tối đa 100 ký tự; chỉ trong cuộc chat của mình, tối đa 200 dòng | `ChatService.searchMessages` |

Đã thử các quy tắc trên bằng một chương trình nhỏ gọi thẳng `FriendService`, `ChatService` với dữ liệu mẫu: 34/34 ca đúng (gồm cả các ca phải báo lỗi).
