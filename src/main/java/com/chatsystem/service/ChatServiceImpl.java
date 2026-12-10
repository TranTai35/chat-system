package com.chatsystem.service;

import com.chatsystem.common.Session;
import com.chatsystem.common.crypto.CryptoUtil;
import com.chatsystem.common.db.Db;
import com.chatsystem.dao.FriendDao;
import com.chatsystem.dao.GroupKeyDao;
import com.chatsystem.dao.MessageDao;
import com.chatsystem.dao.UserDao;
import com.chatsystem.model.Conversation;
import com.chatsystem.model.ConversationSummary;
import com.chatsystem.model.Message;
import com.chatsystem.model.MessageSearchResult;
import com.chatsystem.model.User;
import com.chatsystem.net.PushEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Cài đặt {@link ChatService}: kiểm tra quy tắc rồi gọi {@link MessageDao}.
 * Gửi tin xong thì báo cho các thành viên khác qua {@link PushPublisher} (chỉ có tác dụng khi chạy ở máy chủ).
 */
public class ChatServiceImpl implements ChatService {

    private final MessageDao messageDao;
    private final FriendDao friendDao;
    private final UserDao userDao;
    private final GroupKeyDao keyDao = new GroupKeyDao();

    /**
     * Độ dài tối đa của bản mã (Base64): {@value ChatService#MAX_MESSAGE_LENGTH} ký tự, mỗi ký tự tối đa 4 byte UTF-8,
     * thêm 16 byte mã xác thực GCM, rồi đổi sang Base64 (x4/3).
     */
    static final int MAX_CIPHER_LENGTH = ((MAX_MESSAGE_LENGTH * 4 + 16 + 2) / 3) * 4;

    public ChatServiceImpl() {
        this(new MessageDao(), new FriendDao(), new UserDao());
    }

    public ChatServiceImpl(MessageDao messageDao) {
        this(messageDao, new FriendDao(), new UserDao());
    }

    public ChatServiceImpl(MessageDao messageDao, FriendDao friendDao, UserDao userDao) {
        this.messageDao = messageDao;
        this.friendDao = friendDao;
        this.userDao = userDao;
    }

    @Override
    public List<ConversationSummary> listConversations() {
        return messageDao.findConversations(Session.currentUserId());
    }

    @Override
    public Optional<Integer> findPrivateConversation(int otherUserId) {
        int me = Session.currentUserId();
        checkNotSelf(me, otherUserId);
        return messageDao.findPrivateConversationId(Conversation.privateKeyOf(me, otherUserId));
    }

    @Override
    public int openPrivateConversation(int otherUserId) {
        int me = Session.currentUserId();
        checkNotSelf(me, otherUserId);
        Optional<Integer> existing = messageDao.findPrivateConversationId(Conversation.privateKeyOf(me, otherUserId));
        if (existing.isPresent() && messageDao.isMember(existing.get(), me)) {
            return existing.get();   // đã chặn nhau vẫn xem được lịch sử cũ; gửi tin thì sendText chặn
        }
        boolean isUser = userDao.findById(otherUserId).map(u -> u.getRole() == User.Role.USER).orElse(false);
        if (!isUser) {
            throw new ServiceException("Không tìm thấy người dùng này.");
        }
        if (friendDao.isBlockedEitherWay(me, otherUserId)) {
            throw new ServiceException("Không thể nhắn tin cho người này.");
        }
        return Db.transaction(c -> messageDao.createPrivateConversation(c, me, otherUserId));
    }

    @Override
    public List<Message> loadMessages(int conversationId, long afterId) {
        int me = Session.currentUserId();
        checkMember(conversationId, me);
        return messageDao.findVisibleAfter(conversationId, me, afterId);
    }

    @Override
    public Message sendText(int conversationId, String content) {
        int me = Session.currentUserId();
        String text = content == null ? "" : content.strip();
        if (text.isEmpty()) {
            throw new ServiceException("Tin nhắn trống.");
        }
        if (text.length() > MAX_MESSAGE_LENGTH) {
            throw new ServiceException("Tin nhắn dài quá " + MAX_MESSAGE_LENGTH + " ký tự.");
        }
        checkMember(conversationId, me);
        Conversation conv = messageDao.findConversation(conversationId)
                .orElseThrow(() -> new ServiceException("Cuộc trò chuyện không còn nữa."));
        if (conv.isEncrypted()) {
            // Tin nhóm mã hoá phải mã hoá ở máy người gửi (GroupCrypto.sendEncrypted), máy chủ không lưu bản rõ.
            throw new ServiceException("Nhóm mã hoá: tin phải gửi bằng GroupCrypto.sendEncrypted.");
        }
        List<Integer> members = messageDao.memberIds(conversationId);
        if (!conv.isGroup()) {
            for (int other : members) {
                if (other != me && friendDao.isBlockedEitherWay(me, other)) {
                    throw new ServiceException("Không thể gửi tin nhắn cho người này.");
                }
            }
        }

        Message m = new Message();
        m.setConversationId(conversationId);
        m.setSenderId(me);
        m.setContent(text);
        long id = messageDao.insert(m);
        // Đọc lại để có giờ gửi của CSDL (cùng đồng hồ với cleared_at / last_read_at) và tên người gửi.
        Message saved = messageDao.findById(id).orElse(m);
        saved.setId(id);

        // Báo cho các thành viên khác (đang online) có tin mới; người gửi đã nhận tin qua kết quả trả về.
        // Người offline không nhận gì, tin vẫn nằm trong CSDL và hiện khi họ mở cuộc chat.
        List<Integer> others = new ArrayList<>(members);
        others.remove(Integer.valueOf(me));
        PushPublisher.toUsers(others, new PushEvent(PushEvent.NEW_MESSAGE, saved));
        return saved;
    }

