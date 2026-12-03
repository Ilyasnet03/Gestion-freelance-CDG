package com.cdg.freelance.analyse.service;

import com.cdg.freelance.analyse.dto.AlerteDto;
import com.cdg.freelance.analyse.entity.Alerte;
import com.cdg.freelance.analyse.entity.AlerteNiveau;
import com.cdg.freelance.analyse.entity.AlerteType;
import com.cdg.freelance.analyse.port.AnalysisDataSource;
import com.cdg.freelance.analyse.port.AnalysisDataSource.ProjectRef;
import com.cdg.freelance.analyse.port.AnalysisDataSource.SubmittedTimesheet;
import com.cdg.freelance.analyse.port.AnalysisDataSource.TimeEntry;
import com.cdg.freelance.analyse.repository.AlerteRepository;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.identity.security.UserPrincipal;
import com.cdg.freelance.projet.dto.ProjetDto;
import com.cdg.freelance.shared.exception.BusinessException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class AnalyseService {

    private final AnalysisDataSource dataSource;
    private final AlerteRepository alerteRepository;
    private final AlerteService alerteService;

    public AnalyseService(AnalysisDataSource dataSource,
                          AlerteRepository alerteRepository,
                          AlerteService alerteService) {
        this.dataSource = dataSource;
        this.alerteRepository = alerteRepository;
        this.alerteService = alerteService;
    }

    @Transactional
    public Map<String, Object> runDailyAnalysis() {
        return runDailyAnalysisForProjects(dataSource.allProjects());
    }

    @Transactional
    public Map<String, Object> runDailyAnalysis(UserPrincipal currentUser) {
        List<ProjectRef> projets;
        if (currentUser.getRole() == Role.ADMIN) {
            projets = dataSource.allProjects();
        } else if (currentUser.getRole() == Role.CHEF_PROJET) {
            projets = dataSource.projectsOfChef(currentUser.getId());
        } else {
            throw new AccessDeniedException("Seuls les chefs de projet et administrateurs peuvent lancer les analyses");
        }
        return runDailyAnalysisForProjects(projets);
    }

    private Map<String, Object> runDailyAnalysisForProjects(List<ProjectRef> projets) {

        int attentionBudget = readThreshold("SEUIL_BUDGET_ATTENTION", 80);
        int criticalBudget = readThreshold("SEUIL_BUDGET_CRITIQUE", 100);
        int attentionDelay = readThreshold("SEUIL_RETARD_ATTENTION", 15);
        int criticalDelay = readThreshold("SEUIL_RETARD_CRITIQUE", 30);
        int validationDelayDays = readThreshold("DELAI_VALIDATION_JOURS", 3);
        BigDecimal dailyHoursInfo = BigDecimal.valueOf(readThreshold("MAX_HEURES_JOUR_INFO", 10));
        BigDecimal weeklyHoursInfo = BigDecimal.valueOf(readThreshold("MAX_HEURES_SEMAINE_INFO", 48));
        LocalDate today = LocalDate.now();

        int createdOrUpdated = 0;
        int resolved = 0;

        for (ProjectRef projet : projets) {
            if (projet.termine()) {
                resolved += resolveAlert(projet, AlerteType.DEPASSEMENT_BUDGET);
                resolved += resolveAlert(projet, AlerteType.RETARD_PROJET);
                resolved += resolveAlert(projet, AlerteType.TIMESHEET_EN_RETARD);
                continue;
            }

            BigDecimal budget = projet.budget() == null ? BigDecimal.ZERO : projet.budget();
            double budgetRate = budget.signum() > 0
                    ? dataSource.budgetConsomme(projet.id())
                        .multiply(BigDecimal.valueOf(100))
                        .divide(budget, 2, java.math.RoundingMode.HALF_UP)
                        .doubleValue()
                    : 0.0;
            AlerteNiveau budgetLevel = budgetRate >= criticalBudget ? AlerteNiveau.CRITIQUE
                    : budgetRate >= attentionBudget ? AlerteNiveau.ATTENTION : null;
            createdOrUpdated += syncAlert(projet, AlerteType.DEPASSEMENT_BUDGET, budgetLevel,
                    "Consommation budgétaire à " + String.format(java.util.Locale.ROOT, "%.2f", budgetRate)
                            + " % (seuil d'attention : " + attentionBudget + " %).");

            double scheduleGap = dataSource.ecartAvancement(projet.id());
            AlerteNiveau delayLevel = scheduleGap >= criticalDelay ? AlerteNiveau.CRITIQUE
                    : scheduleGap >= attentionDelay ? AlerteNiveau.ATTENTION : null;
            createdOrUpdated += syncAlert(projet, AlerteType.RETARD_PROJET, delayLevel,
                    "Retard d'avancement de " + String.format(java.util.Locale.ROOT, "%.2f", scheduleGap)
                            + " points par rapport au calendrier.");
        }

        Map<Long, Long> overdueTimesheetsByProject = new HashMap<>();
        for (SubmittedTimesheet timesheet : dataSource.submittedTimesheets()) {
            long waitingDays = ChronoUnit.DAYS.between(timesheet.dateSoumission().toLocalDate(), today);
            if (waitingDays < validationDelayDays) {
                continue;
            }
            timesheet.projectIds().forEach(projectId ->
                    overdueTimesheetsByProject.merge(projectId, waitingDays, Math::max));
        }

        for (ProjectRef projet : projets) {
            if (projet.termine()) {
                resolved += resolveAlert(projet, AlerteType.TIMESHEET_EN_RETARD);
                continue;
            }
            Long oldestDelay = overdueTimesheetsByProject.get(projet.id());
            AlerteNiveau level = oldestDelay == null ? null
                    : oldestDelay >= validationDelayDays * 2L ? AlerteNiveau.CRITIQUE : AlerteNiveau.ATTENTION;
            createdOrUpdated += syncAlert(projet, AlerteType.TIMESHEET_EN_RETARD, level,
                    oldestDelay == null ? null : "Une ou plusieurs feuilles de temps sont en attente depuis "
                            + oldestDelay + " jours.");
        }

        Map<FreelanceDay, BigDecimal> hoursByFreelanceDay = new HashMap<>();
        Map<FreelanceDay, java.util.Set<Long>> projectsByFreelanceDay = new HashMap<>();
        Map<FreelanceWeek, BigDecimal> hoursByFreelanceWeek = new HashMap<>();
        Map<FreelanceWeek, java.util.Set<Long>> projectsByFreelanceWeek = new HashMap<>();
        for (TimeEntry entry : dataSource.timeEntriesSince(today.minusDays(6))) {
            FreelanceDay day = new FreelanceDay(entry.freelanceId(), entry.date());
            hoursByFreelanceDay.merge(day, entry.hours(), BigDecimal::add);
            projectsByFreelanceDay.computeIfAbsent(day, ignored -> new java.util.HashSet<>()).add(entry.projectId());

            FreelanceWeek week = new FreelanceWeek(entry.freelanceId(), entry.weekStart());
            hoursByFreelanceWeek.merge(week, entry.hours(), BigDecimal::add);
            projectsByFreelanceWeek.computeIfAbsent(week, ignored -> new java.util.HashSet<>()).add(entry.projectId());
        }

        Map<Long, BigDecimal> dailyAnomalies = new HashMap<>();
        hoursByFreelanceDay.forEach((day, hours) -> {
            if (hours.compareTo(dailyHoursInfo) > 0) {
                projectsByFreelanceDay.get(day).forEach(projectId ->
                        dailyAnomalies.merge(projectId, hours, BigDecimal::max));
            }
        });
        Map<Long, BigDecimal> weeklyOverloads = new HashMap<>();
        hoursByFreelanceWeek.forEach((week, hours) -> {
            if (hours.compareTo(weeklyHoursInfo) > 0) {
                projectsByFreelanceWeek.get(week).forEach(projectId ->
                        weeklyOverloads.merge(projectId, hours, BigDecimal::max));
            }
        });

        for (ProjectRef projet : projets) {
            if (projet.termine()) {
                resolved += resolveAlert(projet, AlerteType.ANOMALIE_SAISIE);
                resolved += resolveAlert(projet, AlerteType.SURCHARGE_FREELANCE);
                continue;
            }
            BigDecimal dailyHours = dailyAnomalies.get(projet.id());
            AlerteNiveau anomalyLevel = dailyHours == null ? null : AlerteNiveau.ATTENTION;
            createdOrUpdated += syncAlert(projet, AlerteType.ANOMALIE_SAISIE, anomalyLevel,
                    dailyHours == null ? null : "Saisie journaliere inhabituelle : " + dailyHours
                            + " h (seuil d'information : " + dailyHoursInfo + " h).");

            BigDecimal weeklyHours = weeklyOverloads.get(projet.id());
            AlerteNiveau overloadLevel = weeklyHours == null ? null
                    : weeklyHours.compareTo(weeklyHoursInfo.add(BigDecimal.valueOf(8))) > 0
                        ? AlerteNiveau.CRITIQUE : AlerteNiveau.ATTENTION;
            createdOrUpdated += syncAlert(projet, AlerteType.SURCHARGE_FREELANCE, overloadLevel,
                    weeklyHours == null ? null : "Charge hebdomadaire elevee : " + weeklyHours
                            + " h (seuil d'information : " + weeklyHoursInfo + " h).");
        }

        return Map.of(
                "dateAnalyse", today.toString(),
                "projetsAnalyses", projets.size(),
                "alertesCreeesOuActualisees", createdOrUpdated,
                "alertesResolues", resolved
        );
    }

    @Transactional(readOnly = true)
    public byte[] generateMonthlyReportPdf(YearMonth month, UserPrincipal currentUser) {
        List<ProjetDto> projects = dataSource.visibleProjects(currentUser);
        List<AlerteDto> monthAlerts = alerteService.listAlertes(currentUser).stream()
                .filter(alert -> alert.getDateCreation() != null
                        && YearMonth.from(alert.getDateCreation()).equals(month))
                .collect(Collectors.toList());
        BigDecimal totalBudget = projects.stream()
                .map(ProjetDto::getBudget)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal consumedBudget = projects.stream()
                .map(ProjetDto::getBudgetConsomme)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        return MonthlyReportPdf.render(month, currentUser.getRole().name(), projects, monthAlerts,
                totalBudget, consumedBudget);
    }

    private int readThreshold(String key, int fallback) {
        Optional<String> parameter = dataSource.parameter(key);
        if (parameter.isEmpty()) {
            return fallback;
        }
        try {
            return Integer.parseInt(parameter.get());
        } catch (NumberFormatException exception) {
            throw new BusinessException("Valeur non numerique pour le parametre " + key);
        }
    }

    private int syncAlert(ProjectRef projet, AlerteType type, AlerteNiveau level, String message) {
        Optional<Alerte> existing = alerteRepository.findByProjetIdAndTypeAndTraitee(projet.id(), type, false);
        if (level == null) {
            if (existing.isEmpty()) {
                return 0;
            }
            Alerte alert = existing.get();
            alert.setTraitee(true);
            alerteRepository.save(alert);
            return 1;
        }

        if (existing.isPresent()) {
            Alerte alert = existing.get();
            boolean changed = alert.getNiveau() != level || !java.util.Objects.equals(alert.getMessage(), message);
            if (changed) {
                alert.setNiveau(level);
                alert.setMessage(message);
                alerteRepository.save(alert);
            }
            return changed ? 1 : 0;
        }

        Alerte alert = new Alerte();
        alert.setProjetId(projet.id());
        alert.setType(type);
        alert.setNiveau(level);
        alert.setMessage(message);
        alert.setDateCreation(java.time.LocalDateTime.now());
        alert.setTraitee(false);
        alerteRepository.save(alert);
        return 1;
    }

    private int resolveAlert(ProjectRef projet, AlerteType type) {
        Optional<Alerte> existing = alerteRepository.findByProjetIdAndTypeAndTraitee(projet.id(), type, false);
        if (existing.isEmpty()) {
            return 0;
        }
        Alerte alert = existing.get();
        alert.setTraitee(true);
        alerteRepository.save(alert);
        return 1;
    }

    private record FreelanceDay(Long freelanceId, LocalDate date) {}

    private record FreelanceWeek(Long freelanceId, LocalDate weekStart) {}
}
