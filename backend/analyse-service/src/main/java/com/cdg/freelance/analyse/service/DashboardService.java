package com.cdg.freelance.analyse.service;

import com.cdg.freelance.analyse.dto.DashboardKpiDto;
import com.cdg.freelance.projet.dto.ProjetDto;
import com.cdg.freelance.analyse.entity.AlerteNiveau;
import com.cdg.freelance.analyse.port.AnalysisDataSource;
import com.cdg.freelance.identity.security.UserPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class DashboardService {

    private final AnalysisDataSource dataSource;
    private final AlerteService alerteService;

    public DashboardService(AnalysisDataSource dataSource, AlerteService alerteService) {
        this.dataSource = dataSource;
        this.alerteService = alerteService;
    }

    @Transactional(readOnly = true)
    public DashboardKpiDto getDashboardKpi(UserPrincipal currentUser) {
        if (currentUser.getRole() != com.cdg.freelance.identity.entity.Role.ADMIN
                && currentUser.getRole() != com.cdg.freelance.identity.entity.Role.CHEF_PROJET) {
            throw new AccessDeniedException("Le tableau de bord est réservé aux chefs de projet et administrateurs");
        }
        DashboardKpiDto dto = new DashboardKpiDto();

        List<ProjetDto> userProjets = dataSource.visibleProjects(currentUser);

        // 1. Projets Actifs
        long actifsCount = userProjets.stream()
                .filter(p -> p.getStatut() != null && (p.getStatut().name().equals("EN_COURS") || p.getStatut().name().equals("PLANIFIE")))
                .count();
        dto.setProjetsActifsCount(actifsCount);

        // 2. Budget global & budget consommé
        BigDecimal totalBudget = userProjets.stream()
                .map(ProjetDto::getBudget)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        dto.setBudgetGlobalTotal(totalBudget);

        BigDecimal totalConsomme = userProjets.stream()
                .map(ProjetDto::getBudgetConsomme)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        dto.setBudgetConsommeTotal(totalConsomme);

        // 3. Timesheets à valider (statut SOUMISE)
        long tsAValider = dataSource.countSubmittedToValidate(currentUser);
        dto.setTimesheetsAValiderCount(tsAValider);

        // 4. Alertes critiques & attention
        var userAlertes = alerteService.listAlertes(currentUser);
        long critiques = userAlertes.stream()
                .filter(a -> !Boolean.TRUE.equals(a.getTraitee()) && a.getNiveau() == AlerteNiveau.CRITIQUE)
                .count();
        long attention = userAlertes.stream()
                .filter(a -> !Boolean.TRUE.equals(a.getTraitee()) && a.getNiveau() == AlerteNiveau.ATTENTION)
                .count();
        dto.setAlertesCritiquesCount(critiques);
        dto.setAlertesAttentionCount(attention);

        // 5. Graphique de consommation par projet
        List<DashboardKpiDto.ProjetBudgetChartItem> budgetItems = userProjets.stream().map(p ->
                new DashboardKpiDto.ProjetBudgetChartItem(
                        p.getCode(),
                        p.getNom(),
                        p.getBudget(),
                        p.getBudgetConsomme(),
                        p.getTauxConsommation()
                )
        ).collect(Collectors.toList());
        dto.setConsommationBudgetProjets(budgetItems);

        // 6. Graphique d'avancement réel vs attendu par projet
        LocalDate today = LocalDate.now();
        List<DashboardKpiDto.ProjetAvancementChartItem> avancementItems = userProjets.stream().map(p -> {
            return new DashboardKpiDto.ProjetAvancementChartItem(
                    p.getCode(),
                    p.getNom(),
                    p.getAvancementGlobal(),
                    dataSource.expectedProgress(p.getDateDebut(), p.getDateFinPrevue(), today)
            );
        }).collect(Collectors.toList());
        dto.setAvancementProjets(avancementItems);

        // 7. Dernières alertes non traitées
        dto.setDernieresAlertes(
                userAlertes.stream()
                        .filter(a -> !Boolean.TRUE.equals(a.getTraitee()))
                        .limit(5)
                        .collect(Collectors.toList())
        );

        return dto;
    }
}
