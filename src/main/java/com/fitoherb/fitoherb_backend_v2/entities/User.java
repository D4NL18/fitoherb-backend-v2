package com.fitoherb.fitoherb_backend_v2.entities;

import com.fitoherb.fitoherb_backend_v2.enums.UserRole;
import jakarta.persistence.*;
import lombok.*;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

@Table(name = "users")
@Entity(name = "users")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(of = "id")
@EntityListeners(AuditingEntityListener.class)
public class User implements UserDetails {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private String id;

    @Column(unique = true, nullable = false)
    private String email;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String password;


    @Column(nullable = false)
    private UserRole role;

    /**
     * Codigo do vendedor no ERP (P-508). Nullable; unicidade garantida por indice parcial
     * {@code uk_users_cod_vendedor} criado em {@code DatabaseConstraintInitializer}.
     */
    @Column(name = "cod_vendedor", length = 20)
    private String codVendedor;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private String createdBy;

    @LastModifiedBy
    @Column(name = "updated_by")
    private String updatedBy;

    public User(String email, String encryptedPassword, String name, UserRole role) {
        this.email = email;
        this.password = encryptedPassword;
        this.name = name;
        this.role = role;
    }


    private static final String ROLE_USUARIO = "ROLE_USUARIO";
    private static final String ROLE_VENDEDOR = "ROLE_VENDEDOR";
    private static final String ROLE_GERENTE = "ROLE_GERENTE";
    private static final String ROLE_ADMIN = "ROLE_ADMIN";

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        if (this.role == UserRole.ADMIN) {
            return List.of(
                    new SimpleGrantedAuthority(ROLE_ADMIN),
                    new SimpleGrantedAuthority(ROLE_USUARIO),
                    new SimpleGrantedAuthority(ROLE_VENDEDOR)
            );
        } else if (this.role == UserRole.VENDEDOR) {
            return List.of(new SimpleGrantedAuthority(ROLE_VENDEDOR));
        } else if (this.role == UserRole.GERENTE) {
            return List.of(new SimpleGrantedAuthority(ROLE_GERENTE));
        } else {
            return List.of(new SimpleGrantedAuthority(ROLE_USUARIO));
        }
    }

    @Override
    public String getUsername() {
        return this.email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }
}
