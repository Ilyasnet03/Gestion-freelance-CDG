package com.cdg.freelance.identity.security;

import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.identity.service.UserInfo;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;

/** Utilisateur authentifié, reconstruit à partir du JWT (aucun accès base dans les services métier). */
public class UserPrincipal implements UserDetails {

    private final Long id;
    private final String email;
    private final String nom;
    private final String prenom;
    private final Role role;
    private final boolean actif;

    public UserPrincipal(Long id, String email, String nom, String prenom, Role role, boolean actif) {
        this.id = id;
        this.email = email;
        this.nom = nom;
        this.prenom = prenom;
        this.role = role;
        this.actif = actif;
    }

    public UserPrincipal(UserInfo user) {
        this(user.getId(), user.getEmail(), user.getNom(), user.getPrenom(), user.getRole(),
                Boolean.TRUE.equals(user.getActif()));
    }

    public Long getId() {
        return id;
    }

    public String getNom() {
        return nom;
    }

    public String getPrenom() {
        return prenom;
    }

    public Role getRole() {
        return role;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role.name()));
    }

    @Override
    public String getPassword() {
        return null;
    }

    @Override
    public String getUsername() {
        return email;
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
        return actif;
    }
}
