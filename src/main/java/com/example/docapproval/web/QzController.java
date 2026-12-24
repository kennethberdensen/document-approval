package com.example.docapproval.web;

import com.example.docapproval.service.QzSigner;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** Both endpoints require a session, and signing also requires the CSRF token. */
@RestController
public class QzController {

    private final QzSigner signer;

    public QzController(QzSigner signer) {
        this.signer = signer;
    }

    @GetMapping(value = "/qz/certificate", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> certificate() {
        return signer.isConfigured() ? ResponseEntity.ok(signer.certificate()) : ResponseEntity.notFound().build();
    }

    @PostMapping(value = "/qz/sign", consumes = MediaType.TEXT_PLAIN_VALUE, produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> sign(@RequestBody String message) {
        if (!signer.isConfigured()) {
            return ResponseEntity.notFound().build();
        }
        return message.length() > 4096 ? ResponseEntity.badRequest().build() : ResponseEntity.ok(signer.sign(message));
    }
}
