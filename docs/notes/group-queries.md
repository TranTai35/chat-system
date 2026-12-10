# Truy vấn nhóm chat phía người dùng (Phiên bản 2)

Phụ trách: Nguyễn Đặng Hoàng Khang (24127410). Issue #60, phần A.

Các câu SQL dưới đây đã chạy thử trên **PostgreSQL 16** với `script/create_db.sql` + `script/sample_data.sql`. Người đang đăng nhập trong ví dụ là `khangndh` (id 3). Câu thay đổi dữ liệu chạy trong `BEGIN ... ROLLBACK` để đếm số dòng mà không làm hỏng dữ liệu mẫu.

Trong Java các câu này nằm ở `dao/GroupDao` (dùng dấu `?`), quy tắc nằm ở `service/GroupServiceImpl`. Câu A3 của admin (tất cả nhóm, thành viên nhóm) vẫn ở `dao/AdminStatsDao`, xem `admin-queries.md`.

## Đọc

### 1. Nhóm của mình
`GroupDao.findGroupsOf(userId)`. Cột `viewer_admin` cho biết mình có là admin nhóm không (màn Quản lý nhóm dùng để bật nút).

```sql
SELECT c.id, c.name, c.is_encrypted, c.created_at, cu.username AS creator,
       (SELECT COUNT(*) FROM conversation_members m WHERE m.conversation_id = c.id) AS member_count,
       (SELECT COUNT(*) FROM conversation_members m WHERE m.conversation_id = c.id AND m.role = 'ADMIN') AS admin_count,
       EXISTS (SELECT 1 FROM conversation_members m
                WHERE m.conversation_id = c.id AND m.user_id = 3 AND m.role = 'ADMIN') AS viewer_admin
  FROM conversations c
  JOIN conversation_members me ON me.conversation_id = c.id AND me.user_id = 3
  LEFT JOIN users cu ON cu.id = c.created_by
 WHERE c.type = 'GROUP'
 ORDER BY c.name, c.id;
```

Kết quả: 3 dòng, `Lớp 24CTT3` (9 thành viên, 2 admin), `Nhóm đồ án Java` (3, 1), `Đá bóng thứ 7` (5, 1); `viewer_admin` đều `false`.

`GroupDao.findGroup(groupId, viewerId)` dùng cùng các cột, thay `JOIN me` bằng `WHERE c.id = ? AND c.type = 'GROUP'`.

### 2. Vai trò của một người trong nhóm
`GroupDao.findRole(groupId, userId)`. Không có dòng = không phải thành viên (hoặc id là chat riêng).

```sql
SELECT m.role FROM conversation_members m
  JOIN conversations c ON c.id = m.conversation_id AND c.type = 'GROUP'
 WHERE m.conversation_id = 12 AND m.user_id = 2;
```

Kết quả: `ADMIN` (taitp là admin nhóm Lớp 24CTT3).

### 3. Người vào nhóm sớm nhất (nhận quyền admin khi admin cuối rời nhóm)
`GroupDao.findOldestMember(c, groupId, exceptUserId)`.

```sql
SELECT user_id FROM conversation_members
 WHERE conversation_id = 12 AND user_id <> 7
 ORDER BY joined_at, user_id LIMIT 1;
```

Kết quả: `2` (taitp).

## Ghi (trong một transaction)

Mỗi thao tác sửa nhóm mở 1 transaction, khoá dòng nhóm trước rồi mới kiểm tra quyền admin, nên 2 admin bấm cùng lúc không làm nhóm mất admin cuối cùng.

```sql
BEGIN;
-- khoá nhóm; không có dòng = nhóm không tồn tại hoặc là chat riêng
SELECT id FROM conversations WHERE id = 12 AND type = 'GROUP' FOR UPDATE;          -- 1 dòng

-- tạo nhóm (GroupDao.insertGroup), lấy id mới
INSERT INTO conversations (type, name, created_by) VALUES ('GROUP', 'Nhóm thử', 3) RETURNING id;   -- 1 dòng

-- thêm thành viên (GroupDao.insertMember); đã ở trong nhóm thì bỏ qua
INSERT INTO conversation_members (conversation_id, user_id, role) VALUES (12, 8, 'MEMBER')
    ON CONFLICT (conversation_id, user_id) DO NOTHING;                                -- 0 dòng (baodq đã ở trong nhóm)

-- thêm / xoá thành viên thì đổi khoá nhóm (GroupDao.bumpKeyVersion)
UPDATE conversations SET key_version = key_version + 1 WHERE id = 12;               -- key_version 0 -> 1

-- còn bao nhiêu admin (GroupDao.countAdmins)
SELECT COUNT(*) FROM conversation_members WHERE conversation_id = 12 AND role = 'ADMIN';   -- 2

-- đổi tên (GroupDao.updateName); id chat riêng thì 0 dòng
UPDATE conversations SET name = 'Lớp 24CTT3 (mới)' WHERE id = 12 AND type = 'GROUP';      -- 1 dòng

-- gán / bỏ admin (GroupDao.updateRole)
UPDATE conversation_members SET role = 'ADMIN' WHERE conversation_id = 12 AND user_id = 3;  -- 1 dòng

-- xoá thành viên (GroupDao.deleteMember)
DELETE FROM conversation_members WHERE conversation_id = 12 AND user_id = 8;         -- 1 dòng

-- người cuối cùng rời nhóm thì xoá nhóm (GroupDao.deleteGroup); thành viên, tin nhắn xoá theo (CASCADE)
DELETE FROM conversations WHERE id = 16 AND type = 'GROUP';                          -- 1 dòng
ROLLBACK;
```

## Quy tắc ở GroupService

| Thao tác | Ai được làm | Kiểm tra | `key_version` | Đẩy sự kiện |
| --- | --- | --- | --- | --- |
| `createGroup(name, memberIds)` | mọi người | tên 1–100 ký tự; ít nhất 1 người khác mình; là bạn bè, không bị khoá, không chặn nhau | giữ 0 | `GROUP_CHANGED` cho thành viên |
| `renameGroup(groupId, name)` | admin nhóm | tên 1–100 ký tự | không đổi | `GROUP_CHANGED` |
| `addMembers(groupId, userIds)` | admin nhóm | như tạo nhóm; người đã ở trong nhóm bỏ qua, không còn ai mới thì báo lỗi | +1 | `GROUP_CHANGED` |
| `removeMember(groupId, userId)` | admin nhóm | người đó còn trong nhóm; xoá chính mình = rời nhóm | +1 | `GROUP_REMOVED` cho người bị xoá, `GROUP_CHANGED` cho người còn lại |
| `setAdmin(groupId, userId, admin)` | admin nhóm | không bỏ quyền admin cuối cùng | không đổi | `GROUP_CHANGED` |
| `leaveGroup(groupId)` | thành viên | admin cuối rời thì chuyển quyền cho người vào nhóm sớm nhất; người cuối rời thì xoá nhóm | +1 | `GROUP_CHANGED` |
| `listMyGroups()` | mọi người | | | |
| `listMembers(groupId, adminsOnly)` | admin hệ thống, hoặc thành viên nhóm | | | |

Sự kiện đẩy chỉ gửi cho người đang online và không gửi cho người vừa thao tác (người đó đã có kết quả trả về). Payload là id nhóm (`Integer`); ứng dụng gọi lại `listMyGroups()` / `listMembers(...)` để vẽ lại.
