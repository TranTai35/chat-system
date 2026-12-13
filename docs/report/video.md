# Video demo

**Link YouTube:** _(chưa có, Nhân điền sau khi đăng)_

- Quay trên `main` đã ngừng sửa code (sau 12:00 T2 14/12), máy chủ `mode=remote`, dữ liệu mẫu mới chạy lại từ `script/`.
- Đăng chế độ Không công khai (Unlisted) cũng được; nhờ một bạn mở thử link bằng máy khác trước khi nộp.
- Độ dài dự kiến khoảng 16 phút. Mỗi đoạn có chữ ghi số mục đang demo (vd "Người dùng 5 – Danh sách bạn bè").

## Chuẩn bị trước khi quay

1. PostgreSQL: chạy lại `create_db.sql` rồi `sample_data.sql` để về dữ liệu mẫu ban đầu.
2. `release\config.local.properties`: 5 dòng `smtp.*` (Tài gửi riêng), khoá Gemini (Khang gửi riêng). **Không commit file này.**
3. Mở `chat-server.jar` (để cửa sổ máy chủ thấy được), 2 cửa sổ `chat-user.jar` đặt cạnh nhau, 1 cửa sổ `chat-admin.jar`.
4. Tài khoản: A = `nhanntt`, B = `taitp`, C = `khangndh` (mật khẩu `123456`), admin = `admin` / `admin123`, và 1 tài khoản mới đăng ký bằng email thật ở mục 1.
5. Mở sẵn hộp thư của email thật và pgAdmin (hoặc `psql`) để cho thấy `content` của nhóm mã hoá là bản mã.
6. Tắt thông báo máy tính, phóng to chữ nếu cần.

Tin mẫu trong 2 nhóm mã hoá có sẵn không giải mã được trên máy quay (khoá bí mật không nằm trong dữ liệu mẫu), nên demo mã hoá bằng **nhóm mới tạo lúc quay**.

## Kịch bản

| Thời gian | Mục | Thao tác |
| --- | --- | --- |
| 0:00 | Mở đầu | Giới thiệu nhóm, 3 phần mềm (máy chủ, người dùng, admin); cửa sổ máy chủ đang chạy |
| 0:30 | Người dùng 1 | Đăng ký tài khoản mới bằng email thật |
| 1:00 | Người dùng 2 | Cập nhật thông tin tài khoản; đổi mật khẩu |
| 1:40 | Người dùng 3 | Quên mật khẩu: nhập email, mở hộp thư thấy thư mật khẩu mới, đăng nhập bằng mật khẩu đó |
| 2:30 | Người dùng 4 | Cửa sổ 1 đăng nhập A, cửa sổ 2 đăng nhập B |
| 2:50 | Người dùng 5 | Danh sách bạn bè của A: lọc theo tên, theo online/offline; huỷ kết bạn; chặn (người bị chặn gửi lời mời lại thì bị từ chối) |
| 3:50 | Người dùng 8 | Tìm người theo tên đăng nhập hoặc tên; gửi lời mời kết bạn; người đã chặn mình không hiện; chat và tạo nhóm từ kết quả |
| 4:50 | Người dùng 6 | Ở cửa sổ người nhận: lời mời mới hiện ngay; lọc theo tên; đồng ý một lời mời, từ chối một lời mời |
| 5:30 | Người dùng 7 | Bạn bè đang online: lọc theo tên; nút chat, tạo nhóm, chặn |
| 6:10 | Người dùng 10 | Chat A ↔ B thời gian thực (2 cửa sổ cạnh nhau, tin hiện ngay, số tin chưa đọc); B đăng xuất, A gửi tin, B đăng nhập lại thấy tin chưa đọc |
| 7:10 | Người dùng 10 | Xem lịch sử (tin chia theo ngày); xoá 1 tin, chọn vài tin (Ctrl+click) để xoá; xoá toàn bộ lịch sử phía mình (bên kia vẫn còn) |
| 8:00 | Người dùng 10 | Tìm chuỗi trong chat với 1 người (gõ không dấu, ↑ ↓ nhảy giữa các kết quả); màn Tìm trong tin nhắn tìm trong mọi cuộc chat, bấm kết quả nhảy tới đúng tin |
| 8:50 | Người dùng 10 | Gợi ý trả lời và Chỉnh câu bằng LLM |
| 9:30 | Người dùng 11 | Tạo nhóm (chọn ít nhất 1 thành viên); đổi tên; thêm thành viên; gán admin nhóm; xoá thành viên bằng "Xoá khỏi nhóm" (ở cửa sổ thành viên thường nút này bị mờ); chat trong nhóm |
| 10:40 | Người dùng 11 | Tạo nhóm tick Mã hoá; nhắn qua lại đọc được; mở CSDL cho thấy `messages.content` là bản mã và `iv` có giá trị; Gợi ý / Chỉnh câu bị tắt trong nhóm mã hoá |
| 11:30 | Người dùng 9 | Báo cáo spam một người |
| 11:50 | Admin 1 | Quản lý người dùng: lọc theo tên, tên đăng nhập, trạng thái; sắp xếp theo tên, ngày tạo; thêm, sửa, xoá; khoá và mở khoá (người bị khoá không đăng nhập được); cập nhật mật khẩu; xem lịch sử đăng nhập (có địa chỉ IP); xem danh sách bạn bè |
| 13:00 | Admin 2 | Danh sách đăng nhập theo thời gian (có lượt đăng nhập vừa rồi) |
| 13:20 | Admin 3 | Danh sách nhóm chat: sắp xếp theo tên, thời gian tạo; lọc theo tên; xem thành viên; xem admin nhóm (có nhóm vừa tạo) |
| 13:50 | Admin 4 | Báo cáo spam: sắp xếp theo thời gian, tên đăng nhập; lọc theo thời gian, tên đăng nhập; khoá tài khoản bị báo cáo (báo cáo vừa gửi ở mục 9) |
| 14:30 | Admin 5 | Người dùng đăng ký mới: chọn khoảng thời gian; sắp xếp và lọc theo tên (có tài khoản vừa đăng ký) |
| 14:50 | Admin 6 | Biểu đồ số người đăng ký mới theo năm (chọn 2025, rồi 2026) |
| 15:10 | Admin 7 | Người dùng và số bạn bè: sắp xếp; lọc theo tên; lọc số bạn bằng / nhỏ hơn / lớn hơn |
| 15:40 | Admin 8 | Người dùng hoạt động: chọn khoảng thời gian; số lần mở ứng dụng, số người đã chat, số nhóm đã chat; sắp xếp, lọc theo tên, lọc theo số lượng |
| 16:10 | Admin 9 | Biểu đồ số người hoạt động theo năm |
| 16:30 | Kết thúc | |

Thứ tự trên đi theo luồng tự nhiên (đăng ký → đăng nhập → bạn bè → chat → nhóm → admin), nên mục 8 đứng trước mục 6. Chữ trên video vẫn ghi đúng số mục theo đề.

## Kiểm tra sau khi đăng

- [ ] Link mở được ở máy khác, không cần đăng nhập.
- [ ] Đủ người dùng 1–11 và admin 1–9.
- [ ] Không lộ mật khẩu email, khoá Gemini hay `config.local.properties` trên màn hình.
- [ ] Đã điền link ở đầu file này.
