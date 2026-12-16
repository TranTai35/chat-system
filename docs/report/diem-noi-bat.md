# Điểm nổi bật

## 1. Mô hình máy khách – máy chủ qua TCP socket tự viết
- Máy chủ Spring Boot (`chat-server.jar`) giữ CSDL; hai ứng dụng chỉ biết địa chỉ máy chủ, không giữ mật khẩu CSDL.
- Giao thức tự viết trên TCP socket thuần (không dùng WebSocket hay thư viện RPC): gói `Request` / `Response` / `PushEvent`.
- **Chống gửi dữ liệu nguy hiểm qua socket:** bộ lọc chỉ cho phép đọc các lớp thuộc gói `com.chatsystem` và một số kiểu cơ bản của JDK; mật khẩu băm không bao giờ được gửi xuống ứng dụng.

## 2. Kiểm tra quyền ở máy chủ
- Mỗi yêu cầu qua socket đều qua `ServiceServer.authorize`: chức năng admin chỉ admin gọi được; đổi mật khẩu, đăng xuất, sửa thông tin chỉ làm được cho chính mình. Người dùng thường không thể gọi thẳng service để lấy quyền admin hay sửa tài khoản người khác.
- Quy tắc của đề nằm ở tầng service trên máy chủ, không ở màn hình: chỉ admin nhóm được xoá thành viên, chỉ thêm được người đã là bạn vào nhóm, người đã chặn mình không hiện trong Tìm người.
- **Lịch sử đăng nhập có IP thật:** IP lấy từ chính kết nối socket ở máy chủ (không do ứng dụng tự khai), ghi vào CSDL mỗi lần đăng nhập và hiện ở màn admin.
- Admin khoá tài khoản đang online thì người đó bị đẩy ra ngay.

## 3. Tin nhắn thời gian thực và cơ sở dữ liệu
- Tin mới, lời mời kết bạn, thay đổi nhóm được máy chủ **đẩy xuống** ứng dụng của người đang online (`PushEvent`), ứng dụng không phải hỏi lại liên tục. Online tính theo kết nối socket: tắt ứng dụng hay mất mạng là thành offline ngay; một tài khoản mở nhiều cửa sổ thì chỉ offline khi cửa sổ cuối cùng đóng.
- Tìm tin nhắn không phân biệt dấu tiếng Việt (`unaccent` của PostgreSQL) trong một cuộc chat hoặc mọi cuộc chat, nhảy tới đúng tin và tô từ khoá; Ctrl + bấm để chọn và xoá nhiều tin một lần; xoá tin và xoá lịch sử chỉ ẩn ở phía mình, người khác vẫn thấy.
- Chặn một người thì huỷ kết bạn và lời mời hai chiều trong một transaction; người bị chặn không tìm thấy, không nhắn được cho người chặn.
- CSDL PostgreSQL giữ nguyên lược đồ Phiên bản 1 (chỉ thêm `users.last_seen`); script tạo CSDL và dữ liệu mẫu chạy được trên PostgreSQL 14 trở lên, dữ liệu mẫu đủ để thấy số liệu ở mọi màn thống kê và cả hai biểu đồ.

## 4. Nhóm chat mã hoá đầu cuối
- Mỗi người dùng có cặp khoá RSA-2048 tạo trên máy mình; **khoá bí mật không bao giờ rời máy** (lưu ở thư mục người dùng, không lưu trong CSDL).
- Mỗi nhóm mã hoá có một khoá AES-256; máy chủ tạo khoá, bọc ngay bằng khoá công khai RSA-OAEP của từng thành viên rồi bỏ, không lưu khoá gốc. Tin nhắn mã hoá bằng AES-GCM ngay trên máy người gửi; CSDL chỉ lưu bản mã.
- Thêm hoặc xoá thành viên thì nhóm **đổi khoá mới**: người đã rời nhóm không đọc được tin gửi sau đó.
- Gợi ý / Chỉnh câu bằng LLM tự tắt trong nhóm mã hoá để không lộ bản rõ.

## 5. Gợi ý và chỉnh câu bằng LLM
- **Gợi ý:** máy chủ đọc 20 tin gần nhất của cuộc chat, nhờ Gemini đề xuất 3 câu trả lời cùng ngôn ngữ và giọng điệu. **Chỉnh câu:** viết lại câu nháp cho đúng chính tả, có dấu, lịch sự hơn.
- Gọi API theo chuẩn OpenAI Chat Completions bằng `HttpClient` có sẵn của Java, không thêm thư viện; đổi `llm.url` và `llm.model` là chuyển sang nhà cung cấp khác mà không sửa code.
- Khoá API chỉ nằm ở máy chủ. Lỗi khoá, hết lượt miễn phí (429), mạng chậm (quá 20 giây) đều báo rõ, ứng dụng không bị treo.

## 6. Email và quản trị người dùng
- **Quên mật khẩu và cấp lại mật khẩu qua Gmail thật:** mật khẩu mới tạo ngẫu nhiên, gửi về email của tài khoản. Phần gửi thư tự viết trên socket (SMTP có STARTTLS / SSL, AUTH LOGIN, tiếng Việt UTF-8), không dùng thư viện ngoài.
- Gửi thư lỗi thì mật khẩu cũ được khôi phục; email mẫu (`...@example.com`) bị chặn trước khi đổi mật khẩu; bấm lại trong 60 giây không gửi thêm thư; tài khoản bị khoá, tài khoản admin hay tên không tồn tại thì bỏ qua mà không báo gì để người lạ không dò được tài khoản.
- **Quản lý người dùng đầy đủ cho admin:** thêm, sửa, xoá, khoá / mở khoá, đặt và cấp lại mật khẩu, xem bạn bè và lịch sử đăng nhập; lọc và sắp xếp theo tên, ngày tạo, trạng thái, email; không thao tác được trên tài khoản admin.
- Thống kê cho admin viết bằng SQL trên PostgreSQL (số bạn gồm cả bạn của bạn, số lần mở ứng dụng, số người / nhóm đã chat theo khoảng thời gian), biểu đồ theo tháng bằng JFreeChart.
