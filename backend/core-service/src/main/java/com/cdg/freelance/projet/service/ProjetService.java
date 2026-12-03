package com.cdg.freelance.projet.service;

import com.cdg.freelance.projet.dto.AffectationDto;
import com.cdg.freelance.projet.dto.CreateAffectationRequest;
import com.cdg.freelance.projet.dto.CreateProjetRequest;
import com.cdg.freelance.projet.dto.ProjetAvancementDto;
import com.cdg.freelance.projet.dto.ProjetDto;
import com.cdg.freelance.projet.dto.UpdateProjetRequest;
import com.cdg.freelance.identity.dto.TypeProjetDto;
import com.cdg.freelance.projet.entity.Affectation;
import com.cdg.freelance.freelance.entity.Freelance;
import com.cdg.freelance.timesheet.entity.LigneTimesheet;
import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.projet.entity.ProjetStatut;
import com.cdg.freelance.facturation.entity.PvReception;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.projet.entity.Tache;
import com.cdg.freelance.timesheet.entity.Timesheet;
import com.cdg.freelance.timesheet.entity.TimesheetStatut;
import com.cdg.freelance.identity.dto.TypeProjetDto;
import com.cdg.freelance.identity.service.UserInfo;
import com.cdg.freelance.shared.exception.BusinessException;
import com.cdg.freelance.shared.exception.ResourceNotFoundException;
import com.cdg.freelance.shared.mapper.EntityMapper;
import com.cdg.freelance.projet.repository.AffectationRepository;
import com.cdg.freelance.freelance.repository.FreelanceRepository;
import com.cdg.freelance.timesheet.repository.LigneTimesheetRepository;
import com.cdg.freelance.projet.repository.ProjetRepository;
import com.cdg.freelance.facturation.repository.PvReceptionRepository;
import com.cdg.freelance.projet.repository.TacheRepository;
import com.cdg.freelance.identity.service.UserDirectory;
import com.cdg.freelance.identity.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class ProjetService {

    private final ProjetRepository projetRepository;
    private final UserDirectory userDirectory;
    private final FreelanceRepository freelanceRepository;
    private final AffectationRepository affectationRepository;
    private final TacheRepository tacheRepository;
    private final LigneTimesheetRepository ligneTimesheetRepository;
    private final PvReceptionRepository pvReceptionRepository;
    private final EntityMapper mapper;

    public ProjetService(ProjetRepository projetRepository,
                         UserDirectory userDirectory,
                         FreelanceRepository freelanceRepository,
                         AffectationRepository affectationRepository,
                         TacheRepository tacheRepository,
                         LigneTimesheetRepository ligneTimesheetRepository,
                         PvReceptionRepository pvReceptionRepository,
                         EntityMapper mapper) {
        this.projetRepository = projetRepository;
        this.userDirectory = userDirectory;
        this.freelanceRepository = freelanceRepository;
        this.affectationRepository = affectationRepository;
        this.tacheRepository = tacheRepository;
        this.ligneTimesheetRepository = ligneTimesheetRepository;
        this.pvReceptionRepository = pvReceptionRepository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<ProjetDto> listProjets(UserPrincipal currentUser) {
        List<Projet> projets;
        if (currentUser.getRole() == Role.ADMIN) {
            projets = projetRepository.findAll();
        } else if (currentUser.getRole() == Role.CHEF_PROJET) {
            projets = projetRepository.findAllByChefProjetId(currentUser.getId());
        } else {
            throw new AccessDeniedException("Seuls les administrateurs et chefs de projet peuvent consulter les projets");
        }

        Labels names = labels(projets);
        Map<Long, BigDecimal> budgets = calculateBudgetsConsommes();
        return projets.stream().map(p -> {
            ProjetDto dto = toDto(p, names);
            enrichProjetDtoWithAggregates(dto, p.getId(), p.getBudget(), budgets);
            return dto;
        }).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Page<ProjetDto> listProjets(UserPrincipal currentUser, Pageable pageable) {
        Page<Projet> projets;
        if (currentUser.getRole() == Role.ADMIN) {
            projets = projetRepository.findAll(pageable);
        } else if (currentUser.getRole() == Role.CHEF_PROJET) {
            projets = projetRepository.findAllByChefProjetId(currentUser.getId(), pageable);
        } else {
            throw new AccessDeniedException("Seuls les administrateurs et chefs de projet peuvent consulter les projets");
        }
        if (projets.isEmpty()) {
            return projets.map(mapper::toProjetDto);
        }
        List<Long> projetIds = projets.getContent().stream().map(Projet::getId).toList();
        List<Long> timesheetIds = ligneTimesheetRepository.findAllByTacheProjetIdIn(projetIds).stream()
                .map(LigneTimesheet::getTimesheet)
                .filter(Objects::nonNull)
                .map(Timesheet::getId)
                .distinct()
                .toList();
        List<LigneTimesheet> lines = timesheetIds.isEmpty()
                ? List.of() : ligneTimesheetRepository.findAllByTimesheetIdIn(timesheetIds);
        List<PvReception> pvs = timesheetIds.isEmpty()
                ? List.of() : pvReceptionRepository.findAllByTimesheetIdIn(timesheetIds);
        Map<Long, BigDecimal> budgets = calculateBudgetsConsommes(
                lines, pvs, tacheRepository.findAllByProjetIdIn(projetIds));
        Labels names = labels(projets.getContent());
        return projets.map(p -> {
            ProjetDto dto = toDto(p, names);
            enrichProjetDtoWithAggregates(dto, p.getId(), p.getBudget(), budgets);
            return dto;
        });
    }

    private record Labels(Map<Long, String> chefs, Map<Long, String> types) {}

    private Labels labels(java.util.Collection<Projet> projets) {
        Map<Long, String> chefs = userDirectory.fullNames(projets.stream().map(Projet::getChefProjetId).filter(Objects::nonNull).collect(Collectors.toSet()));
        Map<Long, String> types = new java.util.HashMap<>();
        userDirectory.listTypesProjet().forEach(tp -> types.put(tp.getId(), tp.getLibelle()));
        return new Labels(chefs, types);
    }

    private ProjetDto toDto(Projet p, Labels names) {
        ProjetDto dto = mapper.toProjetDto(p);
        if (dto != null) {
            dto.setChefProjetNomComplet(names.chefs().get(p.getChefProjetId()));
            dto.setTypeProjetLibelle(names.types().get(p.getTypeProjetId()));
        }
        return dto;
    }

    @Transactional(readOnly = true)
    public List<TypeProjetDto> listTypesProjet() {
        return userDirectory.listTypesProjet();
    }

    @Transactional(readOnly = true)
    public ProjetDto getProjetById(Long id, UserPrincipal currentUser) {
        Projet p = projetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Projet non trouvé avec l'id : " + id));
        ensureProjectAccess(p, currentUser);
        ProjetDto dto = toDto(p, labels(List.of(p)));
        enrichProjetDtoWithAggregates(dto, p.getId(), p.getBudget());
        return dto;
    }

    @Transactional
    public ProjetDto createProjet(CreateProjetRequest req, UserPrincipal currentUser) {
        requireProjectManager(currentUser);
        if (projetRepository.existsByCode(req.getCode().trim().toUpperCase())) {
            throw new BusinessException("Un projet avec ce code existe déjà : " + req.getCode());
        }

        LocalDate dateFinPrevue = resolveProjectEndDate(req.getDateDebut(), req.getDateFinPrevue());
        if (dateFinPrevue.isBefore(req.getDateDebut())) {
            throw new BusinessException("La date de fin prévue doit être postérieure à la date de début");
        }

        TypeProjetDto tp = userDirectory.findTypeProjet(req.getTypeProjetId())
                .orElseThrow(() -> new ResourceNotFoundException("Type de projet non trouvé : " + req.getTypeProjetId()));

        UserInfo cdp = userDirectory.findUser(req.getChefProjetId())
                .orElseThrow(() -> new ResourceNotFoundException("Chef de projet non trouvé : " + req.getChefProjetId()));

        if (cdp.getRole() != Role.CHEF_PROJET && cdp.getRole() != Role.ADMIN) {
            throw new BusinessException("L'utilisateur sélectionné n'a pas le rôle CHEF_PROJET");
        }
        if (currentUser.getRole() == Role.CHEF_PROJET && !cdp.getId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Un chef de projet ne peut créer un projet que pour son propre compte");
        }

        Projet p = new Projet();
        p.setCode(req.getCode().trim().toUpperCase());
        p.setNom(req.getNom().trim());
        p.setDescription(req.getDescription());
        p.setBudget(req.getBudget());
        p.setHeuresPrevues(req.getHeuresPrevues());
        p.setNombreTachesPrevues(req.getNombreTachesPrevues());
        p.setDateDebut(req.getDateDebut());
        p.setDateFinPrevue(dateFinPrevue);
        p.setStatut(ProjetStatut.PLANIFIE);
        p.setTypeProjetId(tp.getId());
        p.setChefProjetId(cdp.getId());

        Projet saved = projetRepository.save(p);
        return toDto(saved, labels(List.of(saved)));
    }

    @Transactional
    public ProjetDto updateProjet(Long id, UpdateProjetRequest req, UserPrincipal currentUser) {
        requireProjectManager(currentUser);
        Projet p = projetRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Projet non trouvé avec l'id : " + id));
        ensureProjectAccess(p, currentUser);

        if (currentUser.getRole() == Role.CHEF_PROJET
                && req.getChefProjetId() != null
                && !req.getChefProjetId().equals(currentUser.getId())) {
            throw new AccessDeniedException("Un chef de projet ne peut pas transférer son projet à un autre compte");
        }

        LocalDate dateFinPrevue = resolveProjectEndDate(req.getDateDebut(), req.getDateFinPrevue());
        if (dateFinPrevue.isBefore(req.getDateDebut())) {
            throw new BusinessException("La date de fin prévue doit être postérieure à la date de début");
        }

        p.setNom(req.getNom().trim());
        p.setDescription(req.getDescription());
        p.setBudget(req.getBudget());
        if (req.getHeuresPrevues() != null) p.setHeuresPrevues(req.getHeuresPrevues());
        if (req.getNombreTachesPrevues() != null) p.setNombreTachesPrevues(req.getNombreTachesPrevues());
        p.setDateDebut(req.getDateDebut());
        p.setDateFinPrevue(dateFinPrevue);

        if (req.getStatut() != null) {
            p.setStatut(req.getStatut());
        }
        if (p.getStatut() == ProjetStatut.PLANIFIE) {
            ProjectProgress.promoteIfStarted(p, tacheRepository.findAllByProjetId(p.getId()));
        }

        if (req.getTypeProjetId() != null) {
            TypeProjetDto tp = userDirectory.findTypeProjet(req.getTypeProjetId())
                    .orElseThrow(() -> new ResourceNotFoundException("Type de projet introuvable"));
            p.setTypeProjetId(tp.getId());
        }

        if (req.getChefProjetId() != null) {
            UserInfo cdp = userDirectory.findUser(req.getChefProjetId())
                    .orElseThrow(() -> new ResourceNotFoundException("Chef de projet introuvable"));
            p.setChefProjetId(cdp.getId());
        }

        Projet updated = projetRepository.save(p);
        return mapper.toProjetDto(updated);
    }

    @Transactional
    public AffectationDto addAffectation(Long projetId, CreateAffectationRequest req, UserPrincipal currentUser) {
        requireProjectManager(currentUser);
        if (req.getDateFin() != null && req.getDateFin().isBefore(req.getDateDebut())) {
            throw new BusinessException("La date de fin de l'affectation doit être postérieure ou égale à sa date de début");
        }
        Projet projet = projetRepository.findById(projetId)
                .orElseThrow(() -> new ResourceNotFoundException("Projet non trouvé avec l'id : " + projetId));
        ensureProjectAccess(projet, currentUser);

        Freelance freelance = freelanceRepository.findById(req.getFreelanceId())
                .orElseThrow(() -> new ResourceNotFoundException("Freelance non trouvé avec l'id : " + req.getFreelanceId()));

        java.util.Set<Long> overlappingProjectIds = new java.util.HashSet<>();
        for (Affectation existing : affectationRepository.findAllByFreelanceId(freelance.getId())) {
            if (existing.getProjet() == null || existing.getProjet().getId() == null) {
                continue;
            }
            if (periodsOverlap(req.getDateDebut(), req.getDateFin(),
                    existing.getDateDebut(), existing.getDateFin())) {
                overlappingProjectIds.add(existing.getProjet().getId());
            }
        }

        overlappingProjectIds.remove(projet.getId());
        if (overlappingProjectIds.size() >= 2) {
            throw new BusinessException("RG2 : Le freelance " + userDirectory.fullName(freelance.getUtilisateurId()) +
                    " est déjà affecté à deux projets distincts pendant cette période.");
        }

        Affectation affectation = new Affectation();
        affectation.setProjet(projet);
        affectation.setFreelance(freelance);
        affectation.setTjmApplique(req.getTjmApplique());
        affectation.setDateDebut(req.getDateDebut());
        affectation.setDateFin(req.getDateFin());

        Affectation saved = affectationRepository.save(affectation);
        return mapper.toAffectationDto(saved);
    }

    private boolean periodsOverlap(LocalDate startA, LocalDate endA, LocalDate startB, LocalDate endB) {
        if (startA != null && endB != null && endB.isBefore(startA)) {
            return false;
        }
        if (startB != null && endA != null && endA.isBefore(startB)) {
            return false;
        }
        return true;
    }

    private LocalDate resolveProjectEndDate(LocalDate dateDebut, LocalDate dateFinPrevue) {
        return dateFinPrevue != null ? dateFinPrevue : dateDebut.plusMonths(2);
    }

    @Transactional(readOnly = true)
    public List<AffectationDto> listAffectationsByProjet(Long projetId, UserPrincipal currentUser) {
        Projet projet = projetRepository.findById(projetId)
                .orElseThrow(() -> new ResourceNotFoundException("Projet non trouvé avec l'id : " + projetId));
        ensureProjectAccess(projet, currentUser);
        return affectationRepository.findAllByProjetId(projetId).stream()
                .map(mapper::toAffectationDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public ProjetAvancementDto getAvancementAndBudget(Long projetId) {
        Projet projet = projetRepository.findById(projetId)
                .orElseThrow(() -> new ResourceNotFoundException("Projet non trouvé avec l'id : " + projetId));

        ProjetAvancementDto dto = new ProjetAvancementDto();
        dto.setProjetId(projet.getId());
        dto.setCode(projet.getCode());
        dto.setNom(projet.getNom());
        dto.setBudget(projet.getBudget());
        dto.setDateDebut(projet.getDateDebut());
        dto.setDateFinPrevue(projet.getDateFinPrevue());

        // Calcul du budget consommé via les lignes de timesheets validées
        BigDecimal budgetConsomme = calculateBudgetsConsommes()
                .getOrDefault(projetId, BigDecimal.ZERO);
        dto.setBudgetConsomme(budgetConsomme);

        // Taux de consommation : (budgetConsommé / budget) * 100
        double taux = 0.0;
        if (projet.getBudget().compareTo(BigDecimal.ZERO) > 0) {
            taux = budgetConsomme.divide(projet.getBudget(), 4, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100)).doubleValue();
        }
        dto.setTauxConsommation(Math.round(taux * 100.0) / 100.0);

        // Avancement réel : moyenne pondérée ou simple des tâches du projet
        List<Tache> taches = tacheRepository.findAllByProjetId(projetId);
        int avancementReel = ProjectProgress.calculate(taches);
        dto.setAvancementReel(avancementReel);

        // Jours écoulés et durée prévue
        LocalDate today = LocalDate.now();
        long dureePrevue = Math.max(1, ChronoUnit.DAYS.between(projet.getDateDebut(), projet.getDateFinPrevue()));
        long joursEcoules = Math.max(0, ChronoUnit.DAYS.between(projet.getDateDebut(), today));
        if (today.isAfter(projet.getDateFinPrevue())) {
            joursEcoules = dureePrevue;
        }
        dto.setDureePrevueJours(dureePrevue);
        dto.setJoursEcoules(joursEcoules);

        // Avancement attendu : (jours écoulés / durée prévue) * 100
        double avancementAttendu = Math.min(100.0, ((double) joursEcoules / (double) dureePrevue) * 100.0);
        dto.setAvancementAttendu(expectedProgress(projet.getDateDebut(), projet.getDateFinPrevue(), today));

        // Écart d'avancement (formule section 10.3) : avancementAttendu - avancementReel
        double ecart = avancementAttendu - (double) avancementReel;
        dto.setEcartAvancement(Math.round(ecart * 100.0) / 100.0);

        return dto;
    }

    public static double expectedProgress(LocalDate debut, LocalDate fin, LocalDate today) {
        long duree = Math.max(1, ChronoUnit.DAYS.between(debut, fin));
        long ecoules = today.isAfter(fin) ? duree : Math.max(0, ChronoUnit.DAYS.between(debut, today));
        double attendu = Math.min(100.0, ((double) ecoules / duree) * 100.0);
        return Math.round(attendu * 100.0) / 100.0;
    }

    @Transactional(readOnly = true)
    public ProjetAvancementDto getAvancementAndBudget(Long projetId, UserPrincipal currentUser) {
        Projet projet = projetRepository.findById(projetId)
                .orElseThrow(() -> new ResourceNotFoundException("Projet non trouvé avec l'id : " + projetId));
        ensureProjectAccess(projet, currentUser);
        return getAvancementAndBudget(projetId);
    }

    @Transactional(readOnly = true)
    public void ensureProjectAccess(Long projetId, UserPrincipal currentUser) {
        Projet projet = projetRepository.findById(projetId)
                .orElseThrow(() -> new ResourceNotFoundException("Projet non trouvé avec l'id : " + projetId));
        ensureProjectAccess(projet, currentUser);
    }

    private void ensureProjectAccess(Projet projet, UserPrincipal currentUser) {
        if (currentUser.getRole() == Role.ADMIN) {
            return;
        }
        if (currentUser.getRole() == Role.CHEF_PROJET
                && projet.getChefProjetId() != null
                && projet.getChefProjetId().equals(currentUser.getId())) {
            return;
        }
        throw new AccessDeniedException("Ce projet ne relève pas de votre périmètre");
    }

    private void requireProjectManager(UserPrincipal currentUser) {
        if (currentUser.getRole() != Role.CHEF_PROJET) {
            throw new AccessDeniedException("Seul un chef de projet peut modifier les projets");
        }
    }

    public BigDecimal calculateBudgetConsomme(Long projetId) {
        Map<Long, BigDecimal> budgets = calculateBudgetsConsommes();
        return budgets.getOrDefault(projetId, BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
    }

    public Map<Long, BigDecimal> calculateBudgetsConsommes() {
        return calculateBudgetsConsommes(ligneTimesheetRepository.findAll(),
                pvReceptionRepository.findAll(), tacheRepository.findAll());
    }

    private Map<Long, BigDecimal> calculateBudgetsConsommes(
            List<LigneTimesheet> allLines, List<PvReception> pvs, List<Tache> taches) {
        Map<Long, BigDecimal> budgets = new HashMap<>();
        Set<Long> invoicedTimesheetIds = new HashSet<>();
        Map<Long, List<LigneTimesheet>> linesByTimesheet = new HashMap<>();
        for (LigneTimesheet line : allLines) {
            if (line.getTimesheet() != null) {
                linesByTimesheet.computeIfAbsent(line.getTimesheet().getId(), key -> new java.util.ArrayList<>())
                        .add(line);
            }
        }

        for (PvReception pv : pvs) {
            Timesheet timesheet = pv.getTimesheet();
            if (timesheet == null || timesheet.getStatut() != TimesheetStatut.VALIDEE
                    || pv.getMontant() == null) {
                continue;
            }

            List<LigneTimesheet> lignesTimesheet =
                    linesByTimesheet.getOrDefault(timesheet.getId(), List.of());
            if (lignesTimesheet.isEmpty()) {
                continue;
            }

            BigDecimal totalHeures = lignesTimesheet.stream()
                    .map(LigneTimesheet::getHeures)
                    .filter(Objects::nonNull)
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            Map<Long, BigDecimal> heuresByProjet = new HashMap<>();
            for (LigneTimesheet ligne : lignesTimesheet) {
                if (ligne.getTache() != null && ligne.getTache().getProjet() != null
                        && ligne.getHeures() != null) {
                    heuresByProjet.merge(ligne.getTache().getProjet().getId(),
                            ligne.getHeures(), BigDecimal::add);
                }
            }

            if (totalHeures.compareTo(BigDecimal.ZERO) > 0) {
                invoicedTimesheetIds.add(timesheet.getId());
                for (Map.Entry<Long, BigDecimal> entry : heuresByProjet.entrySet()) {
                    BigDecimal partProjet = entry.getValue().divide(totalHeures, 6, RoundingMode.HALF_UP);
                    BigDecimal montantProjet = pv.getMontant()
                            .multiply(partProjet)
                            .setScale(2, RoundingMode.HALF_UP);
                    budgets.merge(entry.getKey(), montantProjet, BigDecimal::add);
                }
            }
        }

        Map<Long, List<LigneTimesheet>> validatedLinesByTask = new HashMap<>();
        for (LigneTimesheet line : allLines) {
            if (line.getTache() != null && line.getTimesheet() != null
                    && line.getTimesheet().getStatut() == TimesheetStatut.VALIDEE
                    && !invoicedTimesheetIds.contains(line.getTimesheet().getId())) {
                validatedLinesByTask.computeIfAbsent(line.getTache().getId(), key -> new java.util.ArrayList<>())
                        .add(line);
            }
        }
        for (Tache t : taches) {
            for (LigneTimesheet l : validatedLinesByTask.getOrDefault(t.getId(), List.of())) {
                BigDecimal jours = l.getHeures().divide(BigDecimal.valueOf(8), 4, RoundingMode.HALF_UP);
                if (t.getProjet() != null) {
                    BigDecimal tjm = t.getAffectations().stream()
                            .filter(affectation -> l.getTimesheet().getFreelance() != null
                                    && affectation.getFreelance() != null
                                    && l.getTimesheet().getFreelance().getId()
                                            .equals(affectation.getFreelance().getId()))
                            .map(Affectation::getTjmApplique)
                            .filter(Objects::nonNull)
                            .findFirst()
                            .orElse(BigDecimal.valueOf(4500));
                    budgets.merge(t.getProjet().getId(),
                            jours.multiply(tjm).setScale(2, RoundingMode.HALF_UP),
                            BigDecimal::add);
                }
            }
        }

        return budgets;
    }

    private void enrichProjetDtoWithAggregates(ProjetDto dto, Long projetId, BigDecimal budget) {
        enrichProjetDtoWithAggregates(dto, projetId, budget, calculateBudgetsConsommes());
    }

    private void enrichProjetDtoWithAggregates(ProjetDto dto, Long projetId, BigDecimal budget,
                                               Map<Long, BigDecimal> budgets) {
        BigDecimal consomme = budgets.getOrDefault(projetId, BigDecimal.ZERO)
                .setScale(2, RoundingMode.HALF_UP);
        dto.setBudgetConsomme(consomme);
        double taux = 0.0;
        if (budget != null && budget.compareTo(BigDecimal.ZERO) > 0) {
            taux = consomme.divide(budget, 4, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100)).doubleValue();
        }
        dto.setTauxConsommation(Math.round(taux * 100.0) / 100.0);

        List<Tache> taches = tacheRepository.findAllByProjetId(projetId);
        dto.setAvancementGlobal(ProjectProgress.calculate(taches));
    }
}
