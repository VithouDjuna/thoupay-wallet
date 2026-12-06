package io.github.vithoudjuna.backend.identity.controller;

import io.github.vithoudjuna.backend.identity.MeRecord;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
class MeController {
    @GetMapping
    ResponseEntity<MeRecord> me(JwtAuthenticationToken jwtAuthenticationToken) {
        return ResponseEntity.ok(MeRecord.from(jwtAuthenticationToken));
    }
}
