package com.cdg.freelance.identity.entity;

import jakarta.persistence.*;
import java.io.Serializable;

@Entity
@Table(name = "type_projet")
public class TypeProjet implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 100)
    private String libelle;

    public TypeProjet() {}

    public TypeProjet(String libelle) {
        this.libelle = libelle;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getLibelle() {
        return libelle;
    }

    public void setLibelle(String libelle) {
        this.libelle = libelle;
    }
}
