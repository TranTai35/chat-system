package com.chatsystem.service;

import com.chatsystem.dao.MessageDao;
import com.chatsystem.model.Message;
import java.util.List;
import java.util.Optional;

/**
 * Chat riêng và chat nhóm (phân hệ người dùng). Viết theo khuôn {@link AuthService}:
 * khung chat chỉ gọi service này, service kiểm tra quy tắc rồi gọi {@link MessageDao}.
 *
 * <p>Khung chat lấy tin mới bằng cách hỏi mỗi giây (Swing Timer + {@code Async.run}):
 * {@code loadMessages(conversationId, idTinCuoiDangCo)}; lần đầu mở cuộc chat thì truyền 0.
 *
 * <p>Đợt sau: tạo chat riêng khi 2 người chưa chat lần nào, danh sách hội thoại, tin chưa đọc,
 * xoá tin phía mình, tìm tin, mã hoá nhóm.
 */
public interface ChatService {

    /** Độ dài tối đa của 1 tin nhắn (ký tự). */
    int MAX_MESSAGE_LENGTH = 2000;

    /**
     * Id cuộc chat riêng giữa người đang đăng nhập và {@code otherUserId}, rỗng nếu 2 người chưa chat lần nào.
     * (Tạo cuộc chat mới làm ở đợt 3.)
     */
    Optional<Integer> findPrivateConversation(int otherUserId);

    /**
     * Tin người đang đăng nhập được thấy trong 1 cuộc chat, có id lớn hơn {@code afterId}, theo thứ tự gửi.
     * Đã bỏ tin xoá phía mình và tin trước mốc "Xoá toàn bộ lịch sử".
     *
     * @throws ServiceException không phải thành viên cuộc chat
     */
    List<Message> loadMessages(int conversationId, long afterId);

    /**
     * Gửi tin nhắn thường (không mã hoá).
     *
     * @return tin vừa lưu (đã có id)
     * @throws ServiceException tin rỗng, quá dài, hoặc không phải thành viên cuộc chat
     */
    Message sendText(int conversationId, String content);
}
