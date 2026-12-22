package fh.server.service;

import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;

/** 编码占 48 个字符，适配原 patient.pwd VARCHAR(50)。旧演示库仍可登录，改密后写入新格式。 */
public final class PatientPassword {
    private static final String PREFIX = "$fm1$";
    private static final SecureRandom RANDOM = new SecureRandom();

    private PatientPassword() { }

    public static String encode(String password) throws Exception {
        byte[] data = new byte[32];
        RANDOM.nextBytes(data);
        byte[] digest = derive(password, Arrays.copyOf(data, 16));
        System.arraycopy(digest, 0, data, 16, 16);
        return PREFIX + Base64.getEncoder().withoutPadding().encodeToString(data);
    }

    public static boolean matches(String stored, String input) throws Exception {
        if (stored == null || input == null) return false;
        if (!stored.startsWith(PREFIX) || stored.length() != 48) return stored.equals(input);
        try {
            byte[] data = Base64.getDecoder().decode(stored.substring(PREFIX.length()));
            return MessageDigest.isEqual(Arrays.copyOfRange(data, 16, 32), derive(input, Arrays.copyOf(data, 16)));
        } catch (IllegalArgumentException badFormat) {
            return false;
        }
    }

    private static byte[] derive(String password, byte[] salt) throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, 600000, 128);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }
}
