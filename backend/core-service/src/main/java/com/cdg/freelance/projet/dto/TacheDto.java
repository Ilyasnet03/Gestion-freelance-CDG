package com.cdg.freelance.projet.dto;

import com.cdg.freelance.projet.entity.TacheStatut;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class TacheDto {

    private Long id;
    private Long projetId;
    private String projetNom;
    private Long affectationId;
    private Long freelanceId;
    private String freelanceNomComplet;
    private List<Long> affectationIds;
    private List<Long> freelanceIds;
    private List<String> freelancesNoms;
    private String titre;
    private BigDecimal chargeEstimee;
    private BigDecimal heuresPrevues;
    private BigDecimal heuresSaisies;
    private Integer avancement;
    private TacheStatut statut;
    private LocalDate dateDebut;
    private LocalDate dateFin;

    public TacheDto() {}

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getProjetId() {
        return projetId;
    }

    public void setProjetId(Long projetId) {
        this.projetId = projetId;
    }

    public String getProjetNom() {
        return projetNom;
    }

    public void setProjetNom(String projetNom) {
        this.projetNom = projetNom;
    }

    public Long getAffectationId() {
        return affectationId;
    }

    public void setAffectationId(Long affectationId) {
        this.affectationId = affectationId;
    }

    public Long getFreelanceId() {
        return freelanceId;
    }

    public void setFreelanceId(Long freelanceId) {
        this.freelanceId = freelanceId;
    }

    public String getFreelanceNomComplet() {
        return freelanceNomComplet;
    }

    public void setFreelanceNomComplet(String freelanceNomComplet) {
        this.freelanceNomComplet = freelanceNomComplet;
    }

    public List<Long> getAffectationIds() {
        return affectationIds;
    }

    public void setAffectationIds(List<Long> affectationIds) {
        this.affectationIds = affectationIds;
    }

    public List<Long> getFreelanceIds() {
        return freelanceIds;
    }

    public void setFreelanceIds(List<Long> freelanceIds) {
        this.freelanceIds = freelanceIds;
    }

    public List<String> getFreelancesNoms() {
        return freelancesNoms;
    }

    public void setFreelancesNoms(List<String> freelancesNoms) {
        this.freelancesNoms = freelancesNoms;
    }

    public String getTitre() {
        return titre;
    }

    public void setTitre(String titre) {
        this.titre = titre;
    }

    public BigDecimal getChargeEstimee() {
        return chargeEstimee;
    }

    public void setChargeEstimee(BigDecimal chargeEstimee) {
        this.chargeEstimee = chargeEstimee;
    }

    public BigDecimal getHeuresPrevues() { return heuresPrevues; }
    public void setHeuresPrevues(BigDecimal heuresPrevues) { this.heuresPrevues = heuresPrevues; }
    public BigDecimal getHeuresSaisies() { return heuresSaisies; }
    public void setHeuresSaisies(BigDecimal heuresSaisies) { this.heuresSaisies = heuresSaisies; }

    public Integer getAvancement() {
        return avancement;
    }

    public void setAvancement(Integer avancement) {
        this.avancement = avancement;
    }

    public TacheStatut getStatut() {
        return statut;
    }

    public void setStatut(TacheStatut statut) {
        this.statut = statut;
    }

    public LocalDate getDateDebut() {
        return dateDebut;
    }

    public void setDateDebut(LocalDate dateDebut) {
        this.dateDebut = dateDebut;
    }

    public LocalDate getDateFin() {
        return dateFin;
    }

    public void setDateFin(LocalDate dateFin) {
        this.dateFin = dateFin;
    }
}
