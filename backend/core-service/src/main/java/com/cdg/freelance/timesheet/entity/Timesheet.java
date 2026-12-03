package com.cdg.freelance.timesheet.entity;

import com.cdg.freelance.freelance.entity.Freelance;

import jakarta.persistence.*;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "timesheet", uniqueConstraints = {
    @UniqueConstraint(name = "uq_timesheet_semaine", columnNames = {"freelance_id", "semaine_debut"})
})
public class Timesheet implements Serializable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "freelance_id", nullable = false)
    private Freelance freelance;

    @Column(name = "semaine_debut", nullable = false)
    private LocalDate semaineDebut;

    @Column(name = "date_creation", updatable = false)
    private LocalDateTime dateCreation;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TimesheetStatut statut = TimesheetStatut.BROUILLON;

    @Column(name = "motif_rejet", columnDefinition = "TEXT")
    private String motifRejet;

    @Column(name = "date_soumission")
    private LocalDateTime dateSoumission;

    @Column(name = "date_decision")
    private LocalDateTime dateDecision;

    @Column(name = "valide_par")
    private Long valideParId;

    @OneToMany(mappedBy = "timesheet", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
    private List<LigneTimesheet> lignes = new ArrayList<>();

    public Timesheet() {}

    @PrePersist
    void setCreationDate() {
        if (dateCreation == null) {
            dateCreation = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Freelance getFreelance() {
        return freelance;
    }

    public void setFreelance(Freelance freelance) {
        this.freelance = freelance;
    }

    public LocalDate getSemaineDebut() {
        return semaineDebut;
    }

    public void setSemaineDebut(LocalDate semaineDebut) {
        this.semaineDebut = semaineDebut;
    }

    public LocalDateTime getDateCreation() {
        return dateCreation;
    }

    public TimesheetStatut getStatut() {
        return statut;
    }

    public void setStatut(TimesheetStatut statut) {
        this.statut = statut;
    }

    public String getMotifRejet() {
        return motifRejet;
    }

    public void setMotifRejet(String motifRejet) {
        this.motifRejet = motifRejet;
    }

    public LocalDateTime getDateSoumission() {
        return dateSoumission;
    }

    public void setDateSoumission(LocalDateTime dateSoumission) {
        this.dateSoumission = dateSoumission;
    }

    public LocalDateTime getDateDecision() {
        return dateDecision;
    }

    public void setDateDecision(LocalDateTime dateDecision) {
        this.dateDecision = dateDecision;
    }

    public Long getValideParId() {
        return valideParId;
    }

    public void setValideParId(Long valideParId) {
        this.valideParId = valideParId;
    }

    public List<LigneTimesheet> getLignes() {
        return lignes;
    }

    public void setLignes(List<LigneTimesheet> lignes) {
        this.lignes = lignes;
    }
}
