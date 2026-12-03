package com.cdg.freelance;

import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.identity.security.JwtService;
import com.cdg.freelance.identity.security.UserPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private JwtService serviceWithSecret(String secret) {
        JwtService service = new JwtService();
        ReflectionTestUtils.setField(service, "secretKey", secret);
        ReflectionTestUtils.setField(service, "jwtExpiration", 60_000L);
        return service;
    }

    @Test
    @DisplayName("Un jeton émis par identity est lisible par un autre service partageant le secret")
    void tokenIsReadableByAnotherServiceWithSameSecret() {
        String secret = "shared-secret-key-at-least-32-bytes-long";
        String token = serviceWithSecret(secret).generateToken(4L, "mehdi@cdg.ma", "FREELANCE", "TAZI", "Mehdi");

        UserPrincipal principal = serviceWithSecret(secret).parse(token).orElseThrow();

        assertEquals(4L, principal.getId());
        assertEquals(Role.FREELANCE, principal.getRole());
        assertEquals("mehdi@cdg.ma", principal.getUsername());
    }

    @Test
    @DisplayName("Un jeton signé avec un autre secret est rejeté")
    void tokenWithDifferentSecretIsRejected() {
        String token = serviceWithSecret("first-secret-key-at-least-32-bytes-long")
                .generateToken(1L, "a@cdg.ma", "ADMIN", "A", "B");

        Optional<UserPrincipal> parsed = serviceWithSecret("other-secret-key-at-least-32-bytes-long!").parse(token);

        assertTrue(parsed.isEmpty());
    }
}
