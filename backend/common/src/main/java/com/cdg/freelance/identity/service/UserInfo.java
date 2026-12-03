package com.cdg.freelance.identity.service;

import com.cdg.freelance.identity.entity.Role;

/** Vue publique d'un utilisateur échangée entre services (sans mot de passe). */
public class UserInfo {

    private Long id;
    private String nom;
    private String prenom;
    private String email;
    private Role role;
    private Boolean actif = true;

    public UserInfo() {}

    public UserInfo(String nom, String prenom, String email, Role role, Boolean actif) {
        this.nom = nom;
        this.prenom = prenom;
        this.email = email;
        this.role = role;
        this.actif = actif;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getNom() {
        return nom;
    }

    public void setNom(String nom) {
        this.nom = nom;
    }

    public String getPrenom() {
        return prenom;
    }

    public void setPrenom(String prenom) {
        this.prenom = prenom;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }

    public Boolean getActif() {
        return actif;
    }

    public void setActif(Boolean actif) {
        this.actif = actif;
    }
}
