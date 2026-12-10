package com.chatsystem.service;

import com.chatsystem.common.Session;
import com.chatsystem.dao.FriendDao;
import com.chatsystem.dao.UserDao;
import com.chatsystem.model.FriendRequest;
import com.chatsystem.model.BlockedUser;
import com.chatsystem.model.PersonResult;
import com.chatsystem.model.User;
import java.util.List;

/**
 * Bạn bè, lời mời kết bạn, chặn (phân hệ người dùng). Viết theo khuôn {@link AuthService}:
 * màn hình chỉ gọi service này, service kiểm tra quy tắc rồi gọi {@link FriendDao}.
 * Mọi hàm làm việc với người đang đăng nhập ({@code Session.currentUserId()}).
 *
 * <p>Quy tắc kiểm tra ở đây (không ở CSDL): không tự kết bạn / chặn chính mình;
 * không gửi lời mời khi đã là bạn, đã có lời mời, hoặc một trong hai người đã chặn người kia;
 * chặn thì huỷ kết bạn và xoá lời mời giữa 2 người trong cùng 1 transaction.
 *
 * <p>Trạng thái online của bạn bè: dùng hàm chung {@code UserDao.isOnline(...)} của Tài khi có
 * (đợt 1), không tự viết lại điều kiện {@code is_online} / {@code last_seen}.
 */
public interface FriendService {

    /** Bạn bè của người đang đăng nhập, lọc theo tên đăng nhập / họ tên ({@code keyword} rỗng thì lấy hết). */
    List<User> listFriends(String keyword);

    /** Bạn bè đang online của người đang đăng nhập (is_online + last_seen trong 3 phút), xếp theo họ tên. */
    List<User> listOnlineFriends();

    /** Lời mời đang chờ gửi tới người đang đăng nhập, mới nhất trước. */
    List<FriendRequest> listIncomingRequests();

    /**
     * Gửi lời mời kết bạn (màn Tìm người của Tài gọi hàm này).
     *
     * @throws ServiceException gửi cho chính mình, đã là bạn, đã có lời mời, hoặc bị chặn
     */
    void sendRequest(int receiverId);

    /**
     * Gửi lời mời kết bạn theo tên đăng nhập (dùng khi màn hình chỉ có tên đăng nhập, ví dụ Tìm người).
     *
     * @return người nhận lời mời
     * @throws ServiceException không có tài khoản này, hoặc các lỗi như {@link #sendRequest(int)}
     */
    User sendRequest(String username);

    /**
     * Đồng ý lời mời của {@code senderId}: xoá lời mời và thêm 2 dòng bạn bè, trong 1 transaction.
     *
     * @throws ServiceException lời mời không còn (người gửi đã huỷ, hoặc đã xử lý ở cửa sổ khác)
     */
    void acceptRequest(int senderId);

    /** Từ chối lời mời của {@code senderId}. Lời mời đã không còn thì bỏ qua. */
    void rejectRequest(int senderId);

    /**
     * Huỷ kết bạn (xoá cả 2 chiều).
     *
     * @throws ServiceException hai người không phải bạn bè
     */
    void unfriend(int friendId);

    /**
     * Chặn một người: thêm vào {@code blocks}, huỷ kết bạn và xoá lời mời giữa 2 người, cùng 1 transaction.
     * Sau đó người bị chặn không gửi lại lời mời được (xem {@link #sendRequest}).
     *
     * @throws ServiceException chặn chính mình
     */
    void block(int userId);

    /** Danh sách người mình đã chặn, mới chặn nhất lên đầu (màn Đã chặn). */
    List<BlockedUser> listBlocked();

    /**
     * Bỏ chặn một người. Không tự kết bạn lại; hai người phải gửi lời mời như bình thường.
     *
     * @throws ServiceException người này hiện không bị mình chặn
     */
    void unblock(int userId);

    /**
     * Tìm người (màn Tìm người) theo tên đăng nhập hoặc họ tên, không phân biệt hoa thường và dấu, tối đa 50 người.
     * Không có chính mình, không có admin, không có người đã chặn mình. Từ khoá rỗng thì trả về danh sách rỗng.
     */
    List<PersonResult> searchPeople(String keyword);

    /**
     * Báo cáo spam một người (admin xem ở màn Báo cáo spam). Lý do bắt buộc, tối đa 255 ký tự.
     *
     * @throws ServiceException báo cáo chính mình, lý do trống hoặc quá dài, không có người này,
     *                          hoặc đã có báo cáo về người này đang chờ admin xử lý
     */
    void reportSpam(int userId, String reason);
}