    @Override
    public Map<Integer, String> loadGroupKeys(int conversationId) {
        int me = Session.currentUserId();
        checkMember(conversationId, me);
        Conversation conv = messageDao.findConversation(conversationId)
                .orElseThrow(() -> new ServiceException("Cuộc trò chuyện không còn nữa."));
        if (!conv.isEncrypted()) {
            throw new ServiceException("Đây không phải nhóm mã hoá.");
        }
        return new java.util.LinkedHashMap<>(keyDao.keysOf(conversationId, me));
    }

    @Override
    public Message sendEncrypted(int conversationId, String cipherText, String iv, int keyVersion) {
        int me = Session.currentUserId();
        if (!CryptoUtil.isBase64(iv, CryptoUtil.GCM_IV_BYTES)) {
            throw new ServiceException("Tin mã hoá không hợp lệ (IV).");
        }
        if (cipherText == null || cipherText.length() > MAX_CIPHER_LENGTH || !CryptoUtil.isBase64(cipherText, -1)) {
            throw new ServiceException("Tin mã hoá không hợp lệ hoặc dài quá " + MAX_MESSAGE_LENGTH + " ký tự.");
        }
        checkMember(conversationId, me);

        Message m = new Message();
        m.setConversationId(conversationId);
        m.setSenderId(me);
        m.setContent(cipherText);
        m.setIv(iv);
        m.setKeyVersion(keyVersion);
        long id = Db.transaction(c -> {
            // FOR SHARE: nếu nhóm đang đổi khoá (thêm / xoá thành viên) thì chờ xong rồi mới kiểm tra phiên bản,
            // nên không có tin nào dùng khoá cũ sau khi đã xoá thành viên.
            GroupKeyDao.GroupKeyState state = keyDao.lockForShare(c, conversationId)
                    .orElseThrow(() -> new ServiceException("Đây không phải nhóm mã hoá."));
            if (!state.encrypted()) {
                throw new ServiceException("Đây không phải nhóm mã hoá.");
            }
            if (keyVersion != state.keyVersion()) {
                throw new ServiceException("Khoá của nhóm vừa thay đổi. Vui lòng gửi lại.");
            }
            if (!keyDao.hasKey(c, conversationId, me, keyVersion)) {
                throw new ServiceException("Bạn chưa có khoá mới của nhóm này. Hãy đăng nhập lại rồi thử lại.");
            }
            if (!messageDao.isMember(conversationId, me)) {   // bị xoá khỏi nhóm ngay trước khi gửi
                throw new ServiceException("Bạn không còn là thành viên của cuộc trò chuyện này.");
            }
            return messageDao.insert(c, m);
        });
        Message saved = messageDao.findById(id).orElse(m);
        saved.setId(id);

        List<Integer> others = new ArrayList<>(messageDao.memberIds(conversationId));
        others.remove(Integer.valueOf(me));
        PushPublisher.toUsers(others, new PushEvent(PushEvent.NEW_MESSAGE, saved));
        return saved;
    }

    @Override
    public void markRead(int conversationId) {
        int me = Session.currentUserId();
        checkMember(conversationId, me);
        messageDao.markRead(conversationId, me);
    }

    @Override
    public void hideMessage(long messageId) {
        int me = Session.currentUserId();
        Message m = messageDao.findById(messageId)
                .orElseThrow(() -> new ServiceException("Tin nhắn này không còn nữa."));
        checkMember(m.getConversationId(), me);
        messageDao.hide(me, messageId);
    }

    @Override
    public int hideMessages(List<Long> messageIds) {
        int me = Session.currentUserId();
        if (messageIds == null || messageIds.isEmpty()) {
            throw new ServiceException("Chưa chọn tin nhắn nào.");
        }
        java.util.Set<Long> ids = new java.util.LinkedHashSet<>(messageIds);
        ids.remove(null);
        if (ids.size() > MAX_HIDE_AT_ONCE) {
            throw new ServiceException("Mỗi lần xoá tối đa " + MAX_HIDE_AT_ONCE + " tin.");
        }
        java.util.Map<Long, Integer> convOf = messageDao.conversationOf(ids);
        if (convOf.size() != ids.size()) {
            throw new ServiceException("Có tin nhắn không còn nữa. Hãy tải lại cuộc trò chuyện.");
        }
        for (int conv : new java.util.HashSet<>(convOf.values())) {
            checkMember(conv, me);
        }
        return Db.transaction(c -> messageDao.hideAll(c, me, ids));
    }

    @Override
    public List<MessageSearchResult> searchMessages(String keyword) {
        int me = Session.currentUserId();
        String k = keyword == null ? "" : keyword.strip();
        if (k.isEmpty()) {
            throw new ServiceException("Nhập từ khoá cần tìm.");
        }
        if (k.length() > MAX_KEYWORD_LENGTH) {
            throw new ServiceException("Từ khoá dài quá " + MAX_KEYWORD_LENGTH + " ký tự.");
        }
        return messageDao.search(me, k, SEARCH_LIMIT);
    }

    @Override
    public void clearHistory(int conversationId) {
        int me = Session.currentUserId();
        checkMember(conversationId, me);
        messageDao.clearHistory(conversationId, me);
    }

    private static void checkNotSelf(int me, int other) {
        if (me == other) {
            throw new ServiceException("Không thể nhắn tin cho chính mình.");
        }
    }

    private void checkMember(int conversationId, int userId) {
        if (!messageDao.isMember(conversationId, userId)) {
            throw new ServiceException("Bạn không còn là thành viên của cuộc trò chuyện này.");
        }
    }
}
