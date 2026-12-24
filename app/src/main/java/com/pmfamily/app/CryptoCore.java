package com.pmfamily.app;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * All encryption maths of PM Family in one small file, using only standard Java classes.
 * No home-made algorithms: AES-256-GCM for encryption, HMAC-SHA256 (HKDF) for key derivation.
 * Blob format: 12 random bytes (nonce) followed by the AES-GCM output (ciphertext + 16 byte tag).
 */
public final class CryptoCore {
    private static final SecureRandom RNG = new SecureRandom();
    // 32 letters and digits, without 0 O 1 I so a code written on paper is easy to read back.
    private static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    public static final int CODE_LENGTH = 24; // 24 x 5 bits = 120 bits

    private CryptoCore() {}

    public static byte[] randomBytes(int n) {
        byte[] b = new byte[n];
        RNG.nextBytes(b);
        return b;
    }

    public static byte[] encrypt(byte[] key, byte[] plain, byte[] aad) throws GeneralSecurityException {
        byte[] iv = randomBytes(12);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        if (aad != null) c.updateAAD(aad);
        byte[] ct = c.doFinal(plain);
        byte[] out = new byte[12 + ct.length];
        System.arraycopy(iv, 0, out, 0, 12);
        System.arraycopy(ct, 0, out, 12, ct.length);
        return out;
    }

    public static byte[] decrypt(byte[] key, byte[] blob, byte[] aad) throws GeneralSecurityException {
        if (blob == null || blob.length < 12 + 16) throw new GeneralSecurityException("blob too short");
        byte[] iv = Arrays.copyOfRange(blob, 0, 12);
        byte[] ct = Arrays.copyOfRange(blob, 12, blob.length);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, iv));
        if (aad != null) c.updateAAD(aad);
        return c.doFinal(ct);
    }

    private static byte[] hmac(byte[] key, byte[]... parts) throws GeneralSecurityException {
        Mac m = Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(key.length == 0 ? new byte[32] : key, "HmacSHA256"));
        for (byte[] p : parts) m.update(p);
        return m.doFinal();
    }

    /** HKDF (RFC 5869) with SHA-256. */
    public static byte[] hkdf(byte[] ikm, byte[] salt, byte[] info, int length) throws GeneralSecurityException {
        byte[] prk = hmac(salt == null || salt.length == 0 ? new byte[32] : salt, ikm);
        byte[] out = new byte[length];
        byte[] t = new byte[0];
        int pos = 0;
        for (int i = 1; pos < length; i++) {
            t = hmac(prk, t, info, new byte[]{(byte) i});
            int n = Math.min(t.length, length - pos);
            System.arraycopy(t, 0, out, pos, n);
            pos += n;
        }
        return out;
    }

    /** A new random recovery code: 24 characters, no spaces or dashes. */
    public static String newRecoveryCode() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < CODE_LENGTH; i++) sb.append(ALPHABET.charAt(RNG.nextInt(32)));
        return sb.toString();
    }

    /** XXXX-XXXX-XXXX-XXXX-XXXX-XXXX for showing on screen and writing on paper. */
    public static String formatCode(String code) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < code.length(); i++) {
            if (i > 0 && i % 4 == 0) sb.append('-');
            sb.append(code.charAt(i));
        }
        return sb.toString();
    }

    /** Cleans what the person typed. Returns null if it is not a valid 24 character code. */
    public static String normalizeCode(String input) {
        if (input == null) return null;
        StringBuilder sb = new StringBuilder();
        String up = input.toUpperCase(java.util.Locale.ROOT);
        for (int i = 0; i < up.length(); i++) {
            char ch = up.charAt(i);
            if (ALPHABET.indexOf(ch) >= 0) sb.append(ch);
            else if (ch == '-' || ch == ' ') continue;
            else return null;
        }
        return sb.length() == CODE_LENGTH ? sb.toString() : null;
    }

    /** The key that opens the recovery copy of the account key. Needs both the code and the user id. */
    public static byte[] recoveryKey(String normalizedCode, String uid) throws GeneralSecurityException {
        return hkdf(normalizedCode.getBytes(StandardCharsets.US_ASCII),
                uid.getBytes(StandardCharsets.UTF_8),
                "pmfamily-recovery-v1".getBytes(StandardCharsets.US_ASCII), 32);
    }

    public static void wipe(byte[] b) {
        if (b != null) Arrays.fill(b, (byte) 0);
    }
}
