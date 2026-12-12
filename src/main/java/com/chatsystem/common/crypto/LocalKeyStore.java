package com.chatsystem.common.crypto;

import com.chatsystem.common.config.AppConfig;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyPair;
import java.util.Locale;
import java.util.Optional;
import java.util.Properties;

/**
 * Nơi giữ cặp khoá RSA của người dùng <b>trên máy của họ</b>. Khoá bí mật không bao giờ gửi lên máy chủ.
 *
 * <p>Mỗi tài khoản 1 file {@code <thư mục>/<tên đăng nhập>.key} (2 dòng {@code public=}, {@code private=}, Base64),
 * nên 2 tài khoản dùng chung 1 máy (khi kiểm thử) không lẫn khoá. Thư mục mặc định là
 * {@code <thư mục nhà>/.chatsystem/keys}; đổi bằng khoá {@code crypto.key.dir} trong file cấu hình.
 * Trên Linux / macOS file chỉ chủ máy đọc được (quyền 600).
 *
 * <p>Mất file này (cài lại máy, đăng nhập máy khác) thì {@code GroupCrypto.ensureKeyPair} tạo cặp khoá mới,
 * máy chủ đổi khoá các nhóm mã hoá của mình: đọc được tin mới, tin mã hoá cũ thì không (giống Facebook khi mất mã PIN).
 */
public final class LocalKeyStore {

    public static final String DIR_KEY = "crypto.key.dir";

    private LocalKeyStore() {
    }

    /** Thư mục chứa file khoá. */
    public static Path directory() {
        String custom = AppConfig.get(DIR_KEY);
        if (custom != null && !custom.isBlank()) {
            return Path.of(custom.trim());
        }
        return Path.of(System.getProperty("user.home"), ".chatsystem", "keys");
    }

    /** Cặp khoá đã lưu của {@code username}; rỗng nếu chưa có hoặc file hỏng. */
    public static Optional<KeyPair> load(String username) {
        Path file = fileOf(username);
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        Properties p = new Properties();
        try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            p.load(r);
            return Optional.of(new KeyPair(
                    CryptoUtil.publicKeyFromBase64(p.getProperty("public")),
                    CryptoUtil.privateKeyFromBase64(p.getProperty("private"))));
        } catch (IOException | CryptoUtil.CryptoException e) {
            return Optional.empty();
        }
    }

    /** Ghi cặp khoá của {@code username} (ghi file tạm rồi đổi tên, để không bao giờ còn file ghi dở). */
    public static void save(String username, KeyPair pair) {
        Path file = fileOf(username);
        try {
            Files.createDirectories(file.getParent());
            Path tmp = Files.createTempFile(file.getParent(), "key", ".tmp");
            restrict(tmp);
            Properties p = new Properties();
            p.setProperty("username", username);
            p.setProperty("public", CryptoUtil.publicKeyToBase64(pair.getPublic()));
            p.setProperty("private", CryptoUtil.privateKeyToBase64(pair.getPrivate()));
            try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
                p.store(w, "Chat System - khoa ma hoa nhom cua " + username + ". KHONG chia se file nay.");
            }
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            throw new CryptoUtil.CryptoException("Không lưu được khoá vào " + file, e);
        }
    }

    private static Path fileOf(String username) {
        // Chỉ giữ ký tự an toàn cho tên file (tên đăng nhập không phân biệt hoa thường).
        String safe = username.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9._-]", "_");
        return directory().resolve(safe + ".key");
    }

    private static void restrict(Path file) {
        try {
            Files.setPosixFilePermissions(file, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException | IOException ignored) {
            // Windows: không có quyền POSIX, file nằm trong thư mục của người dùng.
        }
    }
}
