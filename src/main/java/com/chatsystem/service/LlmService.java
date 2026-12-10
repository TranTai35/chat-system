package com.chatsystem.service;

import java.util.List;

/**
 * Gợi ý câu trả lời ({@link #suggestReplies}, nút "Gợi ý") và chỉnh câu đang gõ ({@link #polishDraft},
 * nút "Chỉnh câu") bằng LLM ở khung chat.
 *
 * <p>Ở {@code mode=remote} hàm chạy trên máy chủ: máy chủ đọc tin nhắn, gọi LLM bằng khoá
 * {@code llm.api.key} của máy chủ, nên khoá không nằm trên máy người dùng.
 * Cấu hình (đặt trong {@code config.local.properties} cạnh máy chủ, không đưa lên GitHub):
 * <ul>
 *   <li>{@code llm.api.key}: khoá API (bắt buộc);</li>
 *   <li>{@code llm.url}: địa chỉ API dạng OpenAI Chat Completions, để trống = Gemini
 *       ({@value LlmServiceImpl#DEFAULT_URL});</li>
 *   <li>{@code llm.model}: tên model, để trống = {@value LlmServiceImpl#DEFAULT_MODEL}.</li>
 * </ul>
 * Thiếu khoá hoặc LLM lỗi thì ném {@link ServiceException} (báo lỗi nhẹ), các chức năng khác vẫn chạy.
 *
 * <p>Cách dùng ở khung chat (chạy nền vì gọi LLM mất vài giây):
 * <pre>{@code
 * Async.run(() -> Services.llm().suggestReplies(conversationId), list -> { ...điền vào ô nhập... });
 * }</pre>
 */
public interface LlmService {

    /** Số câu gợi ý tối đa trả về. */
    int MAX_SUGGESTIONS = 3;

    /**
     * Lấy vài tin gần nhất của cuộc chat (riêng hoặc nhóm) mà mình thấy, nhờ LLM đề xuất câu trả lời tiếp theo.
     *
     * @return 1 đến {@value #MAX_SUGGESTIONS} câu gợi ý, câu tốt nhất trước
     * @throws ServiceException không phải thành viên cuộc chat, chưa có tin nhắn, thiếu khoá hoặc LLM lỗi
     */
    List<String> suggestReplies(int conversationId);

    /**
     * Chỉnh câu: nhận bản nháp đang gõ ở ô nhập, nhờ LLM viết lại gọn, rõ, lịch sự, giữ nguyên ý và ngôn ngữ
     * (cùng cấu hình khoá như {@link #suggestReplies}). Không lưu gì vào CSDL.
     * Khung chat (nút "Chỉnh câu") thay nội dung ô nhập bằng kết quả, người dùng xem rồi mới bấm Gửi:
     * <pre>{@code
     * Async.run(() -> Services.llm().polishDraft(messageField.getText()), messageField::setText);
     * }</pre>
     *
     * @return câu đã chỉnh (1 đoạn, không có dấu ngoặc kép bao ngoài)
     * @throws ServiceException bản nháp trống / dài quá {@value ChatService#MAX_MESSAGE_LENGTH} ký tự,
     *                          thiếu khoá hoặc LLM lỗi
     */
    String polishDraft(String draft);
}
