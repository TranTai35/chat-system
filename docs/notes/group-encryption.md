# Mã hoá nhóm đầu cuối (issue #67)

Phụ trách: Khang. Đọc kèm mục "Mã hoá nhóm" trong [`docs/erd/README.md`](../erd/README.md).

## Thiết kế

| Thành phần | Thuật toán | Lưu ở đâu |
| --- | --- | --- |
| Cặp khoá của mỗi người dùng | RSA 2048 | Khoá công khai: `users.public_key` (Base64 X.509). Khoá bí mật: **chỉ ở máy người dùng**, file `~/.chatsystem/keys/<tên đăng nhập>.key` (đổi thư mục bằng `crypto.key.dir`) |
| Khoá nhóm (mỗi phiên bản 1 khoá) | AES 256 | `group_keys`: khoá AES bọc bằng RSA-OAEP (SHA-256) cho từng thành viên, theo `key_version` |
| Tin nhắn | AES-GCM, IV 12 byte ngẫu nhiên, AAD = `group:<id nhóm>:v<phiên bản>` | `messages.content` = bản mã Base64, `messages.iv`, `messages.key_version` |

- **Đổi khoá** (`GroupKeyService.rotateKey`): khi tạo nhóm mã hoá, thêm thành viên, xoá thành viên, rời nhóm. Chạy ngay trong transaction của `GroupService` (đã khoá dòng nhóm), tạo khoá AES mới, bọc cho từng thành viên **hiện tại** rồi bỏ khoá gốc. Người vừa bị xoá không có khoá mới, các khoá cũ của họ cũng bị xoá theo (khoá ngoại `group_keys` -> `conversation_members`, CASCADE).
- **Gửi tin** (`ChatService.sendEncrypted`): máy chủ khoá chia sẻ dòng nhóm (`FOR SHARE`) rồi kiểm tra `key_version` phải là phiên bản mới nhất và người gửi có khoá đó. Nhóm đang đổi khoá thì tin chờ đổi xong, nên không có tin nào dùng khoá cũ sau khi đã xoá thành viên. `sendText` vẫn từ chối nhóm mã hoá: máy chủ không bao giờ lưu bản rõ.
- **Thành viên chưa có khoá công khai** (chưa đăng nhập từ khi có chức năng này, hoặc khoá giả trong `sample_data.sql`) thì chưa nhận khoá. Khi người đó đăng nhập, `GroupCrypto.ensureKeyPair` lưu khoá công khai, máy chủ đổi khoá các nhóm mã hoá của họ (`GroupKeyService.rekeyGroupsOf`), từ đó họ đọc được tin mới.

## Hàm cho Tài và Nhân

Tất cả nằm ở `com.chatsystem.common.crypto.GroupCrypto` (chạy ở máy người dùng). Hàm có gọi máy chủ nên chạy trong `Async.run`.

| Ai | Chỗ gọi | Hàm |
| --- | --- | --- |
| Tài | Sau khi đăng nhập / đăng ký thành công (`LoginFrame`, `RegisterFrame`), sau `Session.start(user)` | `GroupCrypto.ensureKeyPair(user.getUsername())`: chưa có khoá thì tạo, trả về khoá công khai. Gọi lại nhiều lần không sao |
| Tài | Đăng xuất | `GroupCrypto.clear()` (đổi tài khoản thì tự xoá, gọi thêm cho chắc) |
| Nhân | Ô nhập của khung chat, khi cuộc chat là nhóm mã hoá (`Conversation.isEncrypted()`) | `GroupCrypto.sendEncrypted(conversationId, text)` thay cho `Services.chat().sendText(...)`. Trả về `Message` (content là bản mã) |
| Nhân | Mọi chỗ hiện nội dung tin (bong bóng chat, tìm trong cuộc chat) | `GroupCrypto.textOf(message)`: tin thường trả về nguyên văn, tin mã hoá thì giải mã, không giải mã được thì trả về `GroupCrypto.UNREADABLE` |
| Nhân | Nhận `GROUP_REMOVED` | `GroupCrypto.forget(groupId)` (tuỳ chọn) |
| Nhân | Nút "Chỉnh câu" | `Services.llm().polishDraft(messageField.getText())` -> đặt lại ô nhập |
| Nhân | Dialog Tạo nhóm | Đã có ô "Mã hoá đầu cuối" (`CreateGroupDialog.getEncryptedBox()`), gọi `GroupService.createGroup(name, ids, encrypted)` |

Ghi chú cho khung chat:
- Bỏ chặn ô nhập của nhóm mã hoá (`ChatPanel`, chỗ `canSend = !(c.isGroup() && c.isEncrypted())`).
- Dòng tin cuối ở danh sách hội thoại (`ConversationSummary.isLastEncrypted()`) không có IV nên vẫn hiện "[Tin nhắn đã mã hoá]".
- Tìm kiếm trên máy chủ bỏ qua nhóm mã hoá (đúng thiết kế). Tìm trong 1 nhóm mã hoá: lọc trên `textOf` của các tin đã tải.
- Gợi ý (`suggestReplies`) bỏ qua tin mã hoá vì máy chủ không đọc được.

## Không cần sửa `ServiceServer.authorize`

`UserService.savePublicKey(publicKey)`, `ChatService.loadGroupKeys(id)`, `ChatService.sendEncrypted(...)` và `LlmService.polishDraft(draft)` đều không nhận id người dùng: luôn làm cho người đang đăng nhập trên kết nối, và tự kiểm tra là thành viên nhóm.

## Giới hạn (ghi vào báo cáo)

- Khoá bí mật chỉ ở 1 máy. Đăng nhập máy khác thì tạo cặp khoá mới: đọc được tin mới, không đọc lại tin mã hoá cũ (giống Facebook khi mất mã PIN). Cột `users.private_key_enc` chưa dùng.
- Người mới vào nhóm (hoặc được thêm lại) không đọc được tin gửi trước khi vào.
- Khoá AES được tạo ở máy chủ rồi bọc cho từng thành viên, không lưu khoá gốc. Đây là mức tối thiểu của issue (một khoá mỗi nhóm, đổi khoá khi đổi thành viên); mã hoá đầu cuối "thật" sẽ tạo khoá nhóm ở máy của admin nhóm.

## Đã kiểm tra (PostgreSQL 16, dữ liệu mẫu)

- `mode=local`, 3 tài khoản `taitp`, `khangndh`, `nhanntt`: 29/29 ca (tạo nhóm, CSDL không có bản rõ, thành viên giải mã đúng, người bị xoá không đọc được tin mới, người chưa có khoá được cấp khoá khi đăng nhập, gửi bằng khoá cũ bị từ chối, sửa 1 ký tự bản mã thì không giải mã được, nhóm thường không có khoá).
- `mode=remote`, máy chủ `ChatServerApp` + 4 tiến trình ứng dụng riêng (`taitp`, `nhanntt`, `lanpt`): gửi / đọc qua socket; `taitp` giữ khoá cũ trong bộ nhớ, sau khi nhóm đổi khoá vẫn gửi được (tự tải khoá mới); `lanpt` bị xoá thì không tải được tin lẫn khoá.
