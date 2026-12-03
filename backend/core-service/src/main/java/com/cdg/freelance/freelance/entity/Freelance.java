package com.cdg.freelance.freelance.entity;


import jakarta.persistence.*;
import java.io.Serializable;
import java.math.BigDecimal;

@Entity
@Table(name = "freelance")
public class Freelance implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "utilisateur_id", nullable = false, unique = true)
    private Long utilisateurId;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal tjm;

    @Column(length = 100)
    private String specialite;

    @Column(nullable = false, length = 30)
    private String statut = "ACTIF";

    @Column(precision = 4, scale = 2)
    private BigDecimal seuilHeuresJour = new BigDecimal("8.00");

    public Freelance() {}

    public Freelance(Long utilisateurId, BigDecimal tjm, String specialite, String statut) {
        this.utilisateurId = utilisateurId;
        this.tjm = tjm;
        this.specialite = specialite;
        this.statut = statut != null ? statut : "ACTIF";
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUtilisateurId() {
        return utilisateurId;
    }

    public void setUtilisateurId(Long utilisateurId) {
        this.utilisateurId = utilisateurId;
    }

    public BigDecimal getTjm() {
        return tjm;
    }

    public void setTjm(BigDecimal tjm) {
        this.tjm = tjm;
    }

    public String getSpecialite() {
        return specialite;
    }

    public void setSpecialite(String specialite) {
        this.specialite = specialite;
    }

    public String getStatut() {
        return statut;
    }

    public void setStatut(String statut) {
        this.statut = statut;
    }

    public BigDecimal getSeuilHeuresJour() {
        return seuilHeuresJour == null ? new BigDecimal("8.00") : seuilHeuresJour;
    }

    public void setSeuilHeuresJour(BigDecimal seuilHeuresJour) {
        this.seuilHeuresJour = seuilHeuresJour;
    }
}
