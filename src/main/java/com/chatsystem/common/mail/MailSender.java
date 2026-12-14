package com.chatsystem.common.mail;

import com.chatsystem.common.config.AppConfig;
import com.chatsystem.service.ServiceException;

import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Gửi email qua SMTP (Gmail hoặc máy chủ khác), tự cài bằng socket nên không cần thêm thư viện.
 * Chạy ở máy chủ, đọc cấu hình {@code smtp.*} trong {@code config.properties} / {@code config.local.properties}:
 * <pre>
 * smtp.host, smtp.port (587 = STARTTLS, 465 = SSL ngay từ đầu), smtp.user, smtp.password, smtp.from
 * smtp.tls=true   # đặt false chỉ để thử với máy chủ SMTP giả trên máy
 * </pre>
 * Chưa điền {@code smtp.host}, {@code smtp.user} hoặc {@code smtp.password} thì {@link #send} ném
 * {@link ServiceException} nói rõ chưa cấu hình, không làm treo ứng dụng.
 */
public final class MailSender {

    private static final int TIMEOUT_MS = 15_000;

    private MailSender() {
    }

    /** Có đủ cấu hình để gửi không (dùng để báo sớm cho người dùng). */
    public static boolean isConfigured() {
        return !AppConfig.get("smtp.host", "").isBlank()
                && (!AppConfig.get("smtp.user", "").isBlank() || !tlsEnabled());
    }

    /**
     * Gửi một email văn bản thuần (UTF-8) tới {@code to}.
     *
     * @throws ServiceException chưa cấu hình SMTP, hoặc không gửi được (sai mật khẩu, mất mạng...)
     */
    public static void send(String to, String subject, String body) {
        if (!isConfigured()) {
            throw new ServiceException("Máy chủ chưa cấu hình email gửi đi (smtp.host, smtp.user, smtp.password).");
        }
        if (to == null || to.isBlank() || to.contains("\r") || to.contains("\n") || to.contains(">")) {
            throw new ServiceException("Địa chỉ email người nhận không hợp lệ.");
        }
        checkDeliverable(to.trim());
        String host = AppConfig.get("smtp.host").trim();
        int port = AppConfig.getInt("smtp.port", 587);
        String user = AppConfig.get("smtp.user", "").trim();
        String password = AppConfig.get("smtp.password", "");
        String from = AppConfig.get("smtp.from", "").trim();
        if (from.isEmpty()) {
            from = user;
        }
        try {
            deliver(host, port, user, password, from, to.trim(), subject, body);
        } catch (IOException e) {
            throw new ServiceException("Không gửi được email: " + e.getMessage(), e);
        }
    }

    /** Tên miền dành riêng cho ví dụ / thử nghiệm (RFC 2606, RFC 6761): không bao giờ nhận được thư. */
    private static final java.util.Set<String> RESERVED_DOMAINS = java.util.Set.of(
            "example.com", "example.net", "example.org", "localhost");
    private static final java.util.Set<String> RESERVED_TLDS = java.util.Set.of(
            "example", "test", "invalid", "localhost", "local");

    /**
     * Báo lỗi sớm khi email chắc chắn không nhận được thư: sai dạng hoặc tên miền ví dụ (dữ liệu mẫu dùng
     * {@code ...@example.com}). Gmail SMTP vẫn nhận các địa chỉ này rồi mới trả thư về sau, nên nếu không
     * kiểm tra ở đây thì ứng dụng báo "đã gửi", mật khẩu bị đổi mà người dùng không bao giờ nhận được thư.
     */
    static void checkDeliverable(String to) {
        int at = to.lastIndexOf('@');
        String domain = at > 0 ? to.substring(at + 1).toLowerCase(java.util.Locale.ROOT) : "";
        if (at <= 0 || domain.isEmpty() || !domain.contains(".") && !domain.equals("localhost")
                || to.indexOf(' ') >= 0) {
            throw new ServiceException("Email của tài khoản không hợp lệ, không gửi thư được.");
        }
        String tld = domain.substring(domain.lastIndexOf('.') + 1);
        if (RESERVED_DOMAINS.contains(domain) || RESERVED_TLDS.contains(tld)
                || RESERVED_DOMAINS.stream().anyMatch(d -> domain.endsWith("." + d))) {
            if (!tlsEnabled() && "localhost".equals(domain)) {
                return;   // thử với máy chủ SMTP giả trên máy
            }
            // Không ghi lại địa chỉ: màn Quên mật khẩu cũng gọi hàm này, người lạ không được thấy email.
            throw new ServiceException("Email của tài khoản là địa chỉ mẫu (ví dụ ...@example.com) nên không nhận "
                    + "được thư. Mật khẩu chưa bị đổi; hãy sửa email thành email thật rồi thử lại.");
        }
    }

    private static boolean tlsEnabled() {
        return !"false".equalsIgnoreCase(AppConfig.get("smtp.tls", "true").trim());
    }

    private static void deliver(String host, int port, String user, String password, String from, String to,
                                String subject, String body) throws IOException {
        boolean tls = tlsEnabled();
        Socket socket = new Socket();
        try {
            socket.connect(new InetSocketAddress(host, port), TIMEOUT_MS);
            socket.setSoTimeout(TIMEOUT_MS);
            if (tls && port == 465) {
                socket = wrapSsl(socket, host, port);
            }
            Session s = new Session(socket);
            s.expect(220);
            s.command("EHLO chat-system", 250);
            if (tls && port != 465) {
                s.command("STARTTLS", 220);
                socket = wrapSsl(socket, host, port);
                s = new Session(socket);
                s.command("EHLO chat-system", 250);
            }
            if (!user.isEmpty()) {
                s.command("AUTH LOGIN", 334);
                s.command(b64(user), 334);
                s.command(b64(password), 235);
            }
            s.command("MAIL FROM:<" + from + ">", 250);
            s.command("RCPT TO:<" + to + ">", 250, 251);
            s.command("DATA", 354);
            s.raw(message(from, to, subject, body));
            s.expect(250);
            try {
                s.command("QUIT", 221);
            } catch (IOException ignored) {
                // đã gửi xong, máy chủ đóng sớm cũng không sao
            }
        } finally {
            try {
                socket.close();
            } catch (IOException ignored) {
                // bỏ qua
            }
        }
    }

    private static Socket wrapSsl(Socket plain, String host, int port) throws IOException {
        SSLSocket ssl = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault())
                .createSocket(plain, host, port, true);
        ssl.setSoTimeout(TIMEOUT_MS);
        ssl.startHandshake();
        return ssl;
    }

    /** Thư hoàn chỉnh: tiêu đề và nội dung UTF-8 mã hoá base64, dòng chỉ có dấu chấm được thoát, kết thúc bằng ".". */
    static String message(String from, String to, String subject, String body) {
        StringBuilder m = new StringBuilder();
        m.append("From: <").append(from).append(">\r\n");
        m.append("To: <").append(to).append(">\r\n");
        m.append("Subject: =?UTF-8?B?").append(b64(subject == null ? "" : subject)).append("?=\r\n");
        m.append("MIME-Version: 1.0\r\n");
        m.append("Content-Type: text/plain; charset=UTF-8\r\n");
        m.append("Content-Transfer-Encoding: base64\r\n\r\n");
        String encoded = Base64.getMimeEncoder(76, new byte[]{'\r', '\n'})
                .encodeToString((body == null ? "" : body).getBytes(StandardCharsets.UTF_8));
        m.append(encoded).append("\r\n.\r\n");
        return m.toString();
    }

    private static String b64(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    /** Một phiên đọc / ghi lệnh SMTP trên socket. */
    private static final class Session {
        private final BufferedReader in;
        private final OutputStream out;

        Session(Socket socket) throws IOException {
            this.in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            this.out = socket.getOutputStream();
        }

        void command(String line, int... okCodes) throws IOException {
            raw(line + "\r\n");
            expect(okCodes);
        }

        void raw(String text) throws IOException {
            out.write(text.getBytes(StandardCharsets.UTF_8));
            out.flush();
        }

        /** Đọc trả lời (có thể nhiều dòng "250-...") và kiểm tra mã. */
        void expect(int... okCodes) throws IOException {
            String line;
            do {
                line = in.readLine();
                if (line == null) {
                    throw new IOException("máy chủ email đóng kết nối");
                }
            } while (line.length() > 3 && line.charAt(3) == '-');
            int code;
            try {
                code = Integer.parseInt(line.substring(0, 3));
            } catch (RuntimeException e) {
                throw new IOException("trả lời lạ từ máy chủ email: " + line);
            }
            for (int ok : okCodes) {
                if (code == ok) {
                    return;
                }
            }
            if (code == 535) {
                throw new IOException("sai tài khoản hoặc mật khẩu email (Gmail cần mật khẩu ứng dụng)");
            }
            throw new IOException(line);
        }
    }
}
