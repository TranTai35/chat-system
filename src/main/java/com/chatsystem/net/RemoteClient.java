package com.chatsystem.net;

import com.chatsystem.common.db.DbException;
import com.chatsystem.service.ServiceException;

import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.Socket;
import java.util.Optional;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Đầu ứng dụng của kênh socket: một kết nối TCP tới server, dùng chung cho mọi service.
 *
 * <p>{@link #proxy(Class)} trả về đối tượng "giả" cài đặt interface service: mỗi lần màn hình gọi hàm,
 * proxy đóng gói thành {@link Request}, gửi lên server rồi đợi {@link Response}. Màn hình không biết có mạng.
 * Một luồng đọc riêng nhận cả {@link Response} lẫn {@link PushEvent} do server đẩy xuống.
 */
public final class RemoteClient implements AutoCloseable {

    private static final long CALL_TIMEOUT_SECONDS = 30;

    private final Socket socket;
    private final ObjectOutputStream out;
    private final ObjectInputStream in;
    private final AtomicLong nextId = new AtomicLong(1);
    private final Map<Long, CompletableFuture<Response>> pending = new ConcurrentHashMap<>();
    private final CopyOnWriteArrayList<Consumer<PushEvent>> pushListeners = new CopyOnWriteArrayList<>();
    private volatile boolean closed;

    public RemoteClient(String host, int port) throws IOException {
        this.socket = new Socket(host, port);
        this.socket.setTcpNoDelay(true);
        this.socket.setKeepAlive(true);
        this.out = Wire.out(socket.getOutputStream());
        this.in = Wire.in(socket.getInputStream());
        Thread reader = new Thread(this::readLoop, "remote-client-reader");
        reader.setDaemon(true);
        reader.start();
    }

    /** Đăng ký nhận sự kiện server đẩy xuống. Hàm được gọi ở luồng đọc, không phải luồng Swing. */
    public void addPushListener(Consumer<PushEvent> listener) {
        pushListeners.add(listener);
    }

    public void removePushListener(Consumer<PushEvent> listener) {
        pushListeners.remove(listener);
    }

    public boolean isConnected() {
        return !closed && socket.isConnected() && !socket.isClosed();
    }

    @SuppressWarnings("unchecked")
    public <T> T proxy(Class<T> serviceInterface) {
        InvocationHandler handler = (p, method, args) -> {
            if (method.getDeclaringClass() == Object.class) {
                return switch (method.getName()) {
                    case "toString" -> "RemoteProxy[" + serviceInterface.getSimpleName() + "]";
                    case "hashCode" -> System.identityHashCode(p);
                    case "equals" -> p == args[0];
                    default -> null;
                };
            }
            return call(serviceInterface, method, args);
        };
        return (T) Proxy.newProxyInstance(serviceInterface.getClassLoader(), new Class<?>[] {serviceInterface}, handler);
    }

    private Object call(Class<?> service, Method method, Object[] args) {
        String[] types = new String[method.getParameterCount()];
        for (int i = 0; i < types.length; i++) {
            types[i] = method.getParameterTypes()[i].getName();
        }
        long id = nextId.getAndIncrement();
        Request request = new Request(id, service.getName(), method.getName(), types,
                args == null ? new Object[0] : args);

        CompletableFuture<Response> future = new CompletableFuture<>();
        pending.put(id, future);
        try {
            if (closed) {
                throw new IOException("Đã đóng kết nối");
            }
            synchronized (out) {
                out.writeObject(request);
                out.flush();
                out.reset();
            }
            Response response = future.get(CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS);
            return unwrap(response, method);
        } catch (IOException e) {
            close();
            throw new DbException("Mất kết nối tới máy chủ. Hãy kiểm tra máy chủ rồi mở lại ứng dụng.", e);
        } catch (TimeoutException e) {
            throw new DbException("Máy chủ không phản hồi kịp. Vui lòng thử lại.", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new DbException("Thao tác bị ngắt.", e);
        } catch (ExecutionException e) {
            throw new DbException("Mất kết nối tới máy chủ. Hãy kiểm tra máy chủ rồi mở lại ứng dụng.", e);
        } finally {
            pending.remove(id);
        }
    }

    private static Object unwrap(Response response, Method method) {
        if (response.isError()) {
            if (response.errorKind() == Response.ErrorKind.SERVICE) {
                throw new ServiceException(response.errorMessage());
            }
            throw new DbException(response.errorMessage(), null);
        }
        Object result = response.result();
        if (result instanceof OptionalValue ov) {
            return ov.toOptional();
        }
        if (result == null && method.getReturnType() == Optional.class) {
            return Optional.empty();
        }
        return result;
    }

    private void readLoop() {
        try {
            while (!closed) {
                Object message = in.readObject();
                if (message instanceof Response response) {
                    CompletableFuture<Response> future = pending.get(response.id());
                    if (future != null) {
                        future.complete(response);
                    }
                } else if (message instanceof PushEvent event) {
                    for (Consumer<PushEvent> listener : pushListeners) {
                        try {
                            listener.accept(event);
                        } catch (RuntimeException ignored) {
                            // một nơi nhận lỗi không được làm hỏng luồng đọc
                        }
                    }
                }
            }
        } catch (IOException | ClassNotFoundException e) {
            // server đóng hoặc mất mạng: báo cho mọi lời gọi đang đợi
        } finally {
            closed = true;
            for (CompletableFuture<Response> future : pending.values()) {
                future.completeExceptionally(new IOException("Mất kết nối"));
            }
        }
    }

    @Override
    public void close() {
        closed = true;
        try {
            socket.close();
        } catch (IOException ignored) {
            // đã đóng
        }
    }
}
