package com.cdg.freelance.shared.mapper;

import com.cdg.freelance.facturation.dto.PaiementDto;
import com.cdg.freelance.facturation.dto.PvDto;
import com.cdg.freelance.freelance.dto.FreelanceDto;
import com.cdg.freelance.projet.dto.AffectationDto;
import com.cdg.freelance.projet.dto.ProjetDto;
import com.cdg.freelance.projet.dto.TacheDto;
import com.cdg.freelance.timesheet.dto.LigneTimesheetDto;
import com.cdg.freelance.timesheet.dto.TimesheetDto;
import com.cdg.freelance.projet.entity.Affectation;
import com.cdg.freelance.freelance.entity.Freelance;
import com.cdg.freelance.timesheet.entity.LigneTimesheet;
import com.cdg.freelance.facturation.entity.Paiement;
import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.facturation.entity.PvReception;
import com.cdg.freelance.projet.entity.Tache;
import com.cdg.freelance.timesheet.entity.Timesheet;
import com.cdg.freelance.identity.service.UserInfo;
import com.cdg.freelance.identity.service.UserDirectory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class EntityMapper {

    private final UserDirectory userDirectory;

    public EntityMapper(UserDirectory userDirectory) {
        this.userDirectory = userDirectory;
    }

    private String nomComplet(Long userId) {
        return userDirectory.fullName(userId);
    }
    public FreelanceDto toFreelanceDto(Freelance f) {
        if (f == null) return null;
        FreelanceDto dto = new FreelanceDto();
        dto.setId(f.getId());
        dto.setTjm(f.getTjm());
        dto.setSeuilHeuresJour(f.getSeuilHeuresJour());
        dto.setSpecialite(f.getSpecialite());
        dto.setStatut(f.getStatut());
        if (f.getUtilisateurId() != null) {
            dto.setUtilisateurId(f.getUtilisateurId());
            userDirectory.findUser(f.getUtilisateurId()).ifPresent(u -> {
                dto.setNom(u.getNom());
                dto.setPrenom(u.getPrenom());
                dto.setEmail(u.getEmail());
            });
        }
        return dto;
    }
    public ProjetDto toProjetDto(Projet p) {
        if (p == null) return null;
        ProjetDto dto = new ProjetDto();
        dto.setId(p.getId());
        dto.setCode(p.getCode());
        dto.setNom(p.getNom());
        dto.setDescription(p.getDescription());
        dto.setBudget(p.getBudget());
        dto.setHeuresPrevues(p.getHeuresPrevues());
        dto.setNombreTachesPrevues(p.getNombreTachesPrevues());
        dto.setDateDebut(p.getDateDebut());
        dto.setDateFinPrevue(p.getDateFinPrevue());
        dto.setStatut(p.getStatut());
        dto.setTypeProjetId(p.getTypeProjetId());
        dto.setChefProjetId(p.getChefProjetId());
        return dto;
    }

    public AffectationDto toAffectationDto(Affectation a) {
        if (a == null) return null;
        AffectationDto dto = new AffectationDto();
        dto.setId(a.getId());
        if (a.getProjet() != null) {
            dto.setProjetId(a.getProjet().getId());
            dto.setProjetNom(a.getProjet().getNom());
        }
        if (a.getFreelance() != null) {
            dto.setFreelanceId(a.getFreelance().getId());
            dto.setFreelanceSpecialite(a.getFreelance().getSpecialite());
            if (a.getFreelance().getUtilisateurId() != null) {
                dto.setFreelanceNomComplet(nomComplet(a.getFreelance().getUtilisateurId()));
            }
        }
        dto.setTjmApplique(a.getTjmApplique());
        dto.setDateDebut(a.getDateDebut());
        dto.setDateFin(a.getDateFin());
        return dto;
    }

    public TacheDto toTacheDto(Tache t) {
        if (t == null) return null;
        TacheDto dto = new TacheDto();
        dto.setId(t.getId());
        dto.setTitre(t.getTitre());
        dto.setChargeEstimee(t.getChargeEstimee());
        dto.setHeuresPrevues(t.getHeuresPrevues());
        dto.setAvancement(t.getAvancement());
        dto.setStatut(t.getStatut());
        dto.setDateDebut(t.getDateDebut());
        dto.setDateFin(t.getDateFin());
        if (t.getProjet() != null) {
            dto.setProjetId(t.getProjet().getId());
            dto.setProjetNom(t.getProjet().getNom());
        }
        List<Affectation> affectations = new ArrayList<>(t.getAffectations());
        dto.setAffectationIds(affectations.stream()
                .map(Affectation::getId)
                .filter(Objects::nonNull)
                .toList());
        dto.setFreelanceIds(affectations.stream()
                .map(Affectation::getFreelance)
                .filter(Objects::nonNull)
                .map(Freelance::getId)
                .filter(Objects::nonNull)
                .toList());
        if (!affectations.isEmpty()) {
            Affectation firstAffectation = affectations.get(0);
            dto.setAffectationId(firstAffectation.getId());
            if (firstAffectation.getFreelance() != null) {
                dto.setFreelanceId(firstAffectation.getFreelance().getId());
            }
        }
        Set<Long> userIds = affectations.stream()
                .map(Affectation::getFreelance)
                .filter(Objects::nonNull)
                .map(Freelance::getUtilisateurId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> fullNames = userIds.isEmpty() ? Map.of() : userDirectory.fullNames(userIds);
        List<String> names = affectations.stream()
                .map(Affectation::getFreelance)
                .filter(Objects::nonNull)
                .map(Freelance::getUtilisateurId)
                .filter(Objects::nonNull)
                .map(fullNames::get)
                .filter(Objects::nonNull)
                .toList();
        dto.setFreelancesNoms(names);
        dto.setFreelanceNomComplet(String.join(", ", names));
        return dto;
    }

    public LigneTimesheetDto toLigneTimesheetDto(LigneTimesheet l) {
        if (l == null) return null;
        LigneTimesheetDto dto = new LigneTimesheetDto();
        dto.setId(l.getId());
        if (l.getTimesheet() != null) {
            dto.setTimesheetId(l.getTimesheet().getId());
        }
        if (l.getTache() != null) {
            dto.setTacheId(l.getTache().getId());
            dto.setTacheTitre(l.getTache().getTitre());
            if (l.getTache().getProjet() != null) {
                dto.setProjetId(l.getTache().getProjet().getId());
                dto.setProjetNom(l.getTache().getProjet().getNom());
            }
        }
        dto.setDateSaisie(l.getDateSaisie());
        dto.setHeures(l.getHeures());
        return dto;
    }

    public TimesheetDto toTimesheetDto(Timesheet t) {
        if (t == null) return null;
        TimesheetDto dto = new TimesheetDto();
        dto.setId(t.getId());
        dto.setSemaineDebut(t.getSemaineDebut());
        if (t.getDateCreation() != null) {
            dto.setDateCreation(t.getDateCreation());
        } else if (t.getSemaineDebut() != null) {
            dto.setDateCreation(t.getSemaineDebut().atStartOfDay());
            dto.setDateCreationEstimee(true);
        }
        dto.setStatut(t.getStatut());
        dto.setMotifRejet(t.getMotifRejet());
        dto.setDateSoumission(t.getDateSoumission());
        dto.setDateDecision(t.getDateDecision());

        if (t.getFreelance() != null) {
            dto.setFreelanceId(t.getFreelance().getId());
            if (t.getFreelance().getUtilisateurId() != null) {
                dto.setFreelanceNomComplet(nomComplet(t.getFreelance().getUtilisateurId()));
            }
        }

        dto.setValideParId(t.getValideParId());

        if (t.getLignes() != null) {
            dto.setLignes(t.getLignes().stream().map(this::toLigneTimesheetDto).collect(Collectors.toList()));
            BigDecimal totalHeures = t.getLignes().stream()
                    .map(LigneTimesheet::getHeures)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            dto.setTotalHeuresSemaine(totalHeures);

            // Determine associated project from the first line's task
            if (!t.getLignes().isEmpty() && t.getLignes().get(0).getTache() != null && t.getLignes().get(0).getTache().getProjet() != null) {
                dto.setProjetId(t.getLignes().get(0).getTache().getProjet().getId());
                dto.setProjetNom(t.getLignes().get(0).getTache().getProjet().getNom());
            }
        }

        return dto;
    }

    public PvDto toPvDto(PvReception pv) {
        if (pv == null) return null;
        PvDto dto = new PvDto();
        dto.setId(pv.getId());
        dto.setNumero(pv.getNumero());
        dto.setTotalHeures(pv.getTotalHeures());
        dto.setMontant(pv.getMontant());
        dto.setCheminPdf(pv.getCheminPdf());
        dto.setDateGeneration(pv.getDateGeneration());

        if (pv.getTimesheet() != null) {
            dto.setTimesheetId(pv.getTimesheet().getId());
            dto.setSemaineDebut(pv.getTimesheet().getSemaineDebut());
            if (pv.getTimesheet().getFreelance() != null) {
                dto.setFreelanceSpecialite(pv.getTimesheet().getFreelance().getSpecialite());
                if (pv.getTimesheet().getFreelance().getUtilisateurId() != null) {
                    dto.setFreelanceNomComplet(nomComplet(pv.getTimesheet().getFreelance().getUtilisateurId()));
                }
            }
            if (pv.getTimesheet().getLignes() != null && !pv.getTimesheet().getLignes().isEmpty()) {
                Tache firstTache = pv.getTimesheet().getLignes().get(0).getTache();
                if (firstTache != null && firstTache.getProjet() != null) {
                    dto.setProjetCode(firstTache.getProjet().getCode());
                    dto.setProjetNom(firstTache.getProjet().getNom());
                }
            }
        }
        return dto;
    }

    public PaiementDto toPaiementDto(Paiement p) {
        if (p == null) return null;
        PaiementDto dto = new PaiementDto();
        dto.setId(p.getId());
        dto.setStatut(p.getStatut());
        dto.setDatePaiement(p.getDatePaiement());
        dto.setReference(p.getReference());
        if (p.getPvReception() != null) {
            dto.setPvId(p.getPvReception().getId());
            dto.setNumeroPv(p.getPvReception().getNumero());
            dto.setMontant(p.getPvReception().getMontant());
            if (p.getPvReception().getTimesheet() != null) {
                dto.setTimesheetId(p.getPvReception().getTimesheet().getId());
                if (p.getPvReception().getTimesheet().getFreelance() != null && p.getPvReception().getTimesheet().getFreelance().getUtilisateurId() != null) {
                    dto.setFreelanceNomComplet(nomComplet(p.getPvReception().getTimesheet().getFreelance().getUtilisateurId()));
                }
                if (p.getPvReception().getTimesheet().getLignes() != null && !p.getPvReception().getTimesheet().getLignes().isEmpty()) {
                    Tache firstTache = p.getPvReception().getTimesheet().getLignes().get(0).getTache();
                    if (firstTache != null && firstTache.getProjet() != null) {
                        dto.setProjetNom(firstTache.getProjet().getNom());
                    }
                }
            }
        }
        return dto;
    }
}
