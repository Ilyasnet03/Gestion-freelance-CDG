package com.cdg.freelance.analyse.port;

import com.cdg.freelance.identity.security.UserPrincipal;
import com.cdg.freelance.projet.dto.ProjetDto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Données dont le module analyse a besoin, fournies par les autres modules.
 * Aujourd'hui implémenté en process (package integration) ; devient un client REST
 * lorsque analyse est extrait en microservice.
 */
public interface AnalysisDataSource {

    record ProjectRef(Long id, String code, String nom, Long chefProjetId, boolean termine, BigDecimal budget) {}

    record SubmittedTimesheet(LocalDateTime dateSoumission, Set<Long> projectIds) {}

    record TimeEntry(Long freelanceId, Long projectId, LocalDate date, LocalDate weekStart, BigDecimal hours) {}

    List<ProjectRef> allProjects();

    List<ProjectRef> projectsOfChef(Long chefProjetId);

    Map<Long, ProjectRef> projectsByIds(Collection<Long> ids);

    BigDecimal budgetConsomme(Long projectId);

    double ecartAvancement(Long projectId);

    double expectedProgress(LocalDate start, LocalDate plannedEnd, LocalDate today);

    List<SubmittedTimesheet> submittedTimesheets();

    List<TimeEntry> timeEntriesSince(LocalDate since);

    long countSubmittedToValidate(UserPrincipal user);

    Optional<String> parameter(String key);

    List<ProjetDto> visibleProjects(UserPrincipal user);
}
