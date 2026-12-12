package com.chatsystem.service;

import com.chatsystem.model.GroupMember;
import com.chatsystem.model.GroupSummary;
import java.util.List;

/**
 * Nhóm chat.
 * <ul>
 *   <li>Admin hệ thống (A3): danh sách tất cả nhóm, xem thành viên, xem admin của nhóm.</li>
 *   <li>Người dùng: tạo nhóm, nhóm của mình, đổi tên, thêm / xoá thành viên, gán admin nhóm, rời nhóm.
 *       Mọi quy tắc (chỉ admin nhóm được sửa, nhóm luôn còn ít nhất 1 admin...) kiểm tra ở đây,
 *       không dựa vào việc giao diện ẩn nút. Lỗi quy tắc ném {@link ServiceException} (thông báo tiếng Việt).</li>
 * </ul>
 * Người thao tác luôn là người đang đăng nhập ({@code Session.currentUserId()}), không truyền vào.
 *
 * <p>Khi nhóm thay đổi, máy chủ đẩy {@code PushEvent.GROUP_CHANGED} (payload: id nhóm) cho các thành viên khác
 * đang online, và {@code PushEvent.GROUP_REMOVED} cho người bị xoá khỏi nhóm.
 *
 * <p>Màn hình chỉ gọi lớp này, không gọi DAO trực tiếp (xem {@link AuthService}).
 */
public interface GroupService {

    /** Độ dài tối đa của tên nhóm (cột {@code conversations.name}). */
    int MAX_NAME_LENGTH = 100;

    // ------------------------------------------------------------------ admin hệ thống (A3)

    /** A3: tất cả nhóm chat, lọc theo tên nhóm (để trống = tất cả). Chỉ admin hệ thống. */
    List<GroupSummary> listGroups(String keyword);

    /**
     * Thành viên của nhóm ({@code adminsOnly = false}) hoặc chỉ admin của nhóm ({@code true}), admin trước.
     * Admin hệ thống xem được mọi nhóm; người dùng thường phải là thành viên của nhóm.
     */
    List<GroupMember> listMembers(int groupId, boolean adminsOnly);

    // ------------------------------------------------------------------ người dùng

    /** Các nhóm mình đang tham gia, xếp theo tên ({@code isViewerAdmin()} cho biết mình có là admin nhóm). */
    List<GroupSummary> listMyGroups();

    /**
     * Tạo nhóm thường (không mã hoá): mình là admin nhóm, {@code memberIds} là thành viên (tối thiểu 1 người khác mình,
     * phải là bạn bè, không bị khoá, không chặn nhau).
     *
     * @return nhóm vừa tạo
     * @throws ServiceException tên trống / quá dài, chưa chọn thành viên, có người không hợp lệ
     */
    default GroupSummary createGroup(String name, List<Integer> memberIds) {
        return createGroup(name, memberIds, false);
    }

    /**
     * Tạo nhóm như {@link #createGroup(String, List)}; {@code encrypted = true} là nhóm mã hoá đầu cuối:
     * máy chủ tạo khoá nhóm đầu tiên, tin nhắn gửi bằng {@code GroupCrypto.sendEncrypted}, máy chủ chỉ lưu bản mã.
     * Không đổi được nhóm thường thành nhóm mã hoá sau khi tạo.
     *
     * @return nhóm vừa tạo
     */
    GroupSummary createGroup(String name, List<Integer> memberIds, boolean encrypted);

    /**
     * Đổi tên nhóm. Chỉ admin nhóm.
     *
     * @return nhóm sau khi đổi tên
     */
    GroupSummary renameGroup(int groupId, String newName);

    /**
     * Thêm thành viên (bạn bè của mình). Người đã ở trong nhóm thì bỏ qua. Chỉ admin nhóm.
     * Có người được thêm thì tăng {@code key_version} của nhóm.
     *
     * @return nhóm sau khi thêm
     * @throws ServiceException không phải admin nhóm, không có ai mới để thêm, có người không hợp lệ
     */
    GroupSummary addMembers(int groupId, List<Integer> userIds);

    /**
     * Xoá một thành viên khỏi nhóm. Chỉ admin nhóm. Xoá chính mình thì giống {@link #leaveGroup}.
     * Tăng {@code key_version} của nhóm.
     */
    void removeMember(int groupId, int userId);

    /**
     * Gán ({@code admin = true}) hoặc bỏ ({@code false}) quyền admin nhóm của một thành viên. Chỉ admin nhóm.
     *
     * @throws ServiceException bỏ quyền admin cuối cùng của nhóm
     */
    void setAdmin(int groupId, int userId, boolean admin);

    /**
     * Rời nhóm. Nếu mình là admin cuối cùng thì quyền admin tự chuyển cho thành viên vào nhóm sớm nhất;
     * nếu mình là người cuối cùng thì nhóm bị xoá. Tăng {@code key_version} của nhóm.
     */
    void leaveGroup(int groupId);
}
