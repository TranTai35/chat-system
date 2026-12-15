# Hướng dẫn sử dụng – Hệ thống Chat

> Ảnh trong thư mục `anh/` chụp ngày 14/12/2026 từ `main` đã chốt code, ứng dụng thật chạy `mode=remote` với dữ liệu mẫu (`script/sample_data.sql`), thêm một tài khoản thử email và một nhóm mã hoá tạo mới.

## Mục lục
1. [Cài đặt và chạy](#1-cài-đặt-và-chạy)
2. [Ứng dụng người dùng](#2-ứng-dụng-người-dùng)
3. [Ứng dụng quản trị (admin)](#3-ứng-dụng-quản-trị-admin)

---

## 1. Cài đặt và chạy

Bản nộp gồm 3 file trong thư mục `release`: `chat-server.jar` (máy chủ), `chat-user.jar` (ứng dụng người dùng), `chat-admin.jar` (ứng dụng quản trị), cùng file `config.properties`.

**Cần cài:** Java 17 trở lên, PostgreSQL 14 trở lên (đã thử trên 14, 16, 17).

### 1.1. Tạo cơ sở dữ liệu
Mở PowerShell ở thư mục dự án, chạy lần lượt (nếu `psql` chưa nằm trong PATH thì dùng đường dẫn đầy đủ, ví dụ `C:\Program Files\PostgreSQL\17\bin\psql.exe`):
```
$env:PGCLIENTENCODING="UTF8"
psql -U postgres -c "CREATE DATABASE chat_system ENCODING 'UTF8'"
psql -U postgres -d chat_system -f script/create_db.sql
psql -U postgres -d chat_system -f script/sample_data.sql
```
`create_db.sql` tạo bảng, `sample_data.sql` thêm dữ liệu mẫu: 22 tài khoản (1 admin), bạn bè, lời mời, nhóm chat, tin nhắn, báo cáo spam.

### 1.2. Cấu hình
Gói nộp có sẵn file `release/config.properties`, đã điền:
- `mode=remote` và địa chỉ máy chủ `localhost:9000`;
- 5 dòng `smtp.*` (Gmail của nhóm, dùng cho Quên mật khẩu và Cấp lại mật khẩu);
- `llm.api.key`, `llm.model` (khoá Gemini của nhóm, dùng cho Gợi ý và Chỉnh câu).

**Chỉ cần điền một dòng:** mở `release/config.properties` bằng Notepad, tìm dòng `db.password=` và ghi mật khẩu tài khoản `postgres` trên máy chấm bài, ví dụ `db.password=mat_khau_postgres_cua_thay`, rồi lưu lại. Nếu PostgreSQL không dùng tài khoản `postgres` hay cổng `5432` thì sửa thêm `db.user`, `db.port`.

| Khoá | Ý nghĩa |
| --- | --- |
| `mode=remote` | ứng dụng gọi máy chủ qua socket (cách chạy bản nộp) |
| `server.host`, `server.port` | địa chỉ máy chủ, mặc định `localhost:9000` |
| `db.host`, `db.port`, `db.name`, `db.user`, `db.password` | kết nối PostgreSQL (chỉ máy chủ đọc) |
| `smtp.host`, `smtp.port`, `smtp.user`, `smtp.password`, `smtp.from` | Gmail gửi mật khẩu mới (đã điền sẵn trong gói nộp) |
| `llm.api.key`, `llm.model` | khoá Gemini cho Gợi ý / Chỉnh câu (đã điền sẵn trong gói nộp) |

Nếu xoá trống phần `smtp.*` hoặc `llm.*` thì các chức năng đó chỉ báo "chưa cấu hình", các chức năng khác vẫn chạy.

### 1.3. Chạy
Mở 3 cửa sổ PowerShell, **đều đứng trong thư mục `release`** (ứng dụng đọc `config.properties` ở thư mục đang đứng):
```
cd release
java -jar chat-server.jar     # bật trước và giữ mở
java -jar chat-user.jar       # mở bao nhiêu cửa sổ người dùng cũng được
java -jar chat-admin.jar
```

**Tài khoản mẫu:** `admin` / `admin123` (quản trị); người dùng `taitp`, `khangndh`, `nhanntt`, `lanpt`... mật khẩu `123456`.

> **Lưu ý về email:** tài khoản mẫu dùng email giả `...@example.com`. Chỉ thử **Quên mật khẩu** và **Cấp lại mật khẩu** với tài khoản đăng ký bằng email thật. Với email mẫu, ứng dụng báo lỗi và giữ nguyên mật khẩu cũ.

---

## 2. Ứng dụng người dùng

### 2.1. Đăng ký
![Đăng ký](anh/u01-dang-ky.png)
Ở màn đăng nhập bấm **Đăng ký**, điền tên đăng nhập, mật khẩu (2 lần), họ tên, địa chỉ, ngày sinh, giới tính, email rồi bấm **Đăng ký**. Tên đăng nhập và email không được trùng với tài khoản khác.

### 2.2. Đăng nhập
![Đăng nhập](anh/u02-dang-nhap.png)
Nhập tên đăng nhập và mật khẩu rồi bấm **Đăng nhập**. Tài khoản bị admin khoá thì không đăng nhập được.

### 2.3. Quên mật khẩu
![Quên mật khẩu](anh/u03-quen-mat-khau.png)
Bấm **Quên mật khẩu**, nhập tên đăng nhập hoặc email rồi bấm **Gửi mật khẩu mới**. Mật khẩu mới được gửi tới email của tài khoản; mỗi tài khoản chỉ xin được 1 lần mỗi phút.

### 2.4. Thông tin tài khoản
![Thông tin tài khoản](anh/u04-thong-tin-tai-khoan.png)
Chọn **Tài khoản** ở góc dưới menu, sửa họ tên, địa chỉ, ngày sinh, giới tính, email rồi bấm **Lưu**.

### 2.5. Đổi mật khẩu
![Đổi mật khẩu](anh/u05-doi-mat-khau.png)
Chọn **Đổi mật khẩu**, nhập mật khẩu hiện tại, mật khẩu mới (tối thiểu 6 ký tự) và nhập lại, bấm **Lưu**.

### 2.6. Tìm người và kết bạn
![Tìm người](anh/u06-tim-nguoi.png)
Chọn **Tìm người**, gõ tên đăng nhập hoặc họ tên (không cần dấu) rồi bấm **Tìm**. Chọn một người để **+ Kết bạn**, **Nhắn tin**, **Chặn**, **Báo cáo spam** hoặc **+ Tạo nhóm** với người đó.

### 2.7. Lời mời kết bạn
![Lời mời kết bạn](anh/u07-loi-moi-ket-ban.png)
Chọn **Lời mời kết bạn** để xem lời mời gửi đến mình, bấm **Đồng ý** hoặc **Từ chối**.

### 2.8. Bạn bè và bạn bè đang online
![Bạn bè](anh/u08-ban-be.png)
**Bạn bè** liệt kê mọi bạn bè kèm trạng thái online; chọn một người để **Nhắn tin**, **Huỷ kết bạn** hoặc **Chặn**. **Bạn bè đang online** chỉ hiện người đang mở ứng dụng, danh sách tự cập nhật khi bạn bè vào hoặc thoát.

### 2.9. Chặn và bỏ chặn
![Đã chặn](anh/u09-da-chan.png)
Bấm **Chặn** ở các màn trên (hoặc menu ⋮ trong khung chat) để chặn một người: hai bên huỷ kết bạn và không nhắn tin cho nhau được. Màn **Đã chặn** liệt kê người mình đã chặn, chọn rồi bấm **Bỏ chặn**.

### 2.10. Chat riêng
![Chat riêng](anh/u10-chat-rieng.png)
Chọn **Tin nhắn**, bấm một cuộc trò chuyện ở cột giữa rồi gõ tin và bấm **Gửi** (hoặc Enter). Tin mới của người khác hiện ngay nhờ máy chủ đẩy xuống, không cần tải lại.

### 2.11. Tạo nhóm và nhóm mã hoá
![Tạo nhóm](anh/u11-tao-nhom.png)
Bấm **+ Tạo nhóm**, đặt tên nhóm, tích các bạn muốn thêm rồi bấm **Tạo nhóm**. Tích **Mã hoá đầu cuối** thì tin trong nhóm được mã hoá ngay trên máy người gửi, máy chủ chỉ lưu bản mã; không tắt được sau khi tạo.

![Nhóm mã hoá](anh/u12-nhom-ma-hoa.png)
Nhóm mã hoá có biểu tượng ổ khoá. Gợi ý và Chỉnh câu bị tắt trong nhóm này vì không gửi nội dung lên máy chủ.

### 2.12. Quản lý nhóm
![Quản lý nhóm](anh/u13-quan-ly-nhom.png)
Trong khung chat nhóm, bấm ⋮ → **Quản lý nhóm**. Admin của nhóm được **Đổi tên**, **+ Thêm thành viên**, **Xoá khỏi nhóm**, **Gán / bỏ admin**; mọi thành viên đều **Rời nhóm** được.

### 2.13. Tìm tin nhắn
![Tìm trong cuộc chat](anh/u14-tim-trong-cuoc-chat.png)
Bấm biểu tượng kính lúp trong khung chat để tìm trong cuộc chat đang mở (không cần dấu); từ khoá được tô vàng, dùng ↑ ↓ để chuyển giữa các kết quả.

![Tìm trong tin nhắn](anh/u15-tim-trong-tin-nhan.png)
Màn **Tìm trong tin nhắn** tìm trong mọi cuộc chat (không cần dấu); bấm **Mở đoạn chat** để nhảy tới đúng tin. Nhóm mã hoá không tìm ở đây được.

### 2.14. Xoá tin và xoá lịch sử
![Xoá nhiều tin](anh/u16-xoa-nhieu-tin.png)
Giữ **Ctrl** và bấm vào từng tin để chọn nhiều tin, rồi bấm **Xoá n tin** (**Bỏ chọn** hoặc **Esc** để huỷ). Tin chỉ bị xoá ở phía mình. Menu ⋮ → **Xoá toàn bộ lịch sử** xoá cả cuộc chat ở phía mình, người khác vẫn thấy.

### 2.15. Gợi ý và chỉnh câu bằng LLM
![Gợi ý](anh/u17-goi-y.png)
Bấm **Gợi ý**: máy chủ đọc các tin gần đây và nhờ Gemini đề xuất 3 câu trả lời; bấm một câu để điền vào ô nhập.

![Câu nháp](anh/u18a-cau-nhap.png)
![Chỉnh câu](anh/u18-chinh-cau.png)
Gõ câu nháp (ảnh trên) rồi bấm **Chỉnh câu**: câu được viết lại đúng chính tả, có dấu và thay vào ô nhập (ảnh dưới) để sửa tiếp trước khi gửi.

### 2.16. Báo cáo spam
![Báo cáo spam](anh/u19-bao-cao-spam.png)
Trong chat riêng bấm ⋮ → **Báo cáo spam** (hoặc nút **Báo cáo spam** ở Tìm người), ghi lý do rồi bấm **Báo cáo**. Báo cáo hiện ở màn Báo cáo spam của admin.

### 2.17. Đăng xuất
![Đăng xuất](anh/u20-dang-xuat.png)
Chọn **Đăng xuất** ở góc dưới menu. Đóng cửa sổ cũng được tính là đăng xuất, bạn bè thấy mình offline ngay.

---

## 3. Ứng dụng quản trị (admin)

### 3.1. Đăng nhập admin
![Đăng nhập admin](anh/a00-dang-nhap-admin.png)
Đăng nhập bằng tài khoản quản trị (`admin` / `admin123`). Tài khoản người dùng thường không vào được ứng dụng này.

### 3.2. Quản lý người dùng
![Quản lý người dùng](anh/a01-quan-ly-nguoi-dung.png)
Lọc theo tên, tên đăng nhập, trạng thái; sắp xếp theo tên hoặc ngày tạo. Chọn một dòng rồi dùng các nút **+ Thêm**, **Sửa**, **Xoá**, **Khoá / Mở khoá**, **Đổi mật khẩu**.

![Cấp lại mật khẩu](anh/a01b-cap-lai-mat-khau.png)
**Cấp lại mật khẩu** tạo mật khẩu ngẫu nhiên và gửi tới email của người dùng. Email mẫu `...@example.com` thì ứng dụng báo lỗi và giữ mật khẩu cũ.

![Lịch sử đăng nhập](anh/a01c-lich-su-dang-nhap.png)
**Lịch sử đăng nhập** liệt kê thời gian và IP các lần đăng nhập của người đó; **Bạn bè** liệt kê bạn bè của người đó.

### 3.3. Danh sách đăng nhập
![Danh sách đăng nhập](anh/a02-danh-sach-dang-nhap.png)
Mọi lượt đăng nhập, mới nhất lên đầu; lọc theo khoảng ngày và tên.

### 3.4. Nhóm chat
![Nhóm chat](anh/a03-nhom-chat.png)
Danh sách nhóm kèm số thành viên, số admin và nhóm có mã hoá hay không; lọc theo tên, sắp xếp theo tên hoặc ngày tạo. Chọn một nhóm rồi bấm **Xem thành viên** hoặc **Xem admin**.

### 3.5. Báo cáo spam
![Báo cáo spam](anh/a04-bao-cao-spam.png)
Lọc theo khoảng thời gian, tên đăng nhập, email; sắp xếp theo thời gian hoặc tên đăng nhập. Chọn một báo cáo rồi bấm **Khoá tài khoản** để khoá người bị báo cáo.

### 3.6. Người dùng mới và biểu đồ đăng ký
![Người dùng mới](anh/a05-nguoi-dung-moi.png)
Chọn khoảng thời gian rồi bấm **Xem** để liệt kê tài khoản đăng ký mới; lọc theo tên, email, sắp xếp theo tên hoặc ngày tạo.

![Biểu đồ đăng ký](anh/a06-bieu-do-dang-ky.png)
Chọn năm để xem số người đăng ký mới theo từng tháng.

### 3.7. Số lượng bạn bè
![Số lượng bạn bè](anh/a07-so-luong-ban-be.png)
Mỗi người dùng kèm số bạn trực tiếp và số bạn tính cả bạn của bạn; lọc theo tên và theo số bạn (=, <, >).

### 3.8. Người dùng hoạt động và biểu đồ hoạt động
![Người dùng hoạt động](anh/a08-nguoi-dung-hoat-dong.png)
Chọn khoảng thời gian rồi bấm **Xem**: mỗi người kèm số lần mở ứng dụng, số người đã chat riêng, số nhóm đã chat; lọc theo tên và số hoạt động (=, <, >).

![Biểu đồ hoạt động](anh/a09-bieu-do-hoat-dong.png)
Chọn năm để xem số người có mở ứng dụng theo từng tháng.

### 3.9. Đăng xuất
![Đăng xuất admin](anh/a10-dang-xuat.png)
Chọn **Đăng xuất** ở góc dưới menu để quay về màn đăng nhập admin.
