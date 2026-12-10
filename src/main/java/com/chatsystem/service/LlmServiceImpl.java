package com.chatsystem.service;

import com.chatsystem.common.Session;
import com.chatsystem.common.config.AppConfig;
import com.chatsystem.dao.AdminStatsDao;
import com.chatsystem.dao.MessageDao;
import com.chatsystem.model.GroupMember;
import com.chatsystem.model.Message;

import java.io.IOException;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Gợi ý câu trả lời và chỉnh câu bằng LLM, gọi API dạng OpenAI Chat Completions ({@code POST .../chat/completions}).
 * Mặc định dùng Gemini qua địa chỉ tương thích OpenAI của Google; đổi {@code llm.url} + {@code llm.model}
 * là dùng được OpenAI hoặc dịch vụ khác cùng chuẩn mà không sửa code.
 *
 * <p>Không dùng thư viện JSON (không thêm vào pom.xml): tự ghép chuỗi JSON gửi đi và đọc kết quả bằng
 * bộ đọc JSON nhỏ ở cuối lớp. Gọi HTTP bằng {@link HttpClient} có sẵn trong Java 17.
 */
public class LlmServiceImpl implements LlmService {

    private static final Logger LOG = Logger.getLogger(LlmServiceImpl.class.getName());

    /** Gemini, địa chỉ tương thích OpenAI (https://ai.google.dev/gemini-api/docs/openai). */
    public static final String DEFAULT_URL = "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions";
    /** Bí danh luôn trỏ tới bản Gemini Flash mới nhất (nhanh, có gói miễn phí). */
    public static final String DEFAULT_MODEL = "gemini-flash-latest";

    /** Số tin gần nhất gửi cho LLM. */
    static final int CONTEXT_MESSAGES = 20;
    /** Cắt bớt tin quá dài để không tốn token. */
    static final int MAX_CHARS_PER_MESSAGE = 500;
    /** Phải ngắn hơn thời gian chờ 30 giây của RemoteClient để người dùng nhận đúng thông báo lỗi. */
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(20);

    private static final String SYSTEM_PROMPT =
            "Bạn là trợ lý gợi ý câu trả lời trong một ứng dụng nhắn tin. "
            + "Dựa vào đoạn hội thoại, hãy đề xuất đúng " + MAX_SUGGESTIONS + " câu trả lời khác nhau "
            + "mà người dùng \"Tôi\" có thể gửi tiếp theo. Viết cùng ngôn ngữ và giọng điệu với hội thoại, "
            + "tự nhiên, ngắn gọn (tối đa 30 từ mỗi câu). "
            + "Chỉ trả về các câu gợi ý, mỗi câu một dòng, không đánh số, không giải thích, không thêm dấu ngoặc kép.";

    private static final String POLISH_PROMPT =
            "Bạn là trợ lý chỉnh câu trong một ứng dụng nhắn tin. Người dùng đưa một tin nhắn nháp. "
            + "Hãy viết lại cho gọn, rõ ràng, đúng chính tả và lịch sự, giữ nguyên ý, giữ nguyên ngôn ngữ "
            + "(tiếng Việt thì viết tiếng Việt có dấu), giữ tên riêng, số, đường link và emoji. "
            + "Không thêm thông tin mới, không trả lời nội dung tin nhắn, không giải thích. "
            + "Chỉ trả về đúng câu đã chỉnh, không thêm dấu ngoặc kép.";

    private final MessageDao messageDao;
    private final AdminStatsDao statsDao;
    private final HttpClient http;

    public LlmServiceImpl() {
        this(new MessageDao(), new AdminStatsDao());
    }

    public LlmServiceImpl(MessageDao messageDao, AdminStatsDao statsDao) {
        this.messageDao = messageDao;
        this.statsDao = statsDao;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .proxy(ProxySelector.getDefault())   // theo proxy của máy (nếu có)
                .build();
    }

