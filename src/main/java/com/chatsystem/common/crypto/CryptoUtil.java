package com.chatsystem.common.crypto;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.OAEPParameterSpec;
import javax.crypto.spec.PSource;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.security.spec.MGF1ParameterSpec;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Các hàm mã hoá dùng chung cho nhóm mã hoá đầu cuối (chỉ dùng thư viện có sẵn của Java, không thêm vào pom.xml).
 * <ul>
 *   <li>Mỗi người dùng có 1 cặp khoá <b>RSA 2048</b>: khoá công khai lưu ở {@code users.public_key},
 *       khoá bí mật chỉ nằm ở máy người dùng ({@link LocalKeyStore}).</li>
 *   <li>Mỗi phiên bản khoá của nhóm là 1 khoá <b>AES 256</b>. Tin nhắn mã hoá bằng <b>AES-GCM</b>
 *       (IV 12 byte ngẫu nhiên cho mỗi tin, có kiểm tra toàn vẹn: sửa 1 byte bản mã là giải mã báo lỗi).</li>
 *   <li>Khoá AES của nhóm được "bọc" (wrap) bằng khoá công khai của từng thành viên bằng <b>RSA-OAEP (SHA-256)</b>
 *       và lưu vào {@code group_keys}; chỉ người có khoá bí mật tương ứng mới mở được.</li>
 * </ul>
 * Mọi khoá / bản mã / IV đều đổi sang chuỗi Base64 để lưu vào cột TEXT / VARCHAR.
 * Lỗi mã hoá ném {@link CryptoException} (unchecked).
 */
public final class CryptoUtil {

    private static final String RSA = "RSA";
    private static final int RSA_BITS = 2048;
    private static final String RSA_OAEP = "RSA/ECB/OAEPPadding";
    private static final OAEPParameterSpec OAEP_SHA256 = new OAEPParameterSpec(
            "SHA-256", "MGF1", MGF1ParameterSpec.SHA256, PSource.PSpecified.DEFAULT);

    private static final String AES = "AES";
    private static final int AES_BITS = 256;
    private static final String AES_GCM = "AES/GCM/NoPadding";
    /** Độ dài IV khuyến nghị cho GCM (12 byte, Base64 = 16 ký tự, vừa cột {@code messages.iv VARCHAR(32)}). */
    public static final int GCM_IV_BYTES = 12;
    private static final int GCM_TAG_BITS = 128;

    private static final SecureRandom RANDOM = new SecureRandom();

    private CryptoUtil() {
    }

    /** Bản mã và IV (đều Base64) của 1 tin nhắn. */
    public record EncryptedText(String cipherText, String iv) {
    }

    // ------------------------------------------------------------------ RSA: cặp khoá của người dùng

    /** Sinh cặp khoá RSA 2048 mới. */
    public static KeyPair generateRsaKeyPair() {
        try {
            KeyPairGenerator gen = KeyPairGenerator.getInstance(RSA);
            gen.initialize(RSA_BITS, RANDOM);
            return gen.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Không tạo được cặp khoá RSA", e);
        }
    }

    /** Khoá công khai sang Base64 (dạng X.509), để lưu vào {@code users.public_key}. */
    public static String publicKeyToBase64(PublicKey key) {
        return b64(key.getEncoded());
    }

    /** Đọc khoá công khai từ Base64; chuỗi không phải khoá RSA hợp lệ thì ném {@link CryptoException}. */
    public static PublicKey publicKeyFromBase64(String base64) {
        try {
            return KeyFactory.getInstance(RSA).generatePublic(new X509EncodedKeySpec(unb64(base64)));
        } catch (GeneralSecurityException | IllegalArgumentException | NullPointerException e) {
            throw new CryptoException("Khoá công khai không hợp lệ", e);
        }
    }

    /** Khoá bí mật sang Base64 (dạng PKCS#8), chỉ để lưu ở máy người dùng. */
    public static String privateKeyToBase64(PrivateKey key) {
        return b64(key.getEncoded());
    }

    public static PrivateKey privateKeyFromBase64(String base64) {
        try {
            return KeyFactory.getInstance(RSA).generatePrivate(new PKCS8EncodedKeySpec(unb64(base64)));
        } catch (GeneralSecurityException | IllegalArgumentException | NullPointerException e) {
            throw new CryptoException("Khoá bí mật không hợp lệ", e);
        }
    }

