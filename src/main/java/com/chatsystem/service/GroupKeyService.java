package com.chatsystem.service;

/**
 * Khoá mã hoá của nhóm chat (nhóm mã hoá đầu cuối, tham khảo Facebook). Xem mục "Mã hoá nhóm"
 * trong {@code docs/erd/README.md}.
 *
 * <p>Bản hiện tại chỉ là khung để {@code GroupService} gọi khi thêm / xoá thành viên nhóm.
 * Bản thật (đợt 6) sẽ:
 * <ol>
 *   <li>đọc {@code conversations.key_version} ({@code GroupService} đã tăng sẵn trong transaction
 *       thêm / xoá thành viên trước khi gọi hàm này);</li>
 *   <li>tạo khoá AES mới cho nhóm;</li>
 *   <li>mã hoá khoá đó bằng {@code users.public_key} của từng thành viên hiện tại
 *       và lưu vào {@code group_keys} (mỗi thành viên 1 dòng, cùng key_version mới).</li>
 * </ol>
 * Nhờ vậy người vừa rời nhóm không đọc được tin gửi sau đó. Tin cũ vẫn giải mã bằng khoá cũ
 * (theo {@code messages.key_version}).
 */
public class GroupKeyService {

    /**
     * Đổi khoá của nhóm sau khi danh sách thành viên thay đổi. Gọi <b>sau</b> khi đã thêm / xoá thành viên.
     * Nhóm không mã hoá thì không cần gọi (gọi cũng không sao).
     *
     * <p>Hiện chưa làm gì (chưa mã hoá); chữ ký hàm giữ nguyên khi làm bản thật.
     *
     * @param groupId id của nhóm ({@code conversations.id})
     */
    public void rotateKey(int groupId) {
        // Đợt 6: đọc key_version (GroupService đã tăng), tạo khoá AES mới, mã hoá cho từng thành viên, lưu group_keys.
    }
}