    @Override
    public List<String> suggestReplies(int conversationId) {
        int me = Session.currentUserId();
        if (!messageDao.isMember(conversationId, me)) {
            throw new ServiceException("Bạn không còn là thành viên của cuộc trò chuyện này.");
        }
        String apiKey = AppConfig.get("llm.api.key");
        if (apiKey == null) {
            throw new ServiceException("Chức năng gợi ý chưa được cấu hình (thiếu llm.api.key trên máy chủ).");
        }

        String transcript = buildTranscript(conversationId, me);
        if (transcript.isEmpty()) {
            throw new ServiceException("Chưa có tin nhắn nào để gợi ý câu trả lời.");
        }

        String content = callLlm(apiKey, SYSTEM_PROMPT, "Hội thoại (cũ đến mới):\n" + transcript, 0.7);
        List<String> suggestions = parseSuggestions(content);
        if (suggestions.isEmpty()) {
            throw new ServiceException("LLM không đưa ra được gợi ý. Vui lòng thử lại.");
        }
        return suggestions;
    }

    @Override
    public String polishDraft(String draft) {
        Session.currentUserId();   // phải đăng nhập (máy chủ đã chặn người chưa đăng nhập)
        String text = draft == null ? "" : draft.strip();
        if (text.isEmpty()) {
            throw new ServiceException("Hãy gõ tin nhắn trước khi chỉnh câu.");
        }
        if (text.length() > ChatService.MAX_MESSAGE_LENGTH) {
            throw new ServiceException("Tin nhắn dài quá " + ChatService.MAX_MESSAGE_LENGTH + " ký tự.");
        }
        String apiKey = AppConfig.get("llm.api.key");
        if (apiKey == null) {
            throw new ServiceException("Chức năng chỉnh câu chưa được cấu hình (thiếu llm.api.key trên máy chủ).");
        }
        String polished = cleanPolished(callLlm(apiKey, POLISH_PROMPT, "Tin nhắn nháp:\n" + text, 0.3));
        if (polished.isEmpty()) {
            throw new ServiceException("LLM không chỉnh được câu này. Vui lòng thử lại.");
        }
        return polished.length() > ChatService.MAX_MESSAGE_LENGTH
                ? polished.substring(0, ChatService.MAX_MESSAGE_LENGTH) : polished;
    }

    /** Bỏ khoảng trắng thừa, nhãn kiểu "Câu đã chỉnh:" và dấu ngoặc kép bao ngoài mà LLM hay thêm. */
    static String cleanPolished(String content) {
        if (content == null) {
            return "";
        }
        String s = content.strip()
                .replaceFirst("(?iu)^(câu đã chỉnh|tin nhắn đã chỉnh|bản chỉnh|kết quả)\\s*:\\s*", "")
                .strip();
        if (s.length() >= 2 && "\"“'".indexOf(s.charAt(0)) >= 0 && "\"”'".indexOf(s.charAt(s.length() - 1)) >= 0) {
            s = s.substring(1, s.length() - 1).strip();
        }
        return s;
    }

    /** Ghép {@value #CONTEXT_MESSAGES} tin gần nhất thành dạng "[Tên]: nội dung", tin của mình ghi là "Tôi". */
    String buildTranscript(int conversationId, int me) {
        List<Message> all = messageDao.findVisibleAfter(conversationId, me, 0);
        List<Message> recent = all.subList(Math.max(0, all.size() - CONTEXT_MESSAGES), all.size());

        Map<Integer, String> names = new HashMap<>();
        for (GroupMember m : statsDao.findGroupMembers(conversationId, false)) {
            names.put(m.getUserId(), m.getFullName());
        }

        StringBuilder sb = new StringBuilder();
        for (Message m : recent) {
            if (m.isEncrypted()) {
                continue;   // máy chủ không đọc được tin mã hoá
            }
            String who;
            if (m.getSenderId() != null && m.getSenderId() == me) {
                who = "Tôi";
            } else if (m.getSenderId() != null && names.containsKey(m.getSenderId())) {
                who = names.get(m.getSenderId());
            } else {
                who = "Người khác";
            }
            String text = m.getContent().replace('\n', ' ').strip();
            if (text.length() > MAX_CHARS_PER_MESSAGE) {
                text = text.substring(0, MAX_CHARS_PER_MESSAGE) + "...";
            }
            sb.append('[').append(who).append("]: ").append(text).append('\n');
        }
        return sb.toString().strip();
    }

