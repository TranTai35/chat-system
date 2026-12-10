package com.chatsystem.service;

import com.chatsystem.dao.MessageDao;
import com.chatsystem.model.ConversationSummary;
import com.chatsystem.model.Message;
import java.util.List;
import java.util.Optional;

/**
 * Chat riêng và chat nhóm (phân hệ người dùng). Viết theo khuôn {@link AuthService}:
 * khung chat chỉ gọi service này, service kiểm tra quy tắc rồi gọi {@link MessageDao}.
 * Mọi hàm làm việc với người đang đăng nhập ({@code Session.currentUserId()}) và kiểm tra người đó là
 * thành viên cuộc chat, nên máy chủ không cần thêm quy tắc riêng ở {@code ServiceServer.authorize}.
 *
 * <p>Tin mới: ở {@code mode=remote} máy chủ đẩy {@code PushEvent.NEW_MESSAGE} (payload là {@link Message})
 * tới các thành viên khác đang online; ở {@code mode=local} khung chat hỏi mỗi giây bằng
 * {@code loadMessages(conversationId, idTinCuoiDangCo)}. Lần đầu mở cuộc chat thì truyền 0.
 *
 * <p>Đợt sau: chat nhóm, mã hoá nhóm (gửi tin vào nhóm mã hoá chưa làm ở đây).
 */
public interface ChatService {

    /** Độ dài tối đa của 1 tin nhắn (ký tự). */
    int MAX_MESSAGE_LENGTH = 2000;

    /**
     * Danh sách hội thoại của người đang đăng nhập (chat riêng và nhóm), cuộc chat có tin mới nhất lên đầu;
     * mỗi dòng có tin cuối, giờ, số tin chưa đọc, và với chat riêng là người bên kia có online không.
     */
    List<ConversationSummary> listConversations();

    /**
     * Id cuộc chat riêng giữa người đang đăng nhập và {@code otherUserId}, rỗng nếu 2 người chưa chat lần nào.
     */
    Optional<Integer> findPrivateConversation(int otherUserId);

    /**
     * Mở chat riêng với {@code otherUserId}: đã có thì trả về id cuộc chat, chưa có thì tạo mới
     * (1 transaction, {@code private_key} UNIQUE nên 2 người cùng bấm cũng chỉ có 1 cuộc chat).
     * Đã chặn nhau thì vẫn mở được cuộc chat cũ để xem lịch sử, nhưng không tạo cuộc chat mới.
     *
     * @throws ServiceException nhắn cho chính mình, người này không tồn tại / là admin,
     *                          hoặc chưa có cuộc chat mà hai người đã chặn nhau
     */
    int openPrivateConversation(int otherUserId);

    /**
     * Tin người đang đăng nhập được thấy trong 1 cuộc chat, có id lớn hơn {@code afterId}, theo thứ tự gửi.
     * Đã bỏ tin xoá phía mình và tin trước mốc "Xoá toàn bộ lịch sử".
     *
     * @throws ServiceException không phải thành viên cuộc chat
     */
    List<Message> loadMessages(int conversationId, long afterId);

    /**
     * Gửi tin nhắn thường (không mã hoá). Tin luôn được lưu, người nhận đang offline thì lần sau mở là thấy.
     *
     * @return tin vừa lưu (đã có id, giờ gửi lấy từ CSDL)
     * @throws ServiceException tin rỗng, quá dài, không phải thành viên, nhóm mã hoá,
     *                          hoặc chat riêng mà một trong hai người đã chặn người kia
     */
    Message sendText(int conversationId, String content);

    /** Đánh dấu đã đọc mọi tin của cuộc chat tới lúc này (mở cuộc chat, hoặc nhận tin khi đang mở). */
    void markRead(int conversationId);

    /**
     * "Xoá tin nhắn" phía mình: tin chỉ ẩn với người đang đăng nhập, người khác vẫn thấy.
     *
     * @throws ServiceException tin không tồn tại hoặc không thuộc cuộc chat của mình
     */
    void hideMessage(long messageId);

    /**
     * "Xoá toàn bộ lịch sử" phía mình: ẩn mọi tin gửi tới lúc này, tin gửi sau đó vẫn hiện.
     *
     * @throws ServiceException không phải thành viên cuộc chat
     */
    void clearHistory(int conversationId);
}
