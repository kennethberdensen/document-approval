package com.example.docapproval;

import com.example.docapproval.service.QzSigner;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;

class QzSignerTest {

    @Test
    void signsWithTheConfiguredPrivateKey(@TempDir Path dir) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        KeyPair pair = generator.generateKeyPair(); // made fresh for this test, never stored in the project
        Path certificate = Files.writeString(dir.resolve("certificate.pem"), "certificate text");
        Path key = Files.writeString(dir.resolve("key.pem"), "-----BEGIN PRIVATE KEY-----\n"
                + Base64.getMimeEncoder().encodeToString(pair.getPrivate().getEncoded())
                + "\n-----END PRIVATE KEY-----\n");

        QzSigner signer = new QzSigner(certificate.toString(), key.toString());
        byte[] signature = Base64.getDecoder().decode(signer.sign("request to sign"));

        Signature check = Signature.getInstance("SHA512withRSA");
        check.initVerify(pair.getPublic());
        check.update("request to sign".getBytes(StandardCharsets.UTF_8));
        assertThat(check.verify(signature)).isTrue();
        assertThat(signer.certificate()).isEqualTo("certificate text");
    }
}
