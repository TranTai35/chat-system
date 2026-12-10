package com.chatsystem.server;

import com.chatsystem.common.config.AppConfig;
import com.chatsystem.dao.LoginDao;
import com.chatsystem.net.ServiceServer;
import com.chatsystem.service.PushPublisher;
import com.chatsystem.service.AdminUserService;
import com.chatsystem.service.AdminUserServiceImpl;
import com.chatsystem.service.AuthService;
import com.chatsystem.service.AuthServiceImpl;
import com.chatsystem.service.ChatService;
import com.chatsystem.service.ChatServiceImpl;
import com.chatsystem.service.FriendService;
import com.chatsystem.service.FriendServiceImpl;
import com.chatsystem.service.GroupService;
import com.chatsystem.service.GroupServiceImpl;
import com.chatsystem.service.LlmService;
import com.chatsystem.service.LlmServiceImpl;
import com.chatsystem.service.StatsService;
import com.chatsystem.service.StatsServiceImpl;
import com.chatsystem.service.UserService;
import com.chatsystem.service.UserServiceImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;

/**
 * Cấu hình của máy chủ: Spring tạo các service (bean) rồi nối chúng vào {@link ServiceServer}.
 * Các lớp {@code XxxServiceImpl} không gắn annotation của Spring, nên ứng dụng người dùng/admin
 * (không có Spring) vẫn dùng được cùng các lớp đó ở chế độ {@code local}.
 */
@Configuration
public class ServerConfig {

    private static final Logger LOG = LoggerFactory.getLogger(ServerConfig.class);
    private static final int DEFAULT_PORT = 9000;

    @Bean
    public AuthService authService() {
        return new AuthServiceImpl();
    }

    @Bean
    public UserService userService() {
        return new UserServiceImpl();
    }

    @Bean
    public AdminUserService adminUserService() {
        return new AdminUserServiceImpl();
    }

    @Bean
    public FriendService friendService() {
        return new FriendServiceImpl();
    }

    @Bean
    public ChatService chatService() {
        return new ChatServiceImpl();
    }

    @Bean
    public StatsService statsService() {
        return new StatsServiceImpl();
    }

    @Bean
    public GroupService groupService() {
        return new GroupServiceImpl();
    }

    /** Gợi ý tin nhắn: gọi LLM ở máy chủ, khoá llm.api.key chỉ nằm trên máy chủ. */
    @Bean
    public LlmService llmService() {
        return new LlmServiceImpl();
    }

    /**
     * Cổng socket nhận kết nối từ ứng dụng. Mở khi Spring khởi động, đóng khi Spring tắt.
     * Cổng lấy từ khoá {@code server.port} trong config.properties (mặc định 9000).
     */
    @Bean(initMethod = "start", destroyMethod = "close")
    public ServiceServer serviceServer(AuthService auth, UserService user, AdminUserService adminUser,
                                       FriendService friend, ChatService chat, StatsService stats,
                                       GroupService group, LlmService llm) throws IOException {
        int port = AppConfig.getInt("server.port", DEFAULT_PORT);
        ServiceServer server = new ServiceServer(port, new ServiceServer.ConnectionListener() {
            @Override
            public void userConnected(int userId) {
                LOG.info("Người dùng {} vào", userId);
            }

            @Override
            public void userDisconnected(int userId) {
                LOG.info("Người dùng {} ra (đóng ứng dụng hoặc mất kết nối)", userId);
                try {
                    // Kết nối đứt thì coi như đã đăng xuất: ghi lại phiên và đặt offline.
                    auth.logout(userId);
                } catch (RuntimeException e) {
                    LOG.warn("Không ghi nhận được đăng xuất của người dùng {}", userId, e);
                }
            }
        });
        server.register(AuthService.class, auth)
                .register(UserService.class, user)
                .register(AdminUserService.class, adminUser)
                .register(FriendService.class, friend)
                .register(ChatService.class, chat)
                .register(StatsService.class, stats)
                .register(GroupService.class, group)
                .register(LlmService.class, llm);
        // Service báo "đẩy sự kiện cho người này" qua PushPublisher; máy chủ gắn đường đẩy thật tại đây.
        PushPublisher.setSink((userId, event) -> {
            boolean sent = server.push(userId, event);
            LOG.info("Đẩy {} cho người dùng {}: {}", event.type(), userId, sent ? "đã gửi" : "đang offline");
        });
        try {
            int reset = new LoginDao().resetAllOffline();
            if (reset > 0) {
                LOG.info("Đặt {} tài khoản về offline (lần chạy trước máy chủ tắt đột ngột)", reset);
            }
        } catch (RuntimeException e) {
            LOG.warn("Không đặt lại được trạng thái online lúc khởi động", e);
        }
        LOG.info("Máy chủ chat mở cổng {}", port);
        return server;
    }
}
