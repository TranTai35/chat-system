package com.chatsystem.common.crypto;

import com.chatsystem.common.Session;
import com.chatsystem.model.Message;
import com.chatsystem.model.User;
import com.chatsystem.service.ChatService;
import com.chatsystem.service.ServiceException;
import com.chatsystem.service.Services;

import javax.crypto.SecretKey;
import java.security.KeyPair;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Mã hoá nhóm <b>ở máy người dùng</b> (phân hệ User). Khung chat chỉ cần 3 hàm:
 * <pre>{@code
 * // 1. Sau khi đăng nhập / đăng ký thành công (Tài gọi ở LoginFrame / RegisterFrame, chạy nền):
 * Async.run(() -> GroupCrypto.ensureKeyPair(user.getUsername()), pub -> { }, err -> { });
 *
 * // 2. Gửi tin vào nhóm mã hoá (thay cho Services.chat().sendText), chạy nền:
 * Async.run(() -> GroupCrypto.sendEncrypted(conversationId, text), msg -> appendMessage(msg));
 *
 * // 3. Hiện nội dung 1 tin (tin thường trả về nguyên văn, tin mã hoá thì giải mã):
 * String text = GroupCrypto.textOf(message);
 * }</pre>
 * {@code textOf} có thể gọi máy chủ để tải khoá khi gặp phiên bản khoá mới, nên khi tải cả lịch sử
 * hãy gọi trong luồng nền (cùng chỗ gọi {@code loadMessages}). Tin không giải mã được (gửi trước khi mình vào nhóm,
 * hoặc mình đã bị xoá khỏi nhóm) hiện {@link #UNREADABLE}.
 *
 * <p>Cách hoạt động: khoá bí mật RSA nằm trong {@link LocalKeyStore} (máy mình). Máy chủ giữ khoá nhóm AES
 * đã bọc bằng khoá công khai của từng thành viên ({@code group_keys}); lớp này tải về, mở bằng khoá bí mật,
 * rồi mã hoá / giải mã AES-GCM. Máy chủ chỉ thấy bản mã.
 *
 * <p>Tìm kiếm trong nhóm mã hoá: máy chủ không tìm được trên bản mã, nên tìm ở máy người dùng trên kết quả
 * {@code textOf} của các tin đã tải.
 */
public final class GroupCrypto {

    /** Hiện thay cho tin không giải mã được. */
    public static final String UNREADABLE = "[Không giải mã được tin nhắn này]";

    /** Khoá nhóm đã mở: id nhóm -> (phiên bản -> khoá AES). Chỉ trong bộ nhớ, không ghi ra đĩa. */
    private static final Map<Integer, Map<Integer, SecretKey>> KEYS = new ConcurrentHashMap<>();
    /** Phiên bản khoá lớn nhất đã tải của từng nhóm (để không hỏi máy chủ lại cho tin cũ không có khoá). */
    private static final Map<Integer, Integer> LATEST_LOADED = new ConcurrentHashMap<>();

    private static KeyPair myKeys;
    private static int owner = -1;

    private GroupCrypto() {
    }

    // ------------------------------------------------------------------ cặp khoá của mình

    /**
     * Chưa có cặp khoá ở máy này thì tạo, lưu khoá bí mật vào máy ({@link LocalKeyStore}),
     * và lưu khoá công khai lên máy chủ nếu khác khoá máy chủ đang có ({@code UserService.savePublicKey},
     * máy chủ tự đổi khoá các nhóm mã hoá của mình). Gọi sau khi đăng nhập / đăng ký (đã có {@code Session}).
     * Gọi nhiều lần không sao: lần sau chỉ so khoá rồi trả về.
     *
     * @return khoá công khai (Base64)
     */
    public static synchronized String ensureKeyPair(String username) {
        User me = requireUser();
        if (username == null || !username.equalsIgnoreCase(me.getUsername())) {
            throw new ServiceException("Chỉ tạo được khoá cho tài khoản đang đăng nhập.");
        }
        resetIfUserChanged(me.getId());

        KeyPair pair = LocalKeyStore.load(me.getUsername()).orElse(null);
        if (pair == null) {
            pair = CryptoUtil.generateRsaKeyPair();
            LocalKeyStore.save(me.getUsername(), pair);
        }
        String publicKey = CryptoUtil.publicKeyToBase64(pair.getPublic());
        String onServer = Services.user().getById(me.getId()).getPublicKey();
        if (!publicKey.equals(onServer)) {
            // Lần đầu, máy mới, hoặc khoá mẫu: đưa khoá công khai của máy này lên, máy chủ đổi khoá nhóm cho mình.
            Services.user().savePublicKey(publicKey);
            KEYS.clear();
            LATEST_LOADED.clear();
        }
        myKeys = pair;
        return publicKey;
    }

    // ------------------------------------------------------------------ gửi / đọc tin

    /**
     * Mã hoá {@code text} bằng khoá mới nhất của nhóm rồi gửi ({@code ChatService.sendEncrypted}).
     * Nhóm vừa đổi khoá (có người được thêm / bị xoá) thì tự tải khoá mới và gửi lại 1 lần.
     *
     * @return tin vừa lưu; {@code content} là bản mã, hiện bằng {@link #textOf}
     * @throws ServiceException tin rỗng / quá dài, không phải thành viên, chưa có khoá của nhóm
     */
    public static Message sendEncrypted(int conversationId, String text) {
        String plain = text == null ? "" : text.strip();
        if (plain.isEmpty()) {
            throw new ServiceException("Tin nhắn trống.");
        }
        if (plain.length() > ChatService.MAX_MESSAGE_LENGTH) {
            throw new ServiceException("Tin nhắn dài quá " + ChatService.MAX_MESSAGE_LENGTH + " ký tự.");
        }
        ensureReady();

        int version = latestVersion(conversationId, false);
        try {
            return send(conversationId, plain, version);
        } catch (ServiceException e) {
            int newer = latestVersion(conversationId, true);
            if (newer == version) {
                throw e;
            }
            return send(conversationId, plain, newer);   // khoá vừa đổi: gửi lại bằng khoá mới
        }
    }

    /**
     * Nội dung để hiện của 1 tin: tin thường trả về {@code content}; tin mã hoá thì giải mã,
     * không giải mã được thì trả về {@link #UNREADABLE}. Không ném lỗi.
     */
    public static String textOf(Message m) {
        if (m == null) {
            return "";
        }
        if (!m.isEncrypted()) {
            return m.getContent();
        }
        try {
            ensureReady();
            int version = m.getKeyVersion() == null ? -1 : m.getKeyVersion();
            Optional<SecretKey> key = keyFor(m.getConversationId(), version);
            if (key.isEmpty()) {
                return UNREADABLE;
            }
            return CryptoUtil.decrypt(key.get(), m.getContent(), m.getIv(),
                    CryptoUtil.groupAad(m.getConversationId(), version));
        } catch (RuntimeException e) {
            return UNREADABLE;
        }
    }

    /** Bỏ khoá đã nhớ của 1 nhóm (ví dụ khi nhận {@code GROUP_REMOVED}). */
    public static void forget(int conversationId) {
        KEYS.remove(conversationId);
        LATEST_LOADED.remove(conversationId);
    }

    /** Bỏ mọi khoá trong bộ nhớ (khi đăng xuất). Tự gọi khi đổi tài khoản. */
    public static synchronized void clear() {
        KEYS.clear();
        LATEST_LOADED.clear();
        myKeys = null;
        owner = -1;
    }

    // ------------------------------------------------------------------ nội bộ

    private static Message send(int conversationId, String plain, int version) {
        SecretKey key = keyFor(conversationId, version)
                .orElseThrow(() -> new ServiceException("Bạn chưa có khoá của nhóm này. Hãy đăng nhập lại rồi thử lại."));
        CryptoUtil.EncryptedText enc = CryptoUtil.encrypt(key, plain, CryptoUtil.groupAad(conversationId, version));
        return Services.chat().sendEncrypted(conversationId, enc.cipherText(), enc.iv(), version);
    }

    /** Phiên bản khoá mới nhất mình có của nhóm ({@code refresh}: hỏi lại máy chủ). */
    private static int latestVersion(int conversationId, boolean refresh) {
        if (refresh || !LATEST_LOADED.containsKey(conversationId)) {
            loadKeys(conversationId);
        }
        int latest = LATEST_LOADED.getOrDefault(conversationId, -1);
        if (latest < 0) {
            throw new ServiceException("Bạn chưa có khoá của nhóm này. Hãy đăng nhập lại rồi thử lại.");
        }
        return latest;
    }

    /** Khoá của 1 phiên bản; chưa có và phiên bản mới hơn những gì đã tải thì hỏi máy chủ 1 lần. */
    private static Optional<SecretKey> keyFor(int conversationId, int version) {
        Map<Integer, SecretKey> keys = KEYS.get(conversationId);
        if (keys != null && keys.containsKey(version)) {
            return Optional.of(keys.get(version));
        }
        Integer loaded = LATEST_LOADED.get(conversationId);
        if (loaded == null || version > loaded) {
            loadKeys(conversationId);
            keys = KEYS.get(conversationId);
        }
        return Optional.ofNullable(keys == null ? null : keys.get(version));
    }

    /** Tải mọi khoá của mình trong nhóm từ máy chủ và mở bằng khoá bí mật. */
    private static void loadKeys(int conversationId) {
        Map<Integer, String> wrapped = Services.chat().loadGroupKeys(conversationId);
        Map<Integer, SecretKey> opened = new ConcurrentHashMap<>();
        int latest = -1;
        for (Map.Entry<Integer, String> e : wrapped.entrySet()) {
            try {
                opened.put(e.getKey(), CryptoUtil.unwrapKey(e.getValue(), myKeys.getPrivate()));
                latest = Math.max(latest, e.getKey());
            } catch (CryptoUtil.CryptoException ex) {
                // Khoá bọc cho cặp khoá cũ của mình (máy khác): bỏ qua.
            }
        }
        KEYS.put(conversationId, opened);
        LATEST_LOADED.put(conversationId, latest);
    }

    /** Có cặp khoá trong bộ nhớ chưa; chưa thì {@link #ensureKeyPair} (tự tạo nếu màn đăng nhập chưa gọi). */
    private static synchronized void ensureReady() {
        User me = requireUser();
        resetIfUserChanged(me.getId());
        if (myKeys == null) {
            ensureKeyPair(me.getUsername());
        }
    }

    private static void resetIfUserChanged(int userId) {
        if (owner != userId) {
            KEYS.clear();
            LATEST_LOADED.clear();
            myKeys = null;
            owner = userId;
        }
    }

    private static User requireUser() {
        User me = Session.currentUser();
        if (me == null) {
            throw new ServiceException("Bạn chưa đăng nhập.");
        }
        return me;
    }
}
