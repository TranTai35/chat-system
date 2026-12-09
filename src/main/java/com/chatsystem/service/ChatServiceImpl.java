package com.chatsystem.service;

import com.chatsystem.common.Session;
import com.chatsystem.common.db.Db;
import com.chatsystem.dao.FriendDao;
import com.chatsystem.dao.MessageDao;
import com.chatsystem.dao.UserDao;
import com.chatsystem.model.Conversation;
import com.chatsystem.model.ConversationSummary;
import com.chatsystem.model.Message;
import com.chatsystem.model.User;
import com.chatsystem.net.PushEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Cài đặt {@link ChatService}: kiểm tra quy tắc rồi gọi {@link MessageDao}.
 * Gửi tin xong thì báo cho các thành viên khác qua {@link PushPublisher} (chỉ có tác dụng khi chạy ở máy chủ).
 */
public class ChatServiceImpl implements ChatService {

    private final MessageDao messageDao;
    private final FriendDao friendDao;
    private final UserDao userDao;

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
            // Tin nhóm mã hoá phải mã hoá ở máy người gửi (đợt mã hoá nhóm), không lưu bản rõ.
            throw new ServiceException("Nhóm mã hoá chưa gửi được tin ở phiên bản này.");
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
