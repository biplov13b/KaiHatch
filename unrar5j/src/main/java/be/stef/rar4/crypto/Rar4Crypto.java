/*
 * Copyright 2025 Stephane Bury
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * Modified from unrar5j 3.0.1: Unicode and long passwords, faster key setup, returns the key instead of a cipher.
 */
package be.stef.rar4.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/**
 * RAR4 AES-128 CBC key derivation.
 *
 * <p>Key derivation: the password (UTF-16LE) concatenated with an 8-byte salt
 * is hashed with SHA-1 iterated 0x40000 times. The AES key comes from the final
 * digest (with a byte-swap), and the IV is built from digest bytes sampled at
 * 16 checkpoints during the iteration.</p>
 *
 * @author Stef
 * @since 1.0
 */
public final class Rar4Crypto {

    private static final int HASH_ROUNDS = 0x40000;
    private static final int ROUNDS_PER_BLOCK = 64;

    private Rar4Crypto() {}

    /**
     * Derives the key and the initialization vector from a password and salt.
     *
     * @param password the archive password
     * @param salt     the 8-byte salt
     * @return the AES-128 key, followed by the IV
     */
    public static byte[][] deriveKeyAndIv(String password, byte[] salt) throws NoSuchAlgorithmException, CloneNotSupportedException {
        byte[] aesInit = new byte[16];
        byte[] aesKey  = new byte[16];

        /* The key is made from the UTF-16LE password followed by the salt. */
        byte[] pwd = password.getBytes(StandardCharsets.UTF_16LE);
        byte[] rawPsw = Arrays.copyOf(pwd, pwd.length + 8);
        System.arraycopy(salt, 0, rawPsw, pwd.length, 8);
        long hashed = 0;

        MessageDigest sha = MessageDigest.getInstance("SHA-1");
        final int xh = HASH_ROUNDS / 16;

        /* Hashing 64 rounds per call is much faster on Android, where each call crosses into native code. */
        final int roundLen = rawPsw.length + 3;
        final boolean inBlocks = rawPsw.length <= 64;
        byte[] block = new byte[inBlocks ? roundLen * ROUNDS_PER_BLOCK : 0];
        for (int i = 0; inBlocks && i < ROUNDS_PER_BLOCK; i++) System.arraycopy(rawPsw, 0, block, i * roundLen, rawPsw.length);
        for (int i = 0; inBlocks && i < HASH_ROUNDS; i += ROUNDS_PER_BLOCK) {
            for (int j = 0, p = rawPsw.length; j < ROUNDS_PER_BLOCK; j++, p += roundLen) {
                block[p] = (byte) (i + j);
                block[p + 1] = (byte) ((i + j) >>> 8);
                block[p + 2] = (byte) ((i + j) >>> 16);
            }
            int done = 0;
            if (i % xh == 0) {
                sha.update(block, 0, roundLen);
                aesInit[i / xh] = ((MessageDigest) sha.clone()).digest()[19];
                done = roundLen;
            }
            sha.update(block, done, block.length - done);
        }

        for (int i = 0; !inBlocks && i < HASH_ROUNDS; i++) {
            sha.update(rawPsw);
            scrambleLikeRar3(rawPsw, (int) (hashed & 63));
            hashed += rawPsw.length + 3;
            sha.update((byte) i);
            sha.update((byte) (i >>> 8));
            sha.update((byte) (i >>> 16));
            if (i % xh == 0) {
                MessageDigest clone = (MessageDigest) sha.clone();
                byte[] d = clone.digest();
                aesInit[i / xh] = d[19];
            }
        }
        byte[] digest = sha.digest();
        for (int i = 0; i < 4; i++) {
            for (int j = 0; j < 4; j++) {
                aesKey[i * 4 + j] = (byte) (((digest[i * 4] * 0x1000000) & 0xff000000
                        | ((digest[i * 4 + 1] * 0x10000) & 0xff0000)
                        | ((digest[i * 4 + 2] * 0x100) & 0xff00)
                        |  (digest[i * 4 + 3] & 0xff)) >>> (j * 8));
            }
        }

        return new byte[][] { aesKey, aesInit };
    }

    /**
     * RAR 3 and 4 hash with a SHA-1 that overwrites its input: every whole
     * 64-byte block taken straight from the buffer is replaced by the last 16
     * words of its message schedule, stored little-endian. Only passwords
     * longer than 28 characters reach a second block, and their keys depend on it.
     *
     * @param data     password and salt, just hashed
     * @param buffered bytes waiting in the hash before data was added
     */
    private static void scrambleLikeRar3(byte[] data, int buffered) {
        int[] w = new int[16];
        for (int pos = 64 - buffered; pos + 64 <= data.length; pos += 64) {
            for (int i = 0; i < 16; i++) {
                int p = pos + i * 4;
                w[i] = (data[p] & 0xFF) << 24 | (data[p + 1] & 0xFF) << 16 | (data[p + 2] & 0xFF) << 8 | (data[p + 3] & 0xFF);
            }
            for (int t = 16; t < 80; t++) {
                w[t & 15] = Integer.rotateLeft(w[(t - 3) & 15] ^ w[(t - 8) & 15] ^ w[(t - 14) & 15] ^ w[t & 15], 1);
            }
            for (int i = 0; i < 16; i++) {
                int p = pos + i * 4;
                data[p] = (byte) w[i];
                data[p + 1] = (byte) (w[i] >>> 8);
                data[p + 2] = (byte) (w[i] >>> 16);
                data[p + 3] = (byte) (w[i] >>> 24);
            }
        }
    }
}
