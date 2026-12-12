package com.chatsystem.model;

import java.io.Serializable;
import java.time.LocalDateTime;

/**
 * 1 dòng kết quả của màn "Tìm trong tin nhắn" ({@code ChatService.searchMessages}): tin khớp từ khoá
 * kèm cuộc chat chứa nó, để bấm vào thì mở đúng cuộc chat và nhảy tới tin.
 */
public class MessageSearchResult implements Serializable {

    private static final long serialVersionUID = 1L;

    private long messageId;
    private int conversationId;
    /** Tên nhóm, hoặc họ tên người bên kia của chat riêng. */
    private String conversationTitle;
    private boolean group;
    /** {@code null} nếu người gửi đã bị xoá. */
    private Integer senderId;
    /** Họ tên người gửi; {@code null} nếu người gửi đã bị xoá. */
    private String senderName;
    private String content;
    private LocalDateTime sentAt;

    public long getMessageId() { return messageId; }
    public void setMessageId(long messageId) { this.messageId = messageId; }
    public int getConversationId() { return conversationId; }
    public void setConversationId(int conversationId) { this.conversationId = conversationId; }
    public String getConversationTitle() { return conversationTitle; }
    public void setConversationTitle(String conversationTitle) { this.conversationTitle = conversationTitle; }
    public boolean isGroup() { return group; }
    public void setGroup(boolean group) { this.group = group; }
    public Integer getSenderId() { return senderId; }
    public void setSenderId(Integer senderId) { this.senderId = senderId; }
    public String getSenderName() { return senderName; }
    public void setSenderName(String senderName) { this.senderName = senderName; }
    public String getContent() { return content; }
    public void setContent(String content) { this.content = content; }
    public LocalDateTime getSentAt() { return sentAt; }
    public void setSentAt(LocalDateTime sentAt) { this.sentAt = sentAt; }

    @Override
    public String toString() {
        return conversationTitle + " / " + senderName + ": " + content;
    }
}
