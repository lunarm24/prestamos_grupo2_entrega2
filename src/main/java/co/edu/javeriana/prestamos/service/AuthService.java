package co.edu.javeriana.prestamos.service;

import co.edu.javeriana.prestamos.dto.*;
import co.edu.javeriana.prestamos.exception.AuthException;
import co.edu.javeriana.prestamos.exception.ValidationException;
import co.edu.javeriana.prestamos.model.Usuario;
import co.edu.javeriana.prestamos.repository.UsuarioRepository;
import co.edu.javeriana.prestamos.security.CustomUserDetails;
import co.edu.javeriana.prestamos.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;

    /**
     * Registrar un nuevo usuario
     */
    @Transactional
    public AuthResponse register(RegisterRequest request) throws ValidationException {
        // Validar que el username no exista
        if (usuarioRepository.existsByUsername(request.getUsername())) {
            throw new ValidationException("El username ya está en uso");
        }
        
        // Validar que el email no exista
        if (request.getEmail() != null && usuarioRepository.existsByEmail(request.getEmail())) {
            throw new ValidationException("El email ya está registrado");
        }
        
        // Validar que la contraseña tenga al menos un número
        if (!request.getContrasena().matches(".*\\d.*")) {
            throw new ValidationException("La contraseña debe contener al menos un número");
        }
        
        // Validar tipo de usuario válido (1=Estudiante, 2=Bibliotecario, 3=Admin)
        if (request.getId_tipo_usuario() < 1 || request.getId_tipo_usuario() > 3) {
            throw new ValidationException("Tipo de usuario inválido");
        }
        
        // Crear nuevo usuario
        Usuario usuario = new Usuario();
        usuario.setNombre(request.getNombre());
        usuario.setUsername(request.getUsername());
        usuario.setEmail(request.getEmail());
        usuario.setContrasena(passwordEncoder.encode(request.getContrasena()));
        usuario.setId_tipo_usuario(request.getId_tipo_usuario());
        usuario.setId_estado_usuario(1); // Estado activo
        usuario.setIntentos_fallidos(0);
        
        // Guardar usuario
        Usuario usuarioGuardado = usuarioRepository.save(usuario);
        
        // Generar token JWT
        CustomUserDetails userDetails = new CustomUserDetails(usuarioGuardado);
        String token = jwtService.generateToken(userDetails);
        
        // Construir respuesta
        return AuthResponse.builder()
                .id_usuario(usuarioGuardado.getId_usuario())
                .token(token)
                .mensaje("Registro exitoso")
                .usuario_info(buildUserInfo(usuarioGuardado))
                .permisos(getPermisosArray(usuarioGuardado.getId_tipo_usuario()))
                .build();
    }

    /**
     * Iniciar sesión
     */
    @Transactional
    public AuthResponse login(LoginRequest request) throws AuthException {
        try {
            // Buscar usuario
            Usuario usuario = usuarioRepository.findByUsername(request.getUsername())
                    .orElseThrow(() -> new AuthException("Credenciales inválidas"));
            
            // Verificar si la cuenta está bloqueada
            if (usuario.getIntentos_fallidos() >= 5) {
                throw new AuthException("Cuenta bloqueada por múltiples intentos fallidos");
            }
            
            // Verificar si la cuenta está activa
            if (usuario.getId_estado_usuario() != 1) {
                throw new AuthException("Cuenta inactiva");
            }
            
            // Intentar autenticación
            try {
                Authentication authentication = authenticationManager.authenticate(
                        new UsernamePasswordAuthenticationToken(
                                request.getUsername(),
                                request.getContrasena()
                        )
                );
                
                // Resetear intentos fallidos
                usuario.setIntentos_fallidos(0);
                usuarioRepository.save(usuario);
                
                // Generar token
                CustomUserDetails userDetails = (CustomUserDetails) authentication.getPrincipal();
                String token = jwtService.generateToken(userDetails);
                
                // Construir respuesta
                return AuthResponse.builder()
                        .id_usuario(usuario.getId_usuario())
                        .token(token)
                        .mensaje("Login exitoso")
                        .usuario_info(buildUserInfo(usuario))
                        .permisos(getPermisosArray(usuario.getId_tipo_usuario()))
                        .build();
                        
            } catch (BadCredentialsException e) {
                // Incrementar intentos fallidos
                usuario.setIntentos_fallidos(usuario.getIntentos_fallidos() + 1);
                usuarioRepository.save(usuario);
                
                if (usuario.getIntentos_fallidos() >= 5) {
                    throw new AuthException("Cuenta bloqueada por múltiples intentos fallidos");
                }
                throw new AuthException("Credenciales inválidas. Intentos restantes: " + 
                        (5 - usuario.getIntentos_fallidos()));
            }
            
        } catch (AuthException e) {
            throw e;
        } catch (Exception e) {
            throw new AuthException("Error en el proceso de autenticación");
        }
    }

    /**
     * Construir información de usuario
     */
    private UserInfo buildUserInfo(Usuario usuario) {
        return UserInfo.builder()
                .id_usuario(usuario.getId_usuario())
                .nombre(usuario.getNombre())
                .username(usuario.getUsername())
                .email(usuario.getEmail())
                .id_tipo_usuario(usuario.getId_tipo_usuario())
                .tipo_usuario(getTipoUsuarioNombre(usuario.getId_tipo_usuario()))
                .build();
    }

    /**
     * Obtener nombre del tipo de usuario
     */
    private String getTipoUsuarioNombre(Integer tipoId) {
        switch (tipoId) {
            case 1:
                return "Estudiante";
            case 2:
                return "Bibliotecario";
            case 3:
                return "Admin";
            default:
                return "Estudiante";
        }
    }

    /**
     * Obtener array de permisos según tipo de usuario
     */
    private String[] getPermisosArray(Integer tipoId) {
        switch (tipoId) {
            case 1: // Estudiante
                return new String[]{"VER_CATALOGO", "SOLICITAR_PRESTAMO", "VER_MIS_PRESTAMOS"};
            case 2: // Bibliotecario
                return new String[]{"VER_CATALOGO", "SOLICITAR_PRESTAMO", "VER_MIS_PRESTAMOS", 
                                   "APROBAR_PRESTAMO", "GESTIONAR_LIBROS", "VER_TODOS_PRESTAMOS"};
            case 3: // Admin
                return new String[]{"VER_CATALOGO", "SOLICITAR_PRESTAMO", "VER_MIS_PRESTAMOS", 
                                   "APROBAR_PRESTAMO", "GESTIONAR_LIBROS", "VER_TODOS_PRESTAMOS", 
                                   "GESTIONAR_USUARIOS", "VER_REPORTES"};
            default:
                return new String[]{"VER_CATALOGO"};
        }
    }
}
