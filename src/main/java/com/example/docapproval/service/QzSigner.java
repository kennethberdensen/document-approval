package com.example.docapproval.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;

/** Signs QZ Tray requests on the server so that the private key never reaches the browser. */
@Component
public class QzSigner {

    private final String certificate;
    private final PrivateKey privateKey;

    public QzSigner(@Value("${app.qz.certificate}") String certificatePath,
                    @Value("${app.qz.private-key}") String keyPath) throws IOException, GeneralSecurityException {
        if (certificatePath.isBlank() || keyPath.isBlank()) {
            certificate = null;
            privateKey = null;
            return;
        }
        certificate = Files.readString(Path.of(certificatePath));
        String pem = Files.readString(Path.of(keyPath)).replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        privateKey = KeyFactory.getInstance("RSA")
                .generatePrivate(new PKCS8EncodedKeySpec(Base64.getDecoder().decode(pem)));
    }

    public boolean isConfigured() {
        return privateKey != null;
    }

    public String certificate() {
        return certificate;
    }

    public String sign(String message) {
        try {
            Signature signature = Signature.getInstance("SHA512withRSA");
            signature.initSign(privateKey);
            signature.update(message.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot sign", e);
        }
    }
}
