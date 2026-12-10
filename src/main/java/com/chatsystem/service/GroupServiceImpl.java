package com.chatsystem.service;

import com.chatsystem.common.Session;
import com.chatsystem.common.db.Db;
import com.chatsystem.dao.AdminStatsDao;
import com.chatsystem.dao.FriendDao;
import com.chatsystem.dao.GroupDao;
import com.chatsystem.model.GroupMember;
import com.chatsystem.model.GroupSummary;
import com.chatsystem.model.User;
import com.chatsystem.net.PushEvent;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Nhóm chat: phần admin hệ thống (A3) và phần người dùng (tạo nhóm, đổi tên, thêm / xoá thành viên,
 * gán admin nhóm, rời nhóm). Xem quy tắc ở {@link GroupService}.
 *
 * <p>Các thao tác sửa nhóm chạy trong 1 transaction và khoá dòng nhóm ({@code GroupDao.lockGroup}),
 * rồi kiểm tra lại quyền admin bên trong transaction, nên 2 admin bấm cùng lúc cũng không làm nhóm mất admin cuối.
 * Thêm / xoá thành viên thì tăng {@code key_version} và gọi {@link GroupKeyService#rotateKey} ngay trong
 * transaction đó (nhóm mã hoá có khoá mới trước khi commit; nhóm thường thì hàm này không làm gì).
 */
public class GroupServiceImpl implements GroupService {

    private final AdminStatsDao statsDao;
    private final GroupDao groupDao;
    private final FriendDao friendDao;
    private final GroupKeyService keyService;

    public GroupServiceImpl() {
        this(new AdminStatsDao(), new GroupDao(), new FriendDao(), new GroupKeyService());
    }

    public GroupServiceImpl(AdminStatsDao statsDao) {
        this(statsDao, new GroupDao(), new FriendDao(), new GroupKeyService());
    }

    public GroupServiceImpl(AdminStatsDao statsDao, GroupDao groupDao, FriendDao friendDao, GroupKeyService keyService) {
        this.statsDao = statsDao;
        this.groupDao = groupDao;
        this.friendDao = friendDao;
        this.keyService = keyService;
    }

    // ------------------------------------------------------------------ admin hệ thống (A3)

    /** A3: tất cả nhóm chat, lọc theo tên nhóm (để trống = tất cả). */
    @Override
    public List<GroupSummary> listGroups(String keyword) {
        return statsDao.findGroups(keyword);
    }

    /** Thành viên / admin của nhóm. Người dùng thường phải là thành viên nhóm mới xem được. */
    @Override
    public List<GroupMember> listMembers(int groupId, boolean adminsOnly) {
        if (groupId <= 0) {
            throw new ServiceException("Vui lòng chọn một nhóm.");
        }
        User u = Session.currentUser();
        if (u != null && u.getRole() != User.Role.ADMIN && groupDao.findRole(groupId, u.getId()).isEmpty()) {
            throw new ServiceException("Bạn không còn là thành viên của nhóm này.");
        }
        return statsDao.findGroupMembers(groupId, adminsOnly);
    }

    // ------------------------------------------------------------------ người dùng

    @Override
    public List<GroupSummary> listMyGroups() {
        return groupDao.findGroupsOf(Session.currentUserId());
    }

    @Override
    public GroupSummary createGroup(String name, List<Integer> memberIds, boolean encrypted) {
        int me = Session.currentUserId();
        String groupName = checkName(name);
        Set<Integer> members = distinctOthers(memberIds, me);
        if (members.isEmpty()) {
            throw new ServiceException("Vui lòng chọn ít nhất 1 thành viên.");
        }
        for (int id : members) {
            checkCanAdd(me, id);
        }

        int groupId = Db.transaction(c -> {
            int id = groupDao.insertGroup(c, groupName, me, encrypted);
            groupDao.insertMember(c, id, me, GroupMember.Role.ADMIN);
            for (int memberId : members) {
                groupDao.insertMember(c, id, memberId, GroupMember.Role.MEMBER);
            }
            keyService.rotateKey(c, id);   // nhóm mã hoá: tạo khoá đầu tiên (key_version 0)
            return id;
        });

        notifyChanged(groupId, me);
        return loadGroup(groupId, me);
    }

    @Override
    public GroupSummary renameGroup(int groupId, String newName) {
        int me = Session.currentUserId();
        String groupName = checkName(newName);
        Db.transaction(c -> {
            lockGroup(c, groupId);
            requireAdmin(c, groupId, me);
            return groupDao.updateName(c, groupId, groupName);
        });
        notifyChanged(groupId, me);
        return loadGroup(groupId, me);
    }

    @Override
    public GroupSummary addMembers(int groupId, List<Integer> userIds) {
        int me = Session.currentUserId();
        Set<Integer> candidates = distinctOthers(userIds, me);
        if (candidates.isEmpty()) {
            throw new ServiceException("Vui lòng chọn ít nhất 1 người để thêm.");
        }
        for (int id : candidates) {
            checkCanAdd(me, id);
        }

        int added = Db.transaction(c -> {
            lockGroup(c, groupId);
            requireAdmin(c, groupId, me);
            int count = 0;
            for (int id : candidates) {
                count += groupDao.insertMember(c, groupId, id, GroupMember.Role.MEMBER);
            }
            if (count > 0) {
                groupDao.bumpKeyVersion(c, groupId);
                keyService.rotateKey(c, groupId);
            }
            return count;
        });
        if (added == 0) {
            throw new ServiceException("Những người đã chọn đều đang ở trong nhóm.");
        }

        notifyChanged(groupId, me);
        return loadGroup(groupId, me);
    }

    @Override
    public void removeMember(int groupId, int userId) {
        int me = Session.currentUserId();
        if (userId == me) {
            leaveGroup(groupId);
            return;
        }
        Db.transaction(c -> {
            lockGroup(c, groupId);
            requireAdmin(c, groupId, me);
            if (groupDao.deleteMember(c, groupId, userId) == 0) {
                throw new ServiceException("Người này không còn ở trong nhóm.");
            }
            // Mình vẫn là admin nên nhóm luôn còn ít nhất 1 admin.
            groupDao.bumpKeyVersion(c, groupId);
            return keyService.rotateKey(c, groupId);   // người bị xoá không có khoá mới
        });

        PushPublisher.toUsers(List.of(userId), new PushEvent(PushEvent.GROUP_REMOVED, groupId));
        notifyChanged(groupId, me);
    }

    @Override
    public void setAdmin(int groupId, int userId, boolean admin) {
        int me = Session.currentUserId();
        Db.transaction(c -> {
            lockGroup(c, groupId);
            requireAdmin(c, groupId, me);
            GroupMember.Role current = groupDao.findRole(c, groupId, userId)
                    .orElseThrow(() -> new ServiceException("Người này không còn ở trong nhóm."));
            GroupMember.Role wanted = admin ? GroupMember.Role.ADMIN : GroupMember.Role.MEMBER;
            if (current == wanted) {
                return 0;
            }
            if (!admin && groupDao.countAdmins(c, groupId) <= 1) {
                throw new ServiceException("Nhóm phải còn ít nhất 1 admin. Hãy gán admin cho người khác trước.");
            }
            return groupDao.updateRole(c, groupId, userId, wanted);
        });
        notifyChanged(groupId, me);
    }

    @Override
    public void leaveGroup(int groupId) {
        int me = Session.currentUserId();
        boolean deleted = Db.transaction(c -> {
            lockGroup(c, groupId);
            GroupMember.Role role = groupDao.findRole(c, groupId, me)
                    .orElseThrow(() -> new ServiceException("Bạn không còn là thành viên của nhóm này."));
            if (groupDao.countMembers(c, groupId) <= 1) {
                // Người cuối cùng rời nhóm: xoá luôn nhóm.
                groupDao.deleteGroup(c, groupId);
                return true;
            }
            boolean lastAdmin = role == GroupMember.Role.ADMIN && groupDao.countAdmins(c, groupId) <= 1;
            groupDao.deleteMember(c, groupId, me);
            if (lastAdmin) {
                // Admin cuối cùng rời nhóm: chuyển quyền admin cho người vào nhóm sớm nhất.
                java.util.Optional<Integer> next = groupDao.findOldestMember(c, groupId, me);
                if (next.isPresent()) {
                    groupDao.updateRole(c, groupId, next.get(), GroupMember.Role.ADMIN);
                }
            }
            groupDao.bumpKeyVersion(c, groupId);
            keyService.rotateKey(c, groupId);
            return false;
        });

        if (!deleted) {
            notifyChanged(groupId, me);
        }
    }

    // ------------------------------------------------------------------ hàm phụ

    private String checkName(String name) {
        String n = name == null ? "" : name.strip();
        if (n.isEmpty()) {
            throw new ServiceException("Vui lòng nhập tên nhóm.");
        }
        if (n.length() > MAX_NAME_LENGTH) {
            throw new ServiceException("Tên nhóm dài quá " + MAX_NAME_LENGTH + " ký tự.");
        }
        return n;
    }

    /** Bỏ trùng, bỏ null và bỏ chính mình, giữ thứ tự đã chọn. */
    private static Set<Integer> distinctOthers(List<Integer> ids, int me) {
        Set<Integer> result = new LinkedHashSet<>();
        if (ids != null) {
            for (Integer id : ids) {
                if (id != null && id != me) {
                    result.add(id);
                }
            }
        }
        return result;
    }

    /** Người được thêm vào nhóm phải là bạn bè của mình, không bị khoá và hai bên không chặn nhau. */
    private void checkCanAdd(int me, int userId) {
        if (!groupDao.isActiveUser(userId)) {
            throw new ServiceException("Có người không tồn tại hoặc đã bị khoá tài khoản.");
        }
        if (!friendDao.areFriends(me, userId)) {
            throw new ServiceException("Chỉ thêm được bạn bè của bạn vào nhóm.");
        }
        if (friendDao.isBlockedEitherWay(me, userId)) {
            throw new ServiceException("Không thể thêm người bạn đã chặn hoặc đã chặn bạn.");
        }
    }

    /** Khoá dòng nhóm đến hết transaction; ném lỗi nếu nhóm không còn (hoặc id là chat riêng). */
    private void lockGroup(java.sql.Connection c, int groupId) throws java.sql.SQLException {
        if (groupId <= 0 || !groupDao.lockGroup(c, groupId)) {
            throw new ServiceException("Nhóm không còn tồn tại.");
        }
    }

    /** Ném lỗi nếu {@code userId} không phải admin của nhóm (đọc trong transaction, sau khi khoá nhóm). */
    private void requireAdmin(java.sql.Connection c, int groupId, int userId) throws java.sql.SQLException {
        GroupMember.Role role = groupDao.findRole(c, groupId, userId)
                .orElseThrow(() -> new ServiceException("Bạn không còn là thành viên của nhóm này."));
        if (role != GroupMember.Role.ADMIN) {
            throw new ServiceException("Chỉ admin nhóm mới được làm thao tác này.");
        }
    }

    private GroupSummary loadGroup(int groupId, int viewerId) {
        return groupDao.findGroup(groupId, viewerId)
                .orElseThrow(() -> new ServiceException("Nhóm không còn tồn tại."));
    }

    /** Báo cho các thành viên khác (đang online) vẽ lại nhóm; người thao tác đã có kết quả trả về. */
    private void notifyChanged(int groupId, int actorId) {
        List<Integer> others = new ArrayList<>(groupDao.memberIds(groupId));
        others.remove(Integer.valueOf(actorId));
        PushPublisher.toUsers(others, new PushEvent(PushEvent.GROUP_CHANGED, groupId));
    }
}
