package com.cdg.freelance.timesheet.service;

import com.cdg.freelance.timesheet.event.TimesheetValidatedEvent;
import org.springframework.context.ApplicationEventPublisher;
import com.cdg.freelance.projet.service.ProjectProgress;

import com.cdg.freelance.timesheet.dto.AddLigneRequest;
import com.cdg.freelance.timesheet.dto.LigneTimesheetDto;
import com.cdg.freelance.timesheet.dto.RejectRequest;
import com.cdg.freelance.timesheet.dto.TimesheetDto;
import com.cdg.freelance.projet.entity.Affectation;
import com.cdg.freelance.freelance.entity.Freelance;
import com.cdg.freelance.timesheet.entity.LigneTimesheet;
import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.projet.entity.ProjetStatut;
import com.cdg.freelance.facturation.entity.PvReception;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.projet.entity.Tache;
import com.cdg.freelance.projet.entity.TacheStatut;
import com.cdg.freelance.timesheet.entity.Timesheet;
import com.cdg.freelance.timesheet.entity.TimesheetStatut;
import com.cdg.freelance.identity.service.UserInfo;
import com.cdg.freelance.shared.exception.BusinessException;
import com.cdg.freelance.shared.exception.ResourceNotFoundException;
import com.cdg.freelance.shared.exception.UnauthorizedException;
import com.cdg.freelance.shared.mapper.EntityMapper;
import com.cdg.freelance.projet.repository.AffectationRepository;
import com.cdg.freelance.freelance.repository.FreelanceRepository;
import com.cdg.freelance.timesheet.repository.LigneTimesheetRepository;
import com.cdg.freelance.facturation.repository.PvReceptionRepository;
import com.cdg.freelance.projet.repository.TacheRepository;
import com.cdg.freelance.timesheet.repository.TimesheetRepository;
import com.cdg.freelance.identity.service.UserDirectory;
import com.cdg.freelance.identity.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.HashMap;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class TimesheetService {

    private final TimesheetRepository timesheetRepository;
    private final LigneTimesheetRepository ligneTimesheetRepository;
    private final FreelanceRepository freelanceRepository;
    private final TacheRepository tacheRepository;
    private final AffectationRepository affectationRepository;
    private final UserDirectory userDirectory;
    private final PvReceptionRepository pvReceptionRepository;
    private final ApplicationEventPublisher events;
    private final EntityMapper mapper;

    public TimesheetService(TimesheetRepository timesheetRepository,
                            LigneTimesheetRepository ligneTimesheetRepository,
                            FreelanceRepository freelanceRepository,
                            TacheRepository tacheRepository,
                            AffectationRepository affectationRepository,
                            UserDirectory userDirectory,
                            PvReceptionRepository pvReceptionRepository,
                            ApplicationEventPublisher events,
                            EntityMapper mapper) {
        this.timesheetRepository = timesheetRepository;
        this.ligneTimesheetRepository = ligneTimesheetRepository;
        this.freelanceRepository = freelanceRepository;
        this.tacheRepository = tacheRepository;
        this.affectationRepository = affectationRepository;
        this.userDirectory = userDirectory;
        this.pvReceptionRepository = pvReceptionRepository;
        this.events = events;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public long countSubmittedToValidate(UserPrincipal currentUser) {
        if (currentUser.getRole() == Role.CHEF_PROJET) {
            return timesheetRepository.findByStatutAndChefProjetId(TimesheetStatut.SOUMISE, currentUser.getId()).size();
        }
        return timesheetRepository.findAllByStatut(TimesheetStatut.SOUMISE).size();
    }

    @Transactional(readOnly = true)
    public List<TimesheetDto> listTimesheets(LocalDate semaine, UserPrincipal currentUser) {
        return listTimesheets(semaine, null, currentUser);
    }

    @Transactional(readOnly = true)
    public List<TimesheetDto> listTimesheets(LocalDate semaine, TimesheetStatut statut, UserPrincipal currentUser) {
        List<Timesheet> timesheets;

        if (currentUser.getRole() == Role.FREELANCE) {
            Freelance freelance = getFreelanceForUser(currentUser.getId());
            if (semaine != null) {
                timesheets = timesheetRepository.findByFreelanceIdAndSemaineDebut(freelance.getId(), semaine)
                        .map(List::of)
                        .orElse(List.of());
            } else {
                timesheets = timesheetRepository.findAllByFreelanceId(freelance.getId());
            }
        } else if (currentUser.getRole() == Role.CHEF_PROJET) {
            List<Timesheet> candidates;
            if (semaine != null) {
                candidates = timesheetRepository.findAllBySemaineDebut(semaine);
            } else {
                candidates = timesheetRepository.findAll();
            }
            timesheets = candidates.stream()
                    .filter(t -> statut == null || t.getStatut() == statut)
                    .collect(Collectors.toList());

            if (!timesheets.isEmpty()) {
                List<Long> ids = timesheets.stream().map(Timesheet::getId).collect(Collectors.toList());
                Map<Long, List<LigneTimesheet>> linesByTimesheet = new HashMap<>();
                for (LigneTimesheet line : ligneTimesheetRepository.findAllByTimesheetIdIn(ids)) {
                    linesByTimesheet.computeIfAbsent(line.getTimesheet().getId(), key -> new java.util.ArrayList<>())
                            .add(line);
                }
                timesheets = timesheets.stream()
                        .filter(t -> isTimesheetManagedByChef(t, currentUser.getId(),
                                linesByTimesheet.getOrDefault(t.getId(), List.of())))
                        .collect(Collectors.toList());
            }
        } else {
            // ADMIN
            if (semaine != null) {
                timesheets = timesheetRepository.findAllBySemaineDebut(semaine);
            } else {
                timesheets = timesheetRepository.findAll();
            }
        }

        timesheets = timesheets.stream()
                .filter(t -> statut == null || t.getStatut() == statut)
                .collect(Collectors.toList());
        return mapTimesheetRows(timesheets);
    }

    @Transactional(readOnly = true)
    public Page<TimesheetDto> listTimesheetsPage(LocalDate semaine, TimesheetStatut statut,
                                                  UserPrincipal currentUser, Pageable pageable) {
        Page<Timesheet> page;
        if (currentUser.getRole() == Role.FREELANCE) {
            Freelance freelance = getFreelanceForUser(currentUser.getId());
            page = timesheetRepository.findPageForFreelance(freelance.getId(), semaine, statut, pageable);
        } else if (currentUser.getRole() == Role.CHEF_PROJET) {
            page = timesheetRepository.findPageForChef(currentUser.getId(), semaine, statut, pageable);
        } else {
            page = timesheetRepository.findPageForAdmin(semaine, statut, pageable);
        }
        return new PageImpl<>(mapTimesheetRows(page.getContent()), pageable, page.getTotalElements());
    }

    private List<TimesheetDto> mapTimesheetRows(List<Timesheet> timesheets) {
        if (timesheets.isEmpty()) return List.of();
        List<Long> timesheetIds = timesheets.stream()
                .map(Timesheet::getId)
                .collect(Collectors.toList());
        Map<Long, List<LigneTimesheet>> lignesByTimesheet = new HashMap<>();
        for (LigneTimesheet ligne : ligneTimesheetRepository.findAllByTimesheetIdIn(timesheetIds)) {
            lignesByTimesheet.computeIfAbsent(ligne.getTimesheet().getId(), key -> new java.util.ArrayList<>())
                    .add(ligne);
        }
        Map<Long, PvReception> pvByTimesheet = new HashMap<>();
        for (PvReception pv : pvReceptionRepository.findAllByTimesheetIdIn(timesheetIds)) {
            pvByTimesheet.put(pv.getTimesheet().getId(), pv);
        }

        Map<Long, String> valideurs = userDirectory.fullNames(timesheets.stream().map(Timesheet::getValideParId).filter(Objects::nonNull).collect(Collectors.toSet()));

        return timesheets.stream().map(t -> {
            TimesheetDto dto = mapper.toTimesheetDto(t);
            dto.setValideParNomComplet(valideurs.get(t.getValideParId()));
            List<LigneTimesheet> lignes = lignesByTimesheet.getOrDefault(t.getId(), List.of());
            dto.setLignes(lignes.stream().map(mapper::toLigneTimesheetDto).collect(Collectors.toList()));

            BigDecimal totalHeures = lignes.stream()
                    .map(LigneTimesheet::getHeures)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            dto.setTotalHeuresSemaine(totalHeures);

            BigDecimal tjm = determineTjmApplique(t, lignes);
            BigDecimal jours = totalHeures.divide(BigDecimal.valueOf(8), 4, RoundingMode.HALF_UP);
            dto.setMontantEstime(jours.multiply(tjm).setScale(2, RoundingMode.HALF_UP));

            PvReception pv = pvByTimesheet.get(t.getId());
            if (pv != null) {
                dto.setPvId(pv.getId());
                dto.setNumeroPv(pv.getNumero());
            }
            return dto;
        }).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public TimesheetDto getTimesheetById(Long id, UserPrincipal currentUser) {
        Timesheet t = timesheetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Timesheet non trouvée avec l'id : " + id));

        // Vérification d'accès
        if (currentUser.getRole() == Role.FREELANCE) {
            Freelance freelance = getFreelanceForUser(currentUser.getId());
            if (!t.getFreelance().getId().equals(freelance.getId())) {
                throw new UnauthorizedException("Accès non autorisé à cette timesheet");
            }
        } else if (currentUser.getRole() == Role.CHEF_PROJET) {
            if (!isTimesheetManagedByChef(t, currentUser.getId())) {
                throw new UnauthorizedException("Cette timesheet ne relève pas de vos projets");
            }
        }

        return toDetailedDto(t);
    }

    @Transactional
    public TimesheetDto openOrCreateTimesheet(LocalDate semaineDebut, UserPrincipal currentUser) {
        Freelance freelance = getFreelanceForUser(currentUser.getId());

        // RG1 : une timesheet couvre une semaine du lundi au dimanche ; semaine_debut est toujours un lundi
        if (!DayOfWeek.MONDAY.equals(semaineDebut.getDayOfWeek())) {
            throw new BusinessException("RG1 : La date de début de semaine doit impérativement être un lundi");
        }

        return timesheetRepository.findByFreelanceIdAndSemaineDebut(freelance.getId(), semaineDebut)
                .map(this::toDetailedDto)
                .orElseGet(() -> {
                    Timesheet newTs = new Timesheet();
                    newTs.setFreelance(freelance);
                    newTs.setSemaineDebut(semaineDebut);
                    newTs.setStatut(TimesheetStatut.BROUILLON);
                    Timesheet saved = timesheetRepository.save(newTs);
                    return toDetailedDto(saved);
                });
    }

    @Transactional
    public LigneTimesheetDto addOrUpdateLigne(Long timesheetId, AddLigneRequest req, UserPrincipal currentUser) {
        if (req == null || req.getDateSaisie() == null || req.getTacheId() == null || req.getHeures() == null) {
            throw new BusinessException("Les données de la ligne de temps sont incomplètes");
        }
        if (req.getHeures().signum() <= 0) {
            throw new BusinessException("Le nombre d'heures doit être supérieur à zéro");
        }
        Timesheet timesheet = timesheetRepository.findById(timesheetId)
                .orElseThrow(() -> new ResourceNotFoundException("Timesheet non trouvée avec l'id : " + timesheetId));

        Freelance freelance = freelanceRepository.findByUtilisateurIdForUpdate(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Fiche freelance non trouvée pour cet utilisateur"));

        // Contrôle de propriété
        if (!timesheet.getFreelance().getId().equals(freelance.getId())) {
            throw new UnauthorizedException("Vous n'êtes pas le propriétaire de cette timesheet");
        }

        // RG5 & RG6 : Les lignes ne sont modifiables que si la timesheet est BROUILLON ou REJETEE
        if (timesheet.getStatut() != TimesheetStatut.BROUILLON && timesheet.getStatut() != TimesheetStatut.REJETEE) {
            throw new BusinessException("RG6 : Une timesheet " + timesheet.getStatut() + " est verrouillée et ne peut plus être modifiée");
        }

        // RG1 : La date de saisie doit être comprise entre le lundi et le dimanche de la semaine
        LocalDate lundi = timesheet.getSemaineDebut();
        LocalDate dimanche = lundi.plusDays(6);
        if (req.getDateSaisie().isBefore(lundi) || req.getDateSaisie().isAfter(dimanche)) {
            throw new BusinessException("RG1 : La date de saisie (" + req.getDateSaisie() +
                    ") doit être comprise dans la semaine du " + lundi + " au " + dimanche);
        }

        // Vérification de la tâche
        Tache tache = tacheRepository.findForUpdateById(req.getTacheId())
                .orElseThrow(() -> new ResourceNotFoundException("Tâche introuvable avec l'id : " + req.getTacheId()));

        // RG3 : Le freelance ne saisit que sur les tâches de son projet et à des dates comprises dans la période de son affectation
        List<Affectation> affectations = affectationRepository.findActiveAffectationsByFreelanceAndDate(freelance.getId(), req.getDateSaisie());
        List<Affectation> affectationsTache = tache.getAffectations().stream()
                .filter(affectation -> affectation.getFreelance() != null
                        && freelance.getId().equals(affectation.getFreelance().getId()))
                .toList();
        boolean tacheAssignee = !tache.getAffectations().isEmpty();
        boolean hasValidAffectation = affectations.stream()
                .anyMatch(a -> a.getProjet().getId().equals(tache.getProjet().getId())
                        && (!tacheAssignee || affectationsTache.stream()
                                .anyMatch(taskAssignment -> taskAssignment.getId().equals(a.getId()))));

        if (!hasValidAffectation) {
            throw new BusinessException(tacheAssignee
                    ? "RG3 : Vous n'êtes pas affecté à cette tâche à la date du " + req.getDateSaisie()
                    : "RG3 : Vous n'avez pas d'affectation active sur le projet '" +
                            tache.getProjet().getNom() + "' à la date du " + req.getDateSaisie());
        }

        // Check if an existing line exists for this day and task
        LigneTimesheet existingLigne = ligneTimesheetRepository
                .findByTimesheetIdAndTacheIdAndDateSaisie(timesheetId, req.getTacheId(), req.getDateSaisie())
                .orElse(null);

        Long excludeId = existingLigne != null ? existingLigne.getId() : null;

        // Le verrou du freelance sérialise les saisies concurrentes de la journée.
        BigDecimal heuresDejaSaisies = ligneTimesheetRepository.sumHeuresByFreelanceAndDate(freelance.getId(), req.getDateSaisie(), excludeId);
        BigDecimal nouveauTotal = heuresDejaSaisies.add(req.getHeures());

        if (nouveauTotal.compareTo(BigDecimal.TEN) > 0) {
            throw new BusinessException("Le total d'heures de la journée dépasse 10 h");
        }

        BigDecimal totalTache = ligneTimesheetRepository.sumHeuresByTache(tache.getId(), excludeId).add(req.getHeures());
        if (totalTache.compareTo(tache.getHeuresPrevues()) > 0) {
            throw new BusinessException("La saisie dépasse les heures prévues pour cette tâche (" + tache.getHeuresPrevues() + " h)");
        }

        LigneTimesheet ligneToSave;
        if (existingLigne != null) {
            existingLigne.setHeures(req.getHeures());
            ligneToSave = existingLigne;
        } else {
            ligneToSave = new LigneTimesheet(timesheet, tache, req.getDateSaisie(), req.getHeures());
        }

        LigneTimesheet saved = ligneTimesheetRepository.save(ligneToSave);
        LigneTimesheetDto dto = mapper.toLigneTimesheetDto(saved);
        if (nouveauTotal.compareTo(freelance.getSeuilHeuresJour()) > 0) {
            dto.setAvertissement("Le total de " + nouveauTotal.stripTrailingZeros().toPlainString()
                    + " h dépasse votre seuil journalier de "
                    + freelance.getSeuilHeuresJour().stripTrailingZeros().toPlainString() + " h.");
        }
        return dto;
    }

    @Transactional
    public void deleteLigne(Long timesheetId, Long ligneId, UserPrincipal currentUser) {
        Timesheet timesheet = timesheetRepository.findById(timesheetId)
                .orElseThrow(() -> new ResourceNotFoundException("Timesheet non trouvée avec l'id : " + timesheetId));

        Freelance freelance = getFreelanceForUser(currentUser.getId());
        if (!timesheet.getFreelance().getId().equals(freelance.getId())) {
            throw new UnauthorizedException("Vous n'êtes pas le propriétaire de cette timesheet");
        }

        if (timesheet.getStatut() != TimesheetStatut.BROUILLON && timesheet.getStatut() != TimesheetStatut.REJETEE) {
            throw new BusinessException("RG6 : Modification impossible, la timesheet est " + timesheet.getStatut());
        }

        LigneTimesheet ligne = ligneTimesheetRepository.findById(ligneId)
                .orElseThrow(() -> new ResourceNotFoundException("Ligne non trouvée avec l'id : " + ligneId));

        if (!ligne.getTimesheet().getId().equals(timesheetId)) {
            throw new BusinessException("La ligne n'appartient pas à cette timesheet");
        }

        ligneTimesheetRepository.delete(ligne);
    }

    @Transactional
    public TimesheetDto soumettreTimesheet(Long id, UserPrincipal currentUser) {
        return soumettreTimesheet(id, true, currentUser);
    }

    @Transactional
    public TimesheetDto soumettreTimesheet(Long id, boolean confirmed, UserPrincipal currentUser) {
        if (!confirmed) {
            throw new BusinessException("La soumission nécessite une confirmation explicite");
        }
        Timesheet timesheet = timesheetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Timesheet non trouvée avec l'id : " + id));

        Freelance freelance = getFreelanceForUser(currentUser.getId());
        if (!timesheet.getFreelance().getId().equals(freelance.getId())) {
            throw new UnauthorizedException("Seul le freelance propriétaire peut soumettre sa timesheet");
        }

        if (timesheet.getStatut() != TimesheetStatut.BROUILLON && timesheet.getStatut() != TimesheetStatut.REJETEE) {
            throw new BusinessException("Seule une timesheet au statut BROUILLON ou REJETEE peut être soumise");
        }

        List<LigneTimesheet> lignes = ligneTimesheetRepository.findAllByTimesheetId(id);
        if (lignes.isEmpty()) {
            throw new BusinessException("Impossible de soumettre une timesheet vide. Veuillez saisir au moins une ligne d'activité.");
        }

        // Transition : BROUILLON / REJETEE -> SOUMISE (RG8)
        timesheet.setStatut(TimesheetStatut.SOUMISE);
        timesheet.setDateSoumission(LocalDateTime.now());
        timesheet.setMotifRejet(null); // Clear previous rejection reason if any

        Timesheet saved = timesheetRepository.save(timesheet);
        return toDetailedDto(saved);
    }

    @Transactional
    public TimesheetDto validerTimesheet(Long id, UserPrincipal currentUser) {
        Timesheet timesheet = timesheetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Timesheet non trouvée avec l'id : " + id));

        if (currentUser.getRole() != Role.CHEF_PROJET) {
            throw new UnauthorizedException("Seul un chef de projet peut valider une timesheet");
        }

        if (currentUser.getRole() == Role.CHEF_PROJET && !isTimesheetManagedByChef(timesheet, currentUser.getId())) {
            throw new UnauthorizedException("Vous ne dirigez pas le projet concerné par cette timesheet");
        }

        if (timesheet.getStatut() != TimesheetStatut.SOUMISE) {
            throw new BusinessException("Seule une timesheet au statut SOUMISE peut être validée (statut actuel : " + timesheet.getStatut() + ")");
        }

        userDirectory.findUser(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable"));

        // Transition : SOUMISE -> VALIDEE (RG8)
        timesheet.setStatut(TimesheetStatut.VALIDEE);
        timesheet.setDateDecision(LocalDateTime.now());
        timesheet.setValideParId(currentUser.getId());

        List<LigneTimesheet> lignesValidees = ligneTimesheetRepository.findAllByTimesheetId(timesheet.getId());
        Timesheet savedTimesheet = timesheetRepository.save(timesheet);

        updateTaskProgress(savedTimesheet, lignesValidees);

        // Récupération du TJM appliqué depuis l'affectation active
        BigDecimal tjmApplique = determineTjmApplique(savedTimesheet);

        // Étape 11 & 12 : Dans la même transaction, génération du PV de réception (section 6.2 page 13)
        events.publishEvent(new TimesheetValidatedEvent(savedTimesheet, tjmApplique));

        return toDetailedDto(savedTimesheet);
    }

    @Transactional
    public TimesheetDto rejeterTimesheet(Long id, RejectRequest req, UserPrincipal currentUser) {
        Timesheet timesheet = timesheetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Timesheet non trouvée avec l'id : " + id));

        if (currentUser.getRole() != Role.CHEF_PROJET) {
            throw new UnauthorizedException("Seul un chef de projet peut rejeter une timesheet");
        }

        if (currentUser.getRole() == Role.CHEF_PROJET && !isTimesheetManagedByChef(timesheet, currentUser.getId())) {
            throw new UnauthorizedException("Vous ne dirigez pas le projet concerné par cette timesheet");
        }

        if (timesheet.getStatut() != TimesheetStatut.SOUMISE) {
            throw new BusinessException("Seule une timesheet au statut SOUMISE peut être rejetée");
        }

        if (req.getMotif() == null || req.getMotif().trim().isEmpty()) {
            throw new BusinessException("Le motif du rejet est obligatoire");
        }

        userDirectory.findUser(currentUser.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur introuvable"));

        // Transition : SOUMISE -> REJETEE (RG8)
        timesheet.setStatut(TimesheetStatut.REJETEE);
        timesheet.setMotifRejet(req.getMotif().trim());
        timesheet.setDateDecision(LocalDateTime.now());
        timesheet.setValideParId(currentUser.getId());

        Timesheet saved = timesheetRepository.save(timesheet);
        return toDetailedDto(saved);
    }

    private Freelance getFreelanceForUser(Long userId) {
        return freelanceRepository.findByUtilisateurId(userId)
                .orElseThrow(() -> new BusinessException("Aucun profil freelance n'est associé à votre compte"));
    }

    private boolean isTimesheetManagedByChef(Timesheet t, Long chefProjetId) {
        List<LigneTimesheet> lignes = ligneTimesheetRepository.findAllByTimesheetId(t.getId());
        return isTimesheetManagedByChef(t, chefProjetId, lignes);
    }

    private boolean isTimesheetManagedByChef(Timesheet t, Long chefProjetId, List<LigneTimesheet> lignes) {
        if (!lignes.isEmpty()) {
            return lignes.stream()
                    .map(LigneTimesheet::getTache)
                    .filter(java.util.Objects::nonNull)
                    .map(Tache::getProjet)
                    .filter(java.util.Objects::nonNull)
                    .map(Projet::getChefProjetId)
                    .filter(java.util.Objects::nonNull)
                    .allMatch(chef -> chef.equals(chefProjetId))
                    && lignes.stream().allMatch(ligne -> ligne.getTache() != null
                        && ligne.getTache().getProjet() != null
                        && ligne.getTache().getProjet().getChefProjetId() != null);
        }
        // Fallback: check active affectations of the freelance
        if (t.getFreelance() == null || t.getSemaineDebut() == null) {
            return false;
        }
        List<Affectation> affectations = affectationRepository.findActiveAffectationsByFreelanceAndDate(
                t.getFreelance().getId(), t.getSemaineDebut());
        return !affectations.isEmpty() && affectations.stream()
                .allMatch(a -> a.getProjet() != null
                        && a.getProjet().getChefProjetId() != null
                        && a.getProjet().getChefProjetId().equals(chefProjetId));
    }

    private BigDecimal determineTjmApplique(Timesheet t) {
        List<LigneTimesheet> lignes = ligneTimesheetRepository.findAllByTimesheetId(t.getId());
        return determineTjmApplique(t, lignes);
    }

    private BigDecimal determineTjmApplique(Timesheet t, List<LigneTimesheet> lignes) {
        for (LigneTimesheet ligne : lignes) {
            if (ligne.getTache() != null) {
                BigDecimal tjm = determineTjmApplique(t, ligne.getTache());
                if (tjm != null) {
                    return tjm;
                }
            }
        }
        return t.getFreelance().getTjm();
    }

    private BigDecimal determineTjmApplique(Timesheet timesheet, Tache tache) {
        Long freelanceId = timesheet.getFreelance() != null ? timesheet.getFreelance().getId() : null;
        if (freelanceId == null) {
            return null;
        }
        for (Affectation affectation : tache.getAffectations()) {
            if (affectation.getFreelance() != null
                    && freelanceId.equals(affectation.getFreelance().getId())
                    && affectation.getTjmApplique() != null) {
                return affectation.getTjmApplique();
            }
        }
        List<Affectation> affectations = affectationRepository.findActiveAffectationsByFreelanceAndDate(
                freelanceId, timesheet.getSemaineDebut());
        Long projetId = tache.getProjet() != null ? tache.getProjet().getId() : null;
        return affectations.stream()
                .filter(affectation -> affectation.getProjet() != null
                        && Objects.equals(affectation.getProjet().getId(), projetId))
                .map(Affectation::getTjmApplique)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(timesheet.getFreelance().getTjm());
    }

    private void updateTaskProgress(Timesheet timesheet, List<LigneTimesheet> lignesValidees) {
        lignesValidees.stream()
                .map(LigneTimesheet::getTache)
                .filter(Objects::nonNull)
                .distinct()
                .forEach(tache -> {
                    BigDecimal chargeEstimeeHeures = tache.getHeuresPrevues();
                    if (chargeEstimeeHeures.compareTo(BigDecimal.ZERO) <= 0) {
                        return;
                    }

                    BigDecimal heuresValidees = ligneTimesheetRepository.findAllByTacheId(tache.getId()).stream()
                            .filter(ligne -> {
                                if (ligne.getTimesheet() != null
                                        && ligne.getTimesheet().getId() != null
                                        && ligne.getTimesheet().getId().equals(timesheet.getId())) {
                                    return true;
                                }
                                return ligne.getTimesheet() != null
                                        && ligne.getTimesheet().getStatut() == TimesheetStatut.VALIDEE;
                            })
                            .map(LigneTimesheet::getHeures)
                            .filter(Objects::nonNull)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);

                    int avancement = heuresValidees
                            .divide(chargeEstimeeHeures, 4, RoundingMode.HALF_UP)
                            .multiply(BigDecimal.valueOf(100))
                            .setScale(0, RoundingMode.HALF_UP)
                            .min(BigDecimal.valueOf(100))
                            .intValue();
                    avancement = Math.max(tache.getAvancement() != null ? tache.getAvancement() : 0, avancement);

                    tache.setAvancement(avancement);
                    tache.setStatut(avancement >= 100
                            ? TacheStatut.TERMINEE
                            : avancement > 0 ? TacheStatut.EN_COURS : TacheStatut.A_FAIRE);
                    tacheRepository.save(tache);
                });
        lignesValidees.stream()
                .map(LigneTimesheet::getTache)
                .filter(Objects::nonNull)
                .map(Tache::getProjet)
                .filter(Objects::nonNull)
                .filter(project -> project.getStatut() == ProjetStatut.PLANIFIE)
                .distinct()
                .forEach(project -> ProjectProgress.promoteIfStarted(
                        project, tacheRepository.findAllByProjetId(project.getId())));
    }

    private TimesheetDto toDetailedDto(Timesheet t) {
        TimesheetDto dto = mapper.toTimesheetDto(t);
        if (t.getValideParId() != null) {
            dto.setValideParNomComplet(userDirectory.fullNames(java.util.Set.of(t.getValideParId())).get(t.getValideParId()));
        }
        List<LigneTimesheet> lignes = ligneTimesheetRepository.findAllByTimesheetId(t.getId());
        dto.setLignes(lignes.stream().map(mapper::toLigneTimesheetDto).collect(Collectors.toList()));

        BigDecimal totalHeures = lignes.stream()
                .map(LigneTimesheet::getHeures)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        dto.setTotalHeuresSemaine(totalHeures);

        BigDecimal tjm = determineTjmApplique(t);
        BigDecimal jours = totalHeures.divide(BigDecimal.valueOf(8), 4, RoundingMode.HALF_UP);
        dto.setMontantEstime(jours.multiply(tjm).setScale(2, RoundingMode.HALF_UP));

        pvReceptionRepository.findByTimesheetId(t.getId()).ifPresent(pv -> {
            dto.setPvId(pv.getId());
            dto.setNumeroPv(pv.getNumero());
        });

        return dto;
    }
}