    // ------------------------------------------------------------------ AES: khoá nhóm

    /** Sinh khoá AES 256 mới cho 1 phiên bản khoá của nhóm. */
    public static SecretKey newAesKey() {
        try {
            KeyGenerator gen = KeyGenerator.getInstance(AES);
            gen.init(AES_BITS, RANDOM);
            return gen.generateKey();
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Không tạo được khoá AES", e);
        }
    }

    /** Bọc khoá AES bằng khoá công khai RSA của một thành viên (RSA-OAEP SHA-256), trả về Base64. */
    public static String wrapKey(SecretKey aesKey, PublicKey publicKey) {
        try {
            Cipher cipher = Cipher.getInstance(RSA_OAEP);
            cipher.init(Cipher.ENCRYPT_MODE, publicKey, OAEP_SHA256, RANDOM);
            return b64(cipher.doFinal(aesKey.getEncoded()));
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Không bọc được khoá nhóm", e);
        }
    }

    /** Mở khoá AES đã bọc bằng khoá bí mật của mình. Không phải khoá của mình thì ném {@link CryptoException}. */
    public static SecretKey unwrapKey(String wrappedBase64, PrivateKey privateKey) {
        try {
            Cipher cipher = Cipher.getInstance(RSA_OAEP);
            cipher.init(Cipher.DECRYPT_MODE, privateKey, OAEP_SHA256);
            return new SecretKeySpec(cipher.doFinal(unb64(wrappedBase64)), AES);
        } catch (GeneralSecurityException | IllegalArgumentException | NullPointerException e) {
            throw new CryptoException("Không mở được khoá nhóm", e);
        }
    }

    // ------------------------------------------------------------------ AES-GCM: tin nhắn

    /**
     * Mã hoá 1 tin nhắn bằng AES-GCM với IV ngẫu nhiên.
     *
     * @param aad dữ liệu đi kèm được xác thực nhưng không mã hoá (ví dụ "id nhóm:phiên bản khoá"),
     *            để bản mã của nhóm này không dán sang nhóm khác được; {@code null} = không dùng
     */
    public static EncryptedText encrypt(SecretKey key, String plainText, String aad) {
        try {
            byte[] iv = new byte[GCM_IV_BYTES];
            RANDOM.nextBytes(iv);
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, iv));
            if (aad != null) {
                cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            }
            byte[] out = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));
            return new EncryptedText(b64(out), b64(iv));
        } catch (GeneralSecurityException e) {
            throw new CryptoException("Không mã hoá được tin nhắn", e);
        }
    }

    /** Giải mã tin AES-GCM; sai khoá, sai {@code aad} hoặc bản mã bị sửa thì ném {@link CryptoException}. */
    public static String decrypt(SecretKey key, String cipherText, String iv, String aad) {
        try {
            Cipher cipher = Cipher.getInstance(AES_GCM);
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(GCM_TAG_BITS, unb64(iv)));
            if (aad != null) {
                cipher.updateAAD(aad.getBytes(StandardCharsets.UTF_8));
            }
            return new String(cipher.doFinal(unb64(cipherText)), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException | NullPointerException e) {
            throw new CryptoException("Không giải mã được tin nhắn", e);
        }
    }

    /** Chuỗi "aad" chuẩn cho tin của nhóm: gắn bản mã với đúng nhóm và đúng phiên bản khoá. */
    public static String groupAad(int conversationId, int keyVersion) {
        return "group:" + conversationId + ":v" + keyVersion;
    }

    // ------------------------------------------------------------------ Base64

    /** Chuỗi có phải Base64 hợp lệ và giải ra đúng {@code bytes} byte không (bytes < 0: không kiểm độ dài). */
    public static boolean isBase64(String s, int bytes) {
        if (s == null || s.isEmpty()) {
            return false;
        }
        try {
            byte[] raw = unb64(s);
            return bytes < 0 || raw.length == bytes;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private static String b64(byte[] bytes) {
        return Base64.getEncoder().encodeToString(bytes);
    }

    private static byte[] unb64(String s) {
        return Base64.getDecoder().decode(s);
    }

    /** Lỗi khi mã hoá / giải mã (sai khoá, dữ liệu hỏng...). */
    public static class CryptoException extends RuntimeException {
        private static final long serialVersionUID = 1L;

        public CryptoException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
