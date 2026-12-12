# Điểm nổi bật

> **Bản nháp (issue #75).** Phần của Khang đã viết; phần của Tài và Nhân đang để các ý lấy từ README và mô tả PR, **chờ Tài và Nhân gửi 3–5 ý của mình (trước 12:00 Thứ Hai 14/12)** để thay vào.

## 1. Mô hình máy khách – máy chủ qua TCP socket tự viết
- Máy chủ Spring Boot (`chat-server.jar`) giữ CSDL; hai ứng dụng chỉ biết địa chỉ máy chủ, không giữ mật khẩu CSDL.
- Giao thức tự viết trên TCP socket thuần (không dùng WebSocket hay thư viện RPC): gói `Request` / `Response` / `PushEvent`. Phía nhận chỉ chấp nhận các lớp của dự án và một số kiểu cơ bản của JDK (`Wire`), chặn kiểu tấn công gửi đối tượng lạ.
- Online tính theo kết nối socket: tắt ứng dụng hay mất mạng là thành offline ngay.

## 2. Kiểm tra quyền ở máy chủ
- Máy chủ nhớ ai đang đăng nhập trên từng kết nối và tự kiểm tra quyền; người dùng thường gọi hàm của admin bị từ chối dù có sửa ứng dụng.
- Mật khẩu băm không bao giờ gửi xuống ứng dụng.
- Quy tắc của đề nằm ở tầng service (máy chủ), không ở màn hình: chỉ admin nhóm được xoá thành viên, người đã chặn mình không hiện trong Tìm người...

## 3. Tin nhắn thời gian thực
- Tin mới, lời mời kết bạn, thay đổi nhóm được máy chủ **đẩy xuống** ứng dụng của người đang online (`PushEvent`), ứng dụng không phải hỏi lại liên tục.
- Tìm tin nhắn không phân biệt dấu tiếng Việt (`unaccent` của PostgreSQL), nhảy tới đúng tin và tô từ khoá; chọn nhiều tin để xoá một lần.

## 4. Nhóm chat mã hoá đầu cuối
- Mỗi người dùng có cặp khoá RSA-2048 tạo trên máy mình; **khoá bí mật không bao giờ rời máy** (lưu ở thư mục người dùng, không lưu trong CSDL).
- Mỗi nhóm mã hoá có một khoá AES-256; máy chủ tạo khoá, bọc ngay bằng khoá công khai RSA-OAEP của từng thành viên rồi bỏ, không lưu khoá gốc. Tin nhắn mã hoá bằng AES-GCM ngay trên máy người gửi; CSDL chỉ lưu bản mã.
- Thêm hoặc xoá thành viên thì nhóm **đổi khoá mới**: người đã rời nhóm không đọc được tin gửi sau đó.
- Gợi ý / Chỉnh câu bằng LLM tự tắt trong nhóm mã hoá để không lộ bản rõ.

## 5. Gợi ý và chỉnh câu bằng LLM
- **Gợi ý:** máy chủ đọc 20 tin gần nhất của cuộc chat, nhờ Gemini đề xuất 3 câu trả lời cùng ngôn ngữ và giọng điệu. **Chỉnh câu:** viết lại câu nháp cho đúng chính tả, có dấu, lịch sự hơn.
- Gọi API theo chuẩn OpenAI Chat Completions bằng `HttpClient` có sẵn của Java, không thêm thư viện; đổi `llm.url` và `llm.model` là chuyển sang nhà cung cấp khác mà không sửa code.
- Khoá API chỉ nằm ở máy chủ. Lỗi khoá, hết lượt miễn phí (429), mạng chậm (quá 20 giây) đều báo rõ, ứng dụng không bị treo.

## 6. Email và quản trị
- Gửi email bằng SMTP tự cài trên socket (STARTTLS / SSL, AUTH LOGIN), không thêm thư viện; dùng cho **Quên mật khẩu** và admin **Cấp lại mật khẩu**.
- Gửi thư thất bại thì mật khẩu cũ được khôi phục; email mẫu (`...@example.com`) bị chặn trước khi đổi mật khẩu, tránh khoá nhầm người dùng ra ngoài.
- Thống kê cho admin viết bằng SQL trên PostgreSQL (đếm bạn của bạn, số lần mở ứng dụng, số người / nhóm đã chat theo khoảng thời gian), biểu đồ theo tháng bằng JFreeChart.
