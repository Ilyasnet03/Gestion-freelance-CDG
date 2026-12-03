package com.cdg.freelance.projet.dto;

import com.cdg.freelance.projet.entity.TacheStatut;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.DecimalMax;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public class UpdateTacheRequest {

    @NotBlank(message = "Le titre de la tâche est obligatoire")
    private String titre;

    @DecimalMin(value = "0.0", message = "La charge estimée ne peut pas être négative")
    private BigDecimal chargeEstimee;

    @DecimalMin(value = "0.01", message = "Les heures prévues doivent être positives")
    @DecimalMax(value = "799999.20", message = "Les heures prévues dépassent la limite autorisée")
    @Digits(integer = 8, fraction = 2)
    private BigDecimal heuresPrevues;

    @Min(value = 0, message = "L'avancement minimum est 0")
    @Max(value = 100, message = "L'avancement maximum est 100")
    private Integer avancement;

    private TacheStatut statut;
    private Long affectationId;
    private List<Long> affectationIds;
    private LocalDate dateDebut;
    private LocalDate dateFin;

    public UpdateTacheRequest() {}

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

    public Long getAffectationId() {
        return affectationId;
    }

    public void setAffectationId(Long affectationId) {
        this.affectationId = affectationId;
    }

    public List<Long> getAffectationIds() {
        return affectationIds;
    }

    public void setAffectationIds(List<Long> affectationIds) {
        this.affectationIds = affectationIds;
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
