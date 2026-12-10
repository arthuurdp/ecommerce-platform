package com.arthuurdp.ecommerce.auth.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.util.Base64;

public final class TestKeys {

    private static final Path DIR = Path.of("target", "test-keys");
    private static final Path PRIVATE_KEY = DIR.resolve("jwt-private.pem");
    private static final Path PUBLIC_KEY = DIR.resolve("jwt-public.pem");

    private static KeyPair keyPair;
    private static KeyPair otherKeyPair;

    private TestKeys() {
    }

    public static synchronized Path privateKeyPath() {
        ensureWritten();
        return PRIVATE_KEY.toAbsolutePath();
    }

    public static synchronized Path publicKeyPath() {
        ensureWritten();
        return PUBLIC_KEY.toAbsolutePath();
    }

    public static synchronized KeyPair keyPair() {
        ensureWritten();
        return keyPair;
    }

    public static synchronized KeyPair otherKeyPair() {
        if (otherKeyPair == null) {
            otherKeyPair = generate();
        }
        return otherKeyPair;
    }

    private static void ensureWritten() {
        if (keyPair != null) {
            return;
        }
        keyPair = generate();
        try {
            Files.createDirectories(DIR);
            Files.writeString(PRIVATE_KEY, pem("PRIVATE KEY", keyPair.getPrivate().getEncoded()));
            Files.writeString(PUBLIC_KEY, pem("PUBLIC KEY", keyPair.getPublic().getEncoded()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static KeyPair generate() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String pem(String type, byte[] der) {
        String body = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der);
        return "-----BEGIN " + type + "-----\n" + body + "\n-----END " + type + "-----\n";
    }
}
