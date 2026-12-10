package com.chatsystem.service;

import com.chatsystem.common.crypto.CryptoUtil;
import com.chatsystem.common.db.Db;
import com.chatsystem.dao.GroupKeyDao;
import com.chatsystem.dao.GroupKeyDao.GroupKeyState;
import com.chatsystem.dao.GroupKeyDao.MemberKey;

import javax.crypto.SecretKey;
import java.security.PublicKey;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Khoá mã hoá của nhóm chat (nhóm mã hoá đầu cuối, tham khảo Facebook). Xem mục "Mã hoá nhóm"
 * trong {@code docs/erd/README.md} và {@code docs/notes/group-encryption.md}.
 *
 * <p>Chạy ở máy chủ (hoặc trong ứng dụng khi {@code mode=local}). Mỗi lần đổi khoá:
 * <ol>
 *   <li>khoá dòng nhóm, đọc {@code conversations.key_version} ({@code GroupService} đã tăng sẵn trong transaction
 *       thêm / xoá thành viên; nếu phiên bản này đã có khoá thì tự tăng thêm 1);</li>
 *   <li>tạo khoá AES 256 mới cho nhóm;</li>
 *   <li>bọc khoá đó bằng {@code users.public_key} của từng thành viên hiện tại (RSA-OAEP) và lưu vào
 *       {@code group_keys} (mỗi thành viên 1 dòng, cùng key_version mới). Khoá AES gốc bị bỏ ngay,
 *       không lưu ở đâu cả.</li>
 * </ol>
 * Nhờ vậy người vừa rời nhóm không có khoá của phiên bản mới, không đọc được tin gửi sau đó.
 * Tin cũ vẫn giải mã bằng khoá cũ (theo {@code messages.key_version}).
 *
 * <p>Thành viên chưa có khoá công khai (chưa đăng nhập lần nào từ khi có chức năng này) thì chưa nhận được khoá;
 * khi người đó đăng nhập, {@code GroupCrypto.ensureKeyPair} lưu khoá công khai và {@link #rekeyGroupsOf}
 * đổi khoá các nhóm mã hoá của họ, nên từ đó họ đọc được tin mới.
 */
public class GroupKeyService {

    private static final Logger LOG = Logger.getLogger(GroupKeyService.class.getName());

    private final GroupKeyDao keyDao;

    public GroupKeyService() {
        this(new GroupKeyDao());
    }

    public GroupKeyService(GroupKeyDao keyDao) {
        this.keyDao = keyDao;
    }

    /**
     * Đổi khoá của nhóm trong 1 transaction riêng. Nhóm không mã hoá thì không làm gì.
     *
     * @param groupId id của nhóm ({@code conversations.id})
     */
    public void rotateKey(int groupId) {
        Db.transaction(c -> {
            rotateKey(c, groupId);
            return null;
        });
    }

    /**
     * Đổi khoá của nhóm trong transaction đang chạy (GroupService gọi ngay sau khi thêm / xoá thành viên,
     * trước khi commit, nên không có lúc nào thành viên đã đổi mà khoá chưa đổi).
     *
     * @return phiên bản khoá mới, hoặc -1 nếu nhóm không mã hoá / không còn
     */
    public int rotateKey(Connection c, int groupId) throws SQLException {
        GroupKeyState state = keyDao.lockForUpdate(c, groupId).orElse(null);
        if (state == null || !state.encrypted()) {
            return -1;
        }
        int version = state.keyVersion();
        if (keyDao.hasKeys(c, groupId, version)) {
            // Phiên bản này đã có khoá (đã có thể có tin dùng nó): không bao giờ ghi đè, sang phiên bản mới.
            version = keyDao.bumpKeyVersion(c, groupId);
        }

        SecretKey groupKey = CryptoUtil.newAesKey();
        List<MemberKey> members = keyDao.memberKeys(c, groupId);
        int wrapped = 0;
        for (MemberKey m : members) {
            if (m.publicKey() == null) {
                continue;   // chưa có khoá công khai: sẽ được đổi khoá khi người này đăng nhập
            }
            PublicKey pub;
            try {
                pub = CryptoUtil.publicKeyFromBase64(m.publicKey());
            } catch (CryptoUtil.CryptoException e) {
                LOG.fine("Bỏ qua khoá công khai không hợp lệ của user " + m.userId());
                continue;   // ví dụ khoá giả trong dữ liệu mẫu
            }
            keyDao.insertKey(c, groupId, m.userId(), version, CryptoUtil.wrapKey(groupKey, pub));
            wrapped++;
        }
        if (wrapped == 0) {
            LOG.info("Nhóm " + groupId + " chưa có thành viên nào có khoá công khai (khoá v" + version + ")");
        }
        return version;
    }

    /**
     * Đổi khoá mọi nhóm mã hoá mà {@code userId} đang tham gia (sau khi người này có khoá công khai mới),
     * để họ có khoá của phiên bản mới. Mỗi nhóm 1 transaction; nhóm lỗi thì bỏ qua, các nhóm khác vẫn đổi.
     */
    public void rekeyGroupsOf(int userId) {
        for (int groupId : keyDao.encryptedGroupsOf(userId)) {
            try {
                rotateKey(groupId);
            } catch (RuntimeException e) {
                LOG.log(Level.WARNING, "Không đổi được khoá nhóm " + groupId, e);
            }
        }
    }
}
