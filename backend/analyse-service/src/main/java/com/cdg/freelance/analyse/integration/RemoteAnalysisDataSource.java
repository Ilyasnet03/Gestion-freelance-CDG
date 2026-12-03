package com.cdg.freelance.analyse.integration;

import com.cdg.freelance.analyse.port.AnalysisDataSource;
import com.cdg.freelance.identity.security.InternalApiKeyFilter;
import com.cdg.freelance.identity.security.UserPrincipal;
import com.cdg.freelance.projet.dto.ProjetDto;
import com.cdg.freelance.shared.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/** Client REST de core-service (données métier) et identity-service (paramètres). */
@Component
class RemoteAnalysisDataSource implements AnalysisDataSource {

    private final RestClient core;
    private final RestClient identity;

    RemoteAnalysisDataSource(RestClient.Builder builder,
                             @Value("${services.core.url}") String coreUrl,
                             @Value("${services.identity.url}") String identityUrl,
                             @Value("${application.security.internal-api-key}") String internalKey) {
        this.core = builder.clone().baseUrl(coreUrl).defaultHeader(InternalApiKeyFilter.HEADER, internalKey).build();
        this.identity = builder.clone().baseUrl(identityUrl).defaultHeader(InternalApiKeyFilter.HEADER, internalKey).build();
    }

    @Override
    public List<ProjectRef> allProjects() {
        return call(() -> core.get().uri("/internal/analysis/projects").retrieve()
                .body(new ParameterizedTypeReference<List<ProjectRef>>() {}));
    }

    @Override
    public List<ProjectRef> projectsOfChef(Long chefProjetId) {
        return call(() -> core.get().uri("/internal/analysis/projects/chef/{id}", chefProjetId).retrieve()
                .body(new ParameterizedTypeReference<List<ProjectRef>>() {}));
    }

    @Override
    public Map<Long, ProjectRef> projectsByIds(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        String csv = ids.stream().map(String::valueOf).collect(Collectors.joining(","));
        return call(() -> core.get().uri(b -> b.path("/internal/analysis/projects/by-ids").queryParam("ids", csv).build())
                .retrieve().body(new ParameterizedTypeReference<Map<Long, ProjectRef>>() {}));
    }

    @Override
    public BigDecimal budgetConsomme(Long projectId) {
        return call(() -> core.get().uri("/internal/analysis/projects/{id}/budget-consomme", projectId)
                .retrieve().body(BigDecimal.class));
    }

    @Override
    public double ecartAvancement(Long projectId) {
        Double value = call(() -> core.get().uri("/internal/analysis/projects/{id}/ecart-avancement", projectId)
                .retrieve().body(Double.class));
        return value == null ? 0 : value;
    }

    @Override
    public double expectedProgress(LocalDate start, LocalDate plannedEnd, LocalDate today) {
        long duree = Math.max(1, ChronoUnit.DAYS.between(start, plannedEnd));
        long ecoules = today.isAfter(plannedEnd) ? duree : Math.max(0, ChronoUnit.DAYS.between(start, today));
        double attendu = Math.min(100.0, ((double) ecoules / duree) * 100.0);
        return Math.round(attendu * 100.0) / 100.0;
    }

    @Override
    public List<SubmittedTimesheet> submittedTimesheets() {
        return call(() -> core.get().uri("/internal/analysis/timesheets/submitted").retrieve()
                .body(new ParameterizedTypeReference<List<SubmittedTimesheet>>() {}));
    }

    @Override
    public List<TimeEntry> timeEntriesSince(LocalDate since) {
        return call(() -> core.get().uri(b -> b.path("/internal/analysis/time-entries").queryParam("since", since).build())
                .retrieve().body(new ParameterizedTypeReference<List<TimeEntry>>() {}));
    }

    @Override
    public long countSubmittedToValidate(UserPrincipal user) {
        Long value = call(() -> core.get().uri(b -> b.path("/internal/analysis/timesheets/to-validate-count")
                        .queryParam("userId", user.getId()).queryParam("role", user.getRole()).build())
                .retrieve().body(Long.class));
        return value == null ? 0 : value;
    }

    @Override
    public Optional<String> parameter(String key) {
        try {
            return Optional.ofNullable(identity.get().uri("/internal/parameters/{key}", key).retrieve().body(String.class));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            return Optional.empty();
        }
    }

    @Override
    public List<ProjetDto> visibleProjects(UserPrincipal user) {
        return call(() -> core.get().uri(b -> b.path("/internal/analysis/visible-projects")
                        .queryParam("userId", user.getId()).queryParam("role", user.getRole()).build())
                .retrieve().body(new ParameterizedTypeReference<List<ProjetDto>>() {}));
    }

    private <T> T call(Supplier<T> supplier) {
        try {
            return supplier.get();
        } catch (RestClientException e) {
            throw new BusinessException("Service métier indisponible, réessayez plus tard");
        }
    }
}