    /** Gọi API, trả về nội dung câu trả lời của LLM ({@code choices[0].message.content}). */
    private String callLlm(String apiKey, String systemPrompt, String userContent, double temperature) {
        String url = AppConfig.get("llm.url", DEFAULT_URL);
        String model = AppConfig.get("llm.model", DEFAULT_MODEL);
        String body = "{\"model\":" + Json.quote(model)
                + ",\"temperature\":" + temperature
                + ",\"messages\":["
                + "{\"role\":\"system\",\"content\":" + Json.quote(systemPrompt) + "},"
                + "{\"role\":\"user\",\"content\":" + Json.quote(userContent) + "}"
                + "]}";

        HttpRequest request;
        try {
            request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(REQUEST_TIMEOUT)
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("Authorization", "Bearer " + apiKey)
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();
        } catch (IllegalArgumentException e) {
            throw new ServiceException("Địa chỉ llm.url trong file cấu hình không hợp lệ.");
        }

        HttpResponse<String> response;
        try {
            response = http.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (HttpTimeoutException e) {
            throw new ServiceException("Dịch vụ gợi ý phản hồi quá lâu. Vui lòng thử lại.");
        } catch (IOException e) {
            LOG.log(Level.WARNING, "Không gọi được LLM " + url, e);
            throw new ServiceException("Không kết nối được dịch vụ gợi ý. Vui lòng thử lại sau.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ServiceException("Thao tác gợi ý bị ngắt.");
        }

        int status = response.statusCode();
        if (status != 200) {
            LOG.warning("LLM trả lỗi " + status + ": " + abbreviate(response.body()));
            if (status == 400 || status == 401 || status == 403) {
                throw new ServiceException("Dịch vụ gợi ý từ chối yêu cầu (mã " + status
                        + "). Kiểm tra llm.api.key và llm.model trên máy chủ.");
            }
            if (status == 429) {
                throw new ServiceException("Đã dùng hết lượt gợi ý miễn phí. Vui lòng thử lại sau ít phút.");
            }
            throw new ServiceException("Dịch vụ gợi ý đang lỗi (mã " + status + "). Vui lòng thử lại sau.");
        }
        try {
            Object json = Json.parse(response.body());
            Object choices = ((Map<?, ?>) json).get("choices");
            Object message = ((Map<?, ?>) ((List<?>) choices).get(0)).get("message");
            Object content = ((Map<?, ?>) message).get("content");
            return content == null ? "" : content.toString();
        } catch (RuntimeException e) {
            LOG.log(Level.WARNING, "Không đọc được kết quả LLM: " + abbreviate(response.body()), e);
            throw new ServiceException("Không đọc được kết quả từ dịch vụ gợi ý.");
        }
    }

    /** Tách câu trả lời của LLM thành tối đa {@value #MAX_SUGGESTIONS} câu: mỗi dòng một câu, bỏ số thứ tự, gạch đầu dòng, ngoặc kép. */
    static List<String> parseSuggestions(String content) {
        List<String> result = new ArrayList<>();
        if (content == null) {
            return result;
        }
        for (String line : content.split("\\R")) {
            String s = line.strip()
                    .replaceFirst("^(\\d+[.)]|[-*•])\\s*", "")
                    .replaceAll("^[\"“”']+|[\"“”']+$", "")
                    .strip();
            if (!s.isEmpty() && !result.contains(s)) {
                result.add(s);
            }
            if (result.size() == MAX_SUGGESTIONS) {
                break;
            }
        }
        return result;
    }

    private static String abbreviate(String s) {
        if (s == null) {
            return "";
        }
        return s.length() > 300 ? s.substring(0, 300) + "..." : s;
    }

    /** Bộ đọc / viết JSON tối giản, đủ cho kết quả của API Chat Completions. */
    static final class Json {

        private final String s;
        private int pos;

        private Json(String s) {
            this.s = s;
        }

        /** Chuỗi Java thành chuỗi JSON (có dấu ngoặc kép). */
        static String quote(String value) {
            StringBuilder sb = new StringBuilder("\"");
            for (char ch : value.toCharArray()) {
                switch (ch) {
                    case '"' -> sb.append("\\\"");
                    case '\\' -> sb.append("\\\\");
                    case '\n' -> sb.append("\\n");
                    case '\r' -> sb.append("\\r");
                    case '\t' -> sb.append("\\t");
                    default -> {
                        if (ch < 0x20) {
                            sb.append(String.format("\\u%04x", (int) ch));
                        } else {
                            sb.append(ch);
                        }
                    }
                }
            }
            return sb.append('"').toString();
        }

        /** Đọc JSON thành Map / List / String / Double / Boolean / null. */
        static Object parse(String text) {
            Json p = new Json(text);
            Object v = p.value();
            p.skipSpace();
            if (p.pos != p.s.length()) {
                throw p.error();
            }
            return v;
        }

        private Object value() {
            skipSpace();
            if (pos >= s.length()) {
                throw error();
            }
            char ch = s.charAt(pos);
            switch (ch) {
                case '{':
                    return object();
                case '[':
                    return array();
                case '"':
                    return string();
                default:
                    if (s.startsWith("true", pos)) {
                        pos += 4;
                        return Boolean.TRUE;
                    }
                    if (s.startsWith("false", pos)) {
                        pos += 5;
                        return Boolean.FALSE;
                    }
                    if (s.startsWith("null", pos)) {
                        pos += 4;
                        return null;
                    }
                    return number();
            }
        }

        private Map<String, Object> object() {
            Map<String, Object> map = new LinkedHashMap<>();
            pos++;
            skipSpace();
            if (peek() == '}') {
                pos++;
                return map;
            }
            while (true) {
                skipSpace();
                String key = string();
                skipSpace();
                expect(':');
                map.put(key, value());
                skipSpace();
                if (peek() == ',') {
                    pos++;
                } else {
                    expect('}');
                    return map;
                }
            }
        }

        private List<Object> array() {
            List<Object> list = new ArrayList<>();
            pos++;
            skipSpace();
            if (peek() == ']') {
                pos++;
                return list;
            }
            while (true) {
                list.add(value());
                skipSpace();
                if (peek() == ',') {
                    pos++;
                } else {
                    expect(']');
                    return list;
                }
            }
        }

        private String string() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < s.length()) {
                char ch = s.charAt(pos++);
                if (ch == '"') {
                    return sb.toString();
                }
                if (ch != '\\') {
                    sb.append(ch);
                    continue;
                }
                if (pos >= s.length()) {
                    break;
                }
                char esc = s.charAt(pos++);
                switch (esc) {
                    case 'n' -> sb.append('\n');
                    case 'r' -> sb.append('\r');
                    case 't' -> sb.append('\t');
                    case 'b' -> sb.append('\b');
                    case 'f' -> sb.append('\f');
                    case 'u' -> {
                        if (pos + 4 > s.length()) {
                            throw error();
                        }
                        sb.append((char) Integer.parseInt(s.substring(pos, pos + 4), 16));
                        pos += 4;
                    }
                    default -> sb.append(esc);   // \" \\ \/
                }
            }
            throw error();
        }

        private Double number() {
            int start = pos;
            while (pos < s.length() && "+-0123456789.eE".indexOf(s.charAt(pos)) >= 0) {
                pos++;
            }
            if (start == pos) {
                throw error();
            }
            return Double.valueOf(s.substring(start, pos));
        }

        private void skipSpace() {
            while (pos < s.length() && Character.isWhitespace(s.charAt(pos))) {
                pos++;
            }
        }

        private char peek() {
            return pos < s.length() ? s.charAt(pos) : '\0';
        }

        private void expect(char ch) {
            if (peek() != ch) {
                throw error();
            }
            pos++;
        }

        private IllegalArgumentException error() {
            return new IllegalArgumentException("JSON không hợp lệ ở vị trí " + pos);
        }
    }
}
