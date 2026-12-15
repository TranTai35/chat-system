package com.chatsystem.net;

import com.chatsystem.common.Session;
import com.chatsystem.model.FriendRequest;
import com.chatsystem.model.User;
import com.chatsystem.service.AdminUserService;
import com.chatsystem.service.AuthService;
import com.chatsystem.service.GroupService;
import com.chatsystem.service.StatsService;
import com.chatsystem.service.UserService;
import com.chatsystem.service.ServiceException;

import java.io.EOFException;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Server socket thuần Java: nhận kết nối, mỗi kết nối một luồng, đọc {@link Request}, gọi đúng hàm
 * của service thật rồi trả {@link Response}. Không phụ thuộc Spring, nên chạy và thử được riêng.
 *
 * <p>Mỗi kết nối nhớ người đang đăng nhập của nó: sau khi {@code AuthService.login} thành công thì gắn
 * người đó vào kết nối, các lời gọi sau chạy với {@link Session#runAs} theo người đó. Còn kết nối = còn online:
 * kết nối đứt thì người dùng coi như offline (xem {@link ConnectionListener}).
 */
public final class ServiceServer implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(ServiceServer.class.getName());

    /** Nghe khi người dùng vào/ra (đăng nhập, đăng xuất, mất kết nối) để cập nhật trạng thái online. */
    public interface ConnectionListener {
        default void userConnected(int userId) { }

        default void userDisconnected(int userId) { }
    }

    private final Map<String, Object> services = new ConcurrentHashMap<>();
    private final Map<Integer, CopyOnWriteArrayList<Connection>> byUser = new ConcurrentHashMap<>();
    private final ConnectionListener listener;
    private final ServerSocket serverSocket;
    private volatile boolean running = true;

    public ServiceServer(int port, ConnectionListener listener) throws IOException {
        this.serverSocket = new ServerSocket(port);
        this.listener = listener == null ? new ConnectionListener() { } : listener;
    }

    public <T> ServiceServer register(Class<T> serviceInterface, T implementation) {
        services.put(serviceInterface.getName(), implementation);
        return this;
    }

    public int port() {
        return serverSocket.getLocalPort();
    }

    /** Bắt đầu nhận kết nối ở một luồng nền. */
    public void start() {
        Thread acceptor = new Thread(this::acceptLoop, "service-server-accept");
        acceptor.setDaemon(false);
        acceptor.start();
    }

    /** Người này đang có kết nối (tức đang online) không. */
    public boolean isOnline(int userId) {
        CopyOnWriteArrayList<Connection> list = byUser.get(userId);
        return list != null && !list.isEmpty();
    }

    /**
     * Đẩy một sự kiện xuống mọi kết nối của người này. Trả về false nếu họ đang offline.
     * Sự kiện {@link PushEvent#ACCOUNT_LOCKED} còn đánh dấu các kết nối đó là bị khoá (xem {@code authorize}).
     */
    public boolean push(int userId, PushEvent event) {
        CopyOnWriteArrayList<Connection> list = byUser.get(userId);
        if (list == null || list.isEmpty()) {
            return false;
        }
        boolean lock = PushEvent.ACCOUNT_LOCKED.equals(event.type());
        for (Connection c : list) {
            if (lock) {
                c.locked = true;
            }
            c.send(event);
        }
        return true;
    }

    private void acceptLoop() {
        while (running) {
            try {
                Socket socket = serverSocket.accept();
                Thread t = new Thread(() -> new Connection(socket).run(), "service-client-" + socket.getRemoteSocketAddress());
                t.setDaemon(true);
                t.start();
            } catch (SocketException e) {
                if (running) {
                    LOG.log(Level.WARNING, "Lỗi nhận kết nối", e);
                }
            } catch (IOException e) {
                LOG.log(Level.WARNING, "Lỗi nhận kết nối", e);
            }
        }
    }

    @Override
    public void close() throws IOException {
        running = false;
        serverSocket.close();
    }

    private final class Connection {
        private final Socket socket;
        private ObjectOutputStream out;
        private volatile User user;
        /** Admin đã khoá tài khoản đang đăng nhập trên kết nối này: chỉ còn được đăng xuất / heartbeat (issue #83). */
        private volatile boolean locked;

        Connection(Socket socket) {
            this.socket = socket;
        }

        void run() {
            try (socket) {
                socket.setTcpNoDelay(true);
                socket.setKeepAlive(true);
                out = Wire.out(socket.getOutputStream());
                ObjectInputStream in = Wire.in(socket.getInputStream());
                while (running) {
                    Object message = in.readObject();
                    if (message instanceof Request request) {
                        send(handle(request));
                    }
                }
            } catch (EOFException | SocketException e) {
                // ứng dụng đóng bình thường hoặc mất mạng
            } catch (IOException | ClassNotFoundException | RuntimeException e) {
                LOG.log(Level.WARNING, "Kết nối bị ngắt vì gói tin không hợp lệ: " + e, e);
            } finally {
                detach();
            }
        }

        synchronized void send(Object message) {
            try {
                out.writeObject(message);
                out.flush();
                out.reset();
            } catch (IOException e) {
                try {
                    socket.close();
                } catch (IOException ignored) {
                    // đã đóng
                }
            }
        }

        private Response handle(Request request) {
            Object impl = services.get(request.service());
            if (impl == null) {
                return Response.error(request.id(), Response.ErrorKind.INTERNAL, "Dịch vụ không tồn tại.");
            }
            Method method = find(request);
            if (method == null) {
                return Response.error(request.id(), Response.ErrorKind.INTERNAL, "Chức năng không tồn tại.");
            }
            try {
                authorize(request);
                Object result = hasOtherSession(request)
                        ? null   // đăng xuất ở 1 cửa sổ, tài khoản còn cửa sổ khác: không đặt offline (issue #85)
                        : Session.runAs(user, clientIp(), () -> method.invoke(impl, request.args()));
                result = afterCall(request, result);
                result = sanitize(result);
                if (result instanceof Optional<?> optional) {
                    result = OptionalValue.of(optional);
                }
                return Response.ok(request.id(), result);
            } catch (InvocationTargetException e) {
                return fail(request, e.getCause());
            } catch (Exception e) {
                return fail(request, e);
            }
        }

        /**
         * Yêu cầu đăng xuất của một kết nối trong khi cùng tài khoản còn đăng nhập ở kết nối khác (nhiều cửa sổ):
         * chỉ gỡ kết nối này ({@code afterCall}), không gọi {@code AuthService.logout} vì hàm đó đặt cả tài khoản
         * offline và đóng phiên dùng, làm cửa sổ còn lại bị heartbeat đẩy ra (issue #85).
         */
        private boolean hasOtherSession(Request request) {
            User u = user;
            if (u == null || !AuthService.class.getName().equals(request.service())
                    || !"logout".equals(request.method())) {
                return false;
            }
            CopyOnWriteArrayList<Connection> list = byUser.get(u.getId());
            return list != null && list.stream().anyMatch(c -> c != this);
        }

        /** IP của máy đang kết nối (không có port), để ghi vào lịch sử đăng nhập. */
        private String clientIp() {
            java.net.InetAddress a = socket.getInetAddress();
            return a == null ? null : a.getHostAddress();
        }

        private Response fail(Request request, Throwable cause) {
            if (cause instanceof ServiceException) {
                return Response.error(request.id(), Response.ErrorKind.SERVICE, cause.getMessage());
            }
            LOG.log(Level.SEVERE, "Lỗi khi xử lý " + request.service() + "." + request.method(), cause);
            String message = cause instanceof com.chatsystem.common.db.DbException
                    ? cause.getMessage() : "Máy chủ gặp sự cố. Vui lòng thử lại sau.";
            return Response.error(request.id(), Response.ErrorKind.INTERNAL, message);
        }

        /**
         * Kiểm tra quyền trước khi gọi service. Ứng dụng là phía không đáng tin: người dùng có thể tự viết
         * ứng dụng khác nên máy chủ không được chỉ dựa vào việc giao diện ẩn nút.
         * <ul>
         *   <li>Chưa đăng nhập chỉ được đăng nhập, đăng ký và xin mật khẩu mới (quên mật khẩu);</li>
         *   <li>tài khoản vừa bị admin khoá chỉ còn được đăng xuất và heartbeat (heartbeat trả false);</li>
         *   <li>danh sách/thống kê của admin chỉ admin được gọi;</li>
         *   <li>hàm nhận mã người dùng của chính mình (heartbeat, logout, đổi mật khẩu, sửa hồ sơ)
         *       chỉ được dùng cho người đang đăng nhập trên kết nối này.</li>
         * </ul>
         */
        private void authorize(Request r) {
            String service = r.service();
            String method = r.method();
            if (AuthService.class.getName().equals(service)
                    && ("login".equals(method) || "register".equals(method) || "resetPassword".equals(method))) {
                return;
            }
            User u = user;
            if (u == null) {
                throw new ServiceException("Bạn chưa đăng nhập.");
            }
            if (locked && !(AuthService.class.getName().equals(service)
                    && ("logout".equals(method) || "heartbeat".equals(method)))) {
                throw new ServiceException("Tài khoản của bạn đã bị khoá.");
            }
            boolean adminOnly = AdminUserService.class.getName().equals(service)
                    || StatsService.class.getName().equals(service)
                    || (GroupService.class.getName().equals(service) && "listGroups".equals(method))
                    || (UserService.class.getName().equals(service) && "setLocked".equals(method));
            if (adminOnly && u.getRole() != User.Role.ADMIN) {
                throw new ServiceException("Bạn không có quyền thực hiện thao tác này.");
            }
            boolean selfOnly = AuthService.class.getName().equals(service)
                    && ("heartbeat".equals(method) || "logout".equals(method) || "changePassword".equals(method));
            if (selfOnly && !(r.args().length > 0 && r.args()[0] instanceof Integer id && id == u.getId())) {
                throw new ServiceException("Bạn không có quyền thực hiện thao tác này.");
            }
            if (UserService.class.getName().equals(service) && "updateProfile".equals(method)
                    && !(r.args().length > 0 && r.args()[0] instanceof Integer id && id == u.getId())) {
                throw new ServiceException("Bạn không có quyền thực hiện thao tác này.");
            }
        }

        /**
         * Trước khi gửi xuống ứng dụng: bỏ mật khẩu băm của mọi người dùng trong kết quả, và bỏ khoá bí mật
         * đã mã hoá của người khác (chỉ chủ tài khoản mới nhận khoá của mình).
         */
        private Object sanitize(Object result) {
            User self = user;
            if (result instanceof User u) {
                return forViewer(u, self);
            }
            if (result instanceof FriendRequest fr) {
                if (fr.getSender() != null) {
                    fr.setSender(forViewer(fr.getSender(), self));
                }
                return fr;
            }
            if (result instanceof List<?> list && !list.isEmpty()
                    && (list.get(0) instanceof User || list.get(0) instanceof FriendRequest)) {
                List<Object> cleaned = new ArrayList<>(list.size());
                for (Object item : list) {
                    cleaned.add(sanitize(item));
                }
                return cleaned;
            }
            return result;
        }

        private User forViewer(User u, User self) {
            return self != null && self.getId() == u.getId() ? u.withoutSecrets() : u.forOthers();
        }

        /** Gắn/gỡ người dùng của kết nối khi đăng nhập/đăng xuất; không gửi mật khẩu băm xuống ứng dụng. */
        private Object afterCall(Request request, Object result) {
            if (!AuthService.class.getName().equals(request.service())) {
                return result;
            }
            if ("login".equals(request.method()) && result instanceof User u) {
                attach(u);
                return u.withoutSecrets();
            }
            if ("register".equals(request.method()) && result instanceof User u) {
                return u.withoutSecrets();
            }
            if ("logout".equals(request.method())) {
                detach();
            }
            return result;
        }

        private void attach(User u) {
            detach();
            user = u;
            locked = false;   // đăng nhập lại được nghĩa là đã mở khoá
            byUser.computeIfAbsent(u.getId(), k -> new CopyOnWriteArrayList<>()).add(this);
            listener.userConnected(u.getId());
        }

        private void detach() {
            User u = user;
            if (u == null) {
                return;
            }
            user = null;
            CopyOnWriteArrayList<Connection> list = byUser.get(u.getId());
            if (list != null) {
                list.remove(this);
                if (list.isEmpty()) {
                    byUser.remove(u.getId());
                    listener.userDisconnected(u.getId());
                }
            }
        }

        private Method find(Request request) {
            try {
                Class<?> type = Class.forName(request.service());
                for (Method m : type.getMethods()) {
                    if (m.getName().equals(request.method())
                            && Arrays.equals(typeNames(m), request.paramTypes())
                            && m.getParameterCount() == request.args().length) {
                        return m;
                    }
                }
            } catch (ClassNotFoundException ignored) {
                // trả null bên dưới
            }
            return null;
        }

        private String[] typeNames(Method m) {
            return Arrays.stream(m.getParameterTypes()).map(Class::getName).toArray(String[]::new);
        }
    }
}
