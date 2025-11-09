package co.edu.javeriana.prestamos.controller;

import co.edu.javeriana.prestamos.exception.AuthException;
import co.edu.javeriana.prestamos.model.PasswordResetToken;
import co.edu.javeriana.prestamos.model.RefreshToken;
import co.edu.javeriana.prestamos.model.Usuario;
import co.edu.javeriana.prestamos.repository.UsuarioRepository;
import co.edu.javeriana.prestamos.service.TokenService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthExtraController {

    @Autowired
    private TokenService tokenService;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @PostMapping("/refresh-token")
    public ResponseEntity<?> refreshToken(@RequestBody Map<String,String> body) {
        String refreshToken = body.get("refreshToken");
        if (refreshToken == null || refreshToken.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("error","refreshToken requerido"));
        }
        RefreshToken rt = tokenService.findByToken(refreshToken);
        if (rt == null || rt.isRevoked() || rt.getExpiresAt().isBefore(Instant.now())) {
            throw new AuthException("Refresh token inválido o expirado");
        }
        String newAccess = tokenService.generateAccessTokenForUser(rt.getUsuario());
        return ResponseEntity.ok(Map.of("accessToken", newAccess));
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestBody Map<String,String> body) {
        String refreshToken = body.get("refreshToken");
        if (refreshToken != null && !refreshToken.isBlank()) {
            RefreshToken rt = tokenService.findByToken(refreshToken);
            if (rt != null) tokenService.revokeRefreshToken(rt);
        }
        return ResponseEntity.ok(Map.of("mensaje","Logout exitoso"));
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<?> forgotPassword(@RequestBody Map<String,String> body) {
        String email = body.get("email");
        if (email==null || email.isBlank()) return ResponseEntity.badRequest().body(Map.of("error","email requerido"));
        Usuario u = usuarioRepository.findByUsername(email).orElse(null);
        if (u==null) return ResponseEntity.ok(Map.of("mensaje","Si el email existe, se envió un enlace de recuperación")); // avoid leaking
        PasswordResetToken pr = tokenService.createPasswordResetToken(u);
        // For prototype: return token in response (so Postman tests work). In production, send email.
        return ResponseEntity.ok(Map.of("mensaje","Token generado (para pruebas)", "resetToken", pr.getToken()));
    }

    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody Map<String,String> body) {
        String token = body.get("token");
        String newPassword = body.get("newPassword");
        if (token==null || newPassword==null) return ResponseEntity.badRequest().body(Map.of("error","token y newPassword requeridos"));
        PasswordResetToken pr = tokenService.findPasswordResetToken(token);
        if (pr==null || pr.isUsed() || pr.getExpiresAt().isBefore(Instant.now())) {
            throw new AuthException("Token inválido o expirado");
        }
        Usuario u = pr.getUsuario();
        u.setPassword(passwordEncoder.encode(newPassword));
        usuarioRepository.save(u);
        tokenService.markPasswordResetUsed(pr);
        return ResponseEntity.ok(Map.of("mensaje","Contraseña actualizada"));
    }
}
