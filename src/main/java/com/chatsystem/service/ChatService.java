package com.chatsystem.service;

import com.chatsystem.dao.MessageDao;
import com.chatsystem.model.ConversationSummary;
import com.chatsystem.model.Message;
import com.chatsystem.model.MessageSearchResult;
import java.util.List;
import java.util.Map;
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
 * <p>Nhóm mã hoá: máy chủ chỉ thấy bản mã. Khung chat <b>không gọi trực tiếp</b> {@link #loadGroupKeys} /
 * {@link #sendEncrypted} mà dùng {@code com.chatsystem.common.crypto.GroupCrypto} (mã hoá / giải mã ở máy người dùng).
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

    /**
     * Nhóm mã hoá: mọi khoá nhóm của người đang đăng nhập, đã bọc bằng khoá công khai của chính mình
     * (phiên bản khoá -> khoá đã bọc Base64, tăng dần). Người đã bị xoá khỏi nhóm không còn khoá nào.
     * Dùng qua {@code GroupCrypto}, không gọi trực tiếp.
     *
     * @throws ServiceException không phải thành viên, hoặc không phải nhóm mã hoá
     */
    Map<Integer, String> loadGroupKeys(int conversationId);

    /**
     * Nhóm mã hoá: lưu tin đã mã hoá ở máy người gửi (AES-GCM). Máy chủ không có bản rõ.
     * Dùng qua {@code GroupCrypto.sendEncrypted}, không gọi trực tiếp.
     *
     * @param cipherText bản mã Base64
     * @param iv         IV 12 byte, Base64
     * @param keyVersion phiên bản khoá đã dùng; phải là phiên bản mới nhất của nhóm
     * @return tin vừa lưu (content là bản mã)
     * @throws ServiceException không phải thành viên / không phải nhóm mã hoá / dữ liệu không hợp lệ,
     *                          hoặc nhóm vừa đổi khoá ({@code keyVersion} cũ: tải lại khoá rồi gửi lại)
     */
    Message sendEncrypted(int conversationId, String cipherText, String iv, int keyVersion);

    /** Đánh dấu đã đọc mọi tin của cuộc chat tới lúc này (mở cuộc chat, hoặc nhận tin khi đang mở). */
    void markRead(int conversationId);

    /**
     * "Xoá tin nhắn" phía mình: tin chỉ ẩn với người đang đăng nhập, người khác vẫn thấy.
     *
     * @throws ServiceException tin không tồn tại hoặc không thuộc cuộc chat của mình
     */
    void hideMessage(long messageId);

    /** Số tin tối đa xoá được trong 1 lần {@link #hideMessages}. */
    int MAX_HIDE_AT_ONCE = 500;

    /**
     * "Xoá nhiều tin" phía mình (chọn nhiều tin trong khung chat rồi xoá 1 lần), trong 1 transaction:
     * hoặc ẩn hết, hoặc không ẩn tin nào. Tin đã ẩn rồi thì bỏ qua.
     *
     * @return số tin vừa ẩn thêm
     * @throws ServiceException danh sách rỗng / quá {@value #MAX_HIDE_AT_ONCE} tin, có tin không tồn tại
     *                          hoặc không thuộc cuộc chat của mình
     */
    int hideMessages(List<Long> messageIds);

    /** Số dòng tối đa {@link #searchMessages} trả về. */
    int SEARCH_LIMIT = 200;
    /** Từ khoá dài tối đa. */
    int MAX_KEYWORD_LENGTH = 100;

    /**
     * Màn "Tìm trong tin nhắn": tìm {@code keyword} trong mọi cuộc chat của mình, không phân biệt hoa thường
     * và dấu ("hop" ra "Họp"). Bỏ tin đã xoá phía mình, tin trước mốc xoá lịch sử, và nhóm mã hoá
     * (máy chủ không đọc được; tìm trong nhóm mã hoá thì dùng ô tìm trong cuộc chat). Mới nhất trước,
     * tối đa {@value #SEARCH_LIMIT} dòng.
     *
     * @throws ServiceException từ khoá trống hoặc dài quá {@value #MAX_KEYWORD_LENGTH} ký tự
     */
    List<MessageSearchResult> searchMessages(String keyword);

    /**
     * "Xoá toàn bộ lịch sử" phía mình: ẩn mọi tin gửi tới lúc này, tin gửi sau đó vẫn hiện.
     *
     * @throws ServiceException không phải thành viên cuộc chat
     */
    void clearHistory(int conversationId);
}
