package com.cdg.freelance.integration;

import com.cdg.freelance.analyse.port.AnalysisDataSource;
import com.cdg.freelance.identity.service.UserDirectory;
import com.cdg.freelance.identity.security.UserPrincipal;
import com.cdg.freelance.projet.dto.ProjetDto;
import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.projet.entity.ProjetStatut;
import com.cdg.freelance.projet.repository.ProjetRepository;
import com.cdg.freelance.projet.service.ProjetService;
import com.cdg.freelance.timesheet.entity.LigneTimesheet;
import com.cdg.freelance.timesheet.entity.TimesheetStatut;
import com.cdg.freelance.timesheet.repository.LigneTimesheetRepository;
import com.cdg.freelance.timesheet.repository.TimesheetRepository;
import com.cdg.freelance.timesheet.service.TimesheetService;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/** Colle entre le module analyse et les modules projet, timesheet et identity. */
@Component
@Transactional(readOnly = true)
class AnalysisDataSourceAdapter implements AnalysisDataSource {

    private final ProjetRepository projetRepository;
    private final ProjetService projetService;
    private final TimesheetRepository timesheetRepository;
    private final LigneTimesheetRepository ligneTimesheetRepository;
    private final TimesheetService timesheetService;
    private final UserDirectory userDirectory;

    AnalysisDataSourceAdapter(ProjetRepository projetRepository,
                              ProjetService projetService,
                              TimesheetRepository timesheetRepository,
                              LigneTimesheetRepository ligneTimesheetRepository,
                              TimesheetService timesheetService,
                              UserDirectory userDirectory) {
        this.projetRepository = projetRepository;
        this.projetService = projetService;
        this.timesheetRepository = timesheetRepository;
        this.ligneTimesheetRepository = ligneTimesheetRepository;
        this.timesheetService = timesheetService;
        this.userDirectory = userDirectory;
    }

    @Override
    public List<ProjectRef> allProjects() {
        return projetRepository.findAll().stream().map(AnalysisDataSourceAdapter::toRef).toList();
    }

    @Override
    public List<ProjectRef> projectsOfChef(Long chefProjetId) {
        return projetRepository.findAllByChefProjetId(chefProjetId).stream()
                .map(AnalysisDataSourceAdapter::toRef).toList();
    }

    @Override
    public Map<Long, ProjectRef> projectsByIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return projetRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Projet::getId, AnalysisDataSourceAdapter::toRef));
    }

    @Override
    public BigDecimal budgetConsomme(Long projectId) {
        return projetService.calculateBudgetConsomme(projectId);
    }

    @Override
    public double ecartAvancement(Long projectId) {
        return projetService.getAvancementAndBudget(projectId).getEcartAvancement();
    }

    @Override
    public double expectedProgress(LocalDate start, LocalDate plannedEnd, LocalDate today) {
        return ProjetService.expectedProgress(start, plannedEnd, today);
    }

    @Override
    public List<SubmittedTimesheet> submittedTimesheets() {
        return timesheetRepository.findAllByStatut(TimesheetStatut.SOUMISE).stream()
                .filter(t -> t.getDateSoumission() != null && t.getLignes() != null)
                .map(t -> new SubmittedTimesheet(t.getDateSoumission(), t.getLignes().stream()
                        .map(LigneTimesheet::getTache)
                        .filter(Objects::nonNull)
                        .map(tache -> tache.getProjet())
                        .filter(Objects::nonNull)
                        .map(Projet::getId)
                        .collect(Collectors.toSet())))
                .toList();
    }

    @Override
    public List<TimeEntry> timeEntriesSince(LocalDate since) {
        return ligneTimesheetRepository.findAll().stream()
                .filter(l -> l.getTimesheet() != null && l.getTimesheet().getFreelance() != null
                        && l.getDateSaisie() != null && !l.getDateSaisie().isBefore(since)
                        && l.getTache() != null && l.getTache().getProjet() != null)
                .map(l -> new TimeEntry(l.getTimesheet().getFreelance().getId(), l.getTache().getProjet().getId(),
                        l.getDateSaisie(), l.getTimesheet().getSemaineDebut(), l.getHeures()))
                .toList();
    }

    @Override
    public long countSubmittedToValidate(UserPrincipal user) {
        return timesheetService.countSubmittedToValidate(user);
    }

    @Override
    public Optional<String> parameter(String key) {
        return userDirectory.parameter(key);
    }

    @Override
    public List<ProjetDto> visibleProjects(UserPrincipal user) {
        return projetService.listProjets(user);
    }

    private static ProjectRef toRef(Projet p) {
        return new ProjectRef(p.getId(), p.getCode(), p.getNom(),
                p.getChefProjetId(),
                p.getStatut() == ProjetStatut.TERMINE, p.getBudget());
    }
}
