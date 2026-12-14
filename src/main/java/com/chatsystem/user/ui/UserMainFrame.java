package com.chatsystem.user.ui;

import com.chatsystem.common.Session;
import com.chatsystem.common.crypto.GroupCrypto;
import com.chatsystem.common.ui.Async;
import com.chatsystem.common.ui.SidebarMenu;
import com.chatsystem.common.ui.Theme;
import com.chatsystem.net.PushEvent;
import com.chatsystem.service.AuthService;
import com.chatsystem.service.Services;

import javax.swing.*;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.util.function.Consumer;

/**
 * Cửa sổ chính phân hệ người dùng (sau khi đăng nhập): menu bên trái, nội dung bên phải.
 * Làm xong màn hình nào thì thay PlaceholderPanel tương ứng bằng màn hình thật.
 * Các dialog (tạo nhóm, quản lý nhóm, báo cáo spam...) mở từ trong màn hình, không nằm trong menu.
 */
public class UserMainFrame extends JFrame {

    private final AuthService authService = Services.auth();

    /** Gửi tín hiệu "còn sống" định kỳ để bạn bè thấy mình online; dừng khi đăng xuất. */
    private final Timer heartbeatTimer = new Timer(AuthService.HEARTBEAT_SECONDS * 1000, e -> sendHeartbeat());

    /** Nghe sự kiện "tài khoản bị khoá" máy chủ đẩy xuống (mode=remote); gỡ khi đóng cửa sổ. */
    private final Consumer<PushEvent> lockListener = event -> {
        if (PushEvent.ACCOUNT_LOCKED.equals(event.type())) {
            SwingUtilities.invokeLater(() -> forceLogout("Tài khoản của bạn đã bị admin khoá."));
        }
    };

    /** Đã đẩy ra màn đăng nhập rồi thì không làm lại (sự kiện đẩy và heartbeat có thể đến gần nhau). */
    private boolean forcedOut;

    public UserMainFrame() {
        super("Chat System");
        setDefaultCloseOperation(DO_NOTHING_ON_CLOSE);   // tự xử lý ở dưới: ghi đăng xuất rồi mới thoát
        setSize(Theme.MAIN_WINDOW);
        setMinimumSize(new Dimension(960, 600));
        setLocationRelativeTo(null);

        SidebarMenu menu = new SidebarMenu("Chat System");

        ChatPanel chatPanel = new ChatPanel();
        MessageSearchPanel messageSearchPanel = new MessageSearchPanel();

        menu.addItem("Tin nhắn", chatPanel);
        menu.addItem("Bạn bè", new FriendListPanel());
        menu.addItem("Lời mời kết bạn", new FriendRequestPanel());
        OnlineFriendPanel onlineFriendPanel = new OnlineFriendPanel();
        menu.addItem("Bạn bè đang online", onlineFriendPanel);
        FindPeoplePanel findPeoplePanel = new FindPeoplePanel();
        menu.addItem("Tìm người", findPeoplePanel);
        menu.addItem("Đã chặn", new BlockListPanel());
        menu.addItem("Tìm trong tin nhắn", messageSearchPanel);

        menu.addFooterItem("Tài khoản", new ProfilePanel());
        menu.addFooterItem("Đổi mật khẩu", new ChangePasswordPanel());
        menu.addFooterItem("Đăng xuất", new LogoutPanel(this::logout));

        getContentPane().setLayout(new BorderLayout());
        add(menu, BorderLayout.WEST);
        add(menu.getContentPanel(), BorderLayout.CENTER);

        heartbeatTimer.start();
        Services.addPushListener(lockListener);

        // Đóng cửa sổ = đăng xuất: ghi lại để bạn bè thấy mình offline
        addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                endSession(() -> System.exit(0));
            }
        });

        // Bấm "Nhắn tin" ở màn Bạn bè đang online -> chuyển sang "Tin nhắn", mở chat riêng với người đó
        onlineFriendPanel.setOpenChatHandler(friend -> {
            menu.show("Tin nhắn");
            chatPanel.openPrivateChat(friend.getId());
        });

        // Bấm "Nhắn tin" ở màn Tìm người -> chuyển sang "Tin nhắn", mở chat riêng với người đó
        findPeoplePanel.setOpenChatHandler(person -> {
            menu.show("Tin nhắn");
            chatPanel.openPrivateChat(person.getId());
        });

        // Bấm 1 kết quả tìm kiếm -> chuyển sang "Tin nhắn", mở hội thoại và nhảy tới đúng tin đó
        messageSearchPanel.setOpenChatHandler(result -> {
            menu.show("Tin nhắn");
            chatPanel.openMessage(result.getConversationId(), result.getMessageId(), messageSearchPanel.getKeyword());
        });
    }

    /** Đăng xuất: ghi vào CSDL, xoá phiên rồi quay về màn đăng nhập. */
    private void logout() {
        endSession(() -> {
            new LoginFrame().setVisible(true);
            dispose();
        });
    }

    private void sendHeartbeat() {
        if (!Session.isLoggedIn()) {
            return;
        }
        int userId = Session.currentUserId();
        // Lỗi CSDL thoáng qua thì bỏ qua, lần sau gửi lại; không hiện hộp thoại mỗi 30 giây.
        // Trả false = tài khoản đã bị khoá hoặc phiên đã bị đóng (issue #83): về màn đăng nhập.
        Async.run(() -> authService.heartbeat(userId), ok -> {
            if (Boolean.FALSE.equals(ok)) {
                forceLogout("Tài khoản của bạn đã bị khoá hoặc phiên đăng nhập đã kết thúc.\nVui lòng đăng nhập lại.");
            }
        }, error -> { });
    }

    /** Bị khoá khi đang dùng: báo cho người dùng, đăng xuất rồi về màn đăng nhập (issue #83). */
    private void forceLogout(String message) {
        if (forcedOut || !isDisplayable()) {
            return;
        }
        forcedOut = true;
        heartbeatTimer.stop();
        JOptionPane.showMessageDialog(this, message, "Đăng xuất", JOptionPane.WARNING_MESSAGE);
        logout();
    }

    /** Ghi đăng xuất vào CSDL (trong luồng nền), xong thì chạy {@code then}. Lỗi mạng/CSDL không chặn việc thoát. */
    private void endSession(Runnable then) {
        heartbeatTimer.stop();
        Services.removePushListener(lockListener);
        if (!Session.isLoggedIn()) {
            then.run();
            return;
        }
        int userId = Session.currentUserId();
        Async.run(() -> {
            authService.logout(userId);
            return null;
        }, ok -> {
            Session.end();
            GroupCrypto.clear();   // bỏ khoá nhóm đang giữ trong bộ nhớ
            then.run();
        }, error -> {
            Session.end();
            GroupCrypto.clear();
            then.run();
        });
    }
}
