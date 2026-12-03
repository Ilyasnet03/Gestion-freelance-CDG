package com.cdg.freelance.integration;

import com.cdg.freelance.analyse.port.AnalysisDataSource.ProjectRef;
import com.cdg.freelance.analyse.port.AnalysisDataSource.SubmittedTimesheet;
import com.cdg.freelance.analyse.port.AnalysisDataSource.TimeEntry;
import com.cdg.freelance.identity.entity.Role;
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
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/** API interne (clé X-Internal-Key) exposant à analyse-service les données dont il a besoin. */
@Hidden
@RestController
@RequestMapping("/internal/analysis")
@Transactional(readOnly = true)
public class InternalAnalysisController {

    private final ProjetRepository projetRepository;
    private final ProjetService projetService;
    private final TimesheetRepository timesheetRepository;
    private final LigneTimesheetRepository ligneTimesheetRepository;
    private final TimesheetService timesheetService;

    public InternalAnalysisController(ProjetRepository projetRepository,
                                      ProjetService projetService,
                                      TimesheetRepository timesheetRepository,
                                      LigneTimesheetRepository ligneTimesheetRepository,
                                      TimesheetService timesheetService) {
        this.projetRepository = projetRepository;
        this.projetService = projetService;
        this.timesheetRepository = timesheetRepository;
        this.ligneTimesheetRepository = ligneTimesheetRepository;
        this.timesheetService = timesheetService;
    }

    @GetMapping("/projects")
    public List<ProjectRef> allProjects() {
        return projetRepository.findAll().stream().map(InternalAnalysisController::toRef).toList();
    }

    @GetMapping("/projects/chef/{chefId}")
    public List<ProjectRef> projectsOfChef(@PathVariable Long chefId) {
        return projetRepository.findAllByChefProjetId(chefId).stream()
                .map(InternalAnalysisController::toRef).toList();
    }

    @GetMapping("/projects/by-ids")
    public Map<Long, ProjectRef> projectsByIds(@RequestParam Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return projetRepository.findAllById(ids).stream()
                .collect(Collectors.toMap(Projet::getId, InternalAnalysisController::toRef));
    }

    @GetMapping("/projects/{id}/budget-consomme")
    public BigDecimal budgetConsomme(@PathVariable Long id) {
        return projetService.calculateBudgetConsomme(id);
    }

    @GetMapping("/projects/{id}/ecart-avancement")
    public double ecartAvancement(@PathVariable Long id) {
        return projetService.getAvancementAndBudget(id).getEcartAvancement();
    }

    @GetMapping("/timesheets/submitted")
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

    @GetMapping("/time-entries")
    public List<TimeEntry> timeEntriesSince(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate since) {
        return ligneTimesheetRepository.findAll().stream()
                .filter(l -> l.getTimesheet() != null && l.getTimesheet().getFreelance() != null
                        && l.getDateSaisie() != null && !l.getDateSaisie().isBefore(since)
                        && l.getTache() != null && l.getTache().getProjet() != null)
                .map(l -> new TimeEntry(l.getTimesheet().getFreelance().getId(), l.getTache().getProjet().getId(),
                        l.getDateSaisie(), l.getTimesheet().getSemaineDebut(), l.getHeures()))
                .toList();
    }

    @GetMapping("/timesheets/to-validate-count")
    public long countSubmittedToValidate(@RequestParam Long userId, @RequestParam Role role) {
        return timesheetService.countSubmittedToValidate(principal(userId, role));
    }

    @GetMapping("/visible-projects")
    public List<ProjetDto> visibleProjects(@RequestParam Long userId, @RequestParam Role role) {
        return projetService.listProjets(principal(userId, role));
    }

    private static UserPrincipal principal(Long userId, Role role) {
        return new UserPrincipal(userId, null, null, null, role, true);
    }

    private static ProjectRef toRef(Projet p) {
        return new ProjectRef(p.getId(), p.getCode(), p.getNom(),
                p.getChefProjetId(),
                p.getStatut() == ProjetStatut.TERMINE, p.getBudget());
    }
}
