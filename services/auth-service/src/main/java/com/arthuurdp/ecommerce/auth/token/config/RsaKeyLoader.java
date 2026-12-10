package com.arthuurdp.ecommerce.auth.token.config;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

public final class RsaKeyLoader {
    private RsaKeyLoader() {
    }

    public static RSAPrivateKey loadPrivate(Path path) {
        byte[] der = readPem(path, "private");
        try {
            return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("JWT private key at " + path.toAbsolutePath() + " is not a PKCS#8 RSA key", e);
        }
    }

    public static RSAPublicKey loadPublic(Path path) {
        byte[] der = readPem(path, "public");
        try {
            return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("JWT public key at " + path.toAbsolutePath() + " is not an X.509 RSA key", e);
        }
    }

    private static byte[] readPem(Path path, String kind) {
        String pem;
        try {
            pem = Files.readString(path);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read JWT " + kind + " key at " + path.toAbsolutePath() + "; run scripts/generate-dev-keys.sh to create a dev key pair", e);
        }
        String base64 = pem.replaceAll("-----(BEGIN|END) [A-Z ]+-----", "").replaceAll("\\s", "");
        return Base64.getDecoder().decode(base64);
    }
}
