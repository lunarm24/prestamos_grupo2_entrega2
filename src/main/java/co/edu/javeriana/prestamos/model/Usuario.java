package co.edu.javeriana.prestamos.model;

import jakarta.persistence.*;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@Entity
@Table(name = "usuario")
public class Usuario {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id_usuario;
    
    @Column(unique = true, nullable = false)
    private String username;
    
    @Column(nullable = false)
    private String nombre;
    
    @Column(unique = true)
    private String email;
    
    @Column(nullable = false)
    private String contrasena;
    
    @Column(nullable = false)
    private Integer id_tipo_usuario;
    
    private Integer id_estado_usuario;
    private int intentos_fallidos;

    // Constructor para pruebas
    public Usuario(Integer id, String username, String nombre, int tipo) {
        this.id_usuario = id;
        this.username = username;
        this.nombre = nombre;
        this.id_tipo_usuario = tipo;
        this.id_estado_usuario = 1; // 1 = "activo"
        this.intentos_fallidos = 0;
    }
}
