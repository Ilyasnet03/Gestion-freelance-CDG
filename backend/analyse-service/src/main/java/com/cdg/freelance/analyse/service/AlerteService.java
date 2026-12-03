package com.cdg.freelance.analyse.service;

import com.cdg.freelance.analyse.dto.AlerteDto;
import com.cdg.freelance.analyse.entity.Alerte;
import com.cdg.freelance.analyse.port.AnalysisDataSource;
import com.cdg.freelance.analyse.port.AnalysisDataSource.ProjectRef;
import com.cdg.freelance.analyse.repository.AlerteRepository;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.identity.security.UserPrincipal;
import com.cdg.freelance.shared.exception.ResourceNotFoundException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class AlerteService {

    private final AlerteRepository alerteRepository;
    private final AnalysisDataSource dataSource;

    public AlerteService(AlerteRepository alerteRepository, AnalysisDataSource dataSource) {
        this.alerteRepository = alerteRepository;
        this.dataSource = dataSource;
    }

    @Transactional(readOnly = true)
    public List<AlerteDto> listAlertes(UserPrincipal currentUser) {
        requireAnalyst(currentUser);
        List<Alerte> alertes = alerteRepository.findAll();
        Map<Long, ProjectRef> projects = dataSource.projectsByIds(alertes.stream()
                .map(Alerte::getProjetId).filter(Objects::nonNull).collect(Collectors.toSet()));
        if (currentUser.getRole() == Role.CHEF_PROJET) {
            alertes = alertes.stream()
                    .filter(a -> isOwnedBy(projects.get(a.getProjetId()), currentUser))
                    .collect(Collectors.toList());
        }

        return alertes.stream().map(a -> toDto(a, projects.get(a.getProjetId()))).collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Page<AlerteDto> listAlertesPage(UserPrincipal currentUser, Pageable pageable) {
        requireAnalyst(currentUser);
        Page<Alerte> page;
        if (currentUser.getRole() == Role.CHEF_PROJET) {
            List<Long> projectIds = dataSource.projectsOfChef(currentUser.getId()).stream()
                    .map(ProjectRef::id).toList();
            if (projectIds.isEmpty()) return Page.empty(pageable);
            page = alerteRepository.findAllByProjetIdIn(projectIds, pageable);
        } else {
            page = alerteRepository.findAll(pageable);
        }
        Map<Long, ProjectRef> projects = dataSource.projectsByIds(page.getContent().stream()
                .map(Alerte::getProjetId).filter(Objects::nonNull).collect(Collectors.toSet()));
        List<AlerteDto> content = page.getContent().stream()
                .map(a -> toDto(a, projects.get(a.getProjetId()))).toList();
        return new PageImpl<>(content, pageable, page.getTotalElements());
    }

    @Transactional
    public AlerteDto markAsTraitee(Long id, UserPrincipal currentUser) {
        requireAnalyst(currentUser);
        Alerte a = alerteRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Alerte non trouvée avec l'id : " + id));
        ProjectRef project = a.getProjetId() == null ? null
                : dataSource.projectsByIds(List.of(a.getProjetId())).get(a.getProjetId());

        if (currentUser.getRole() == Role.CHEF_PROJET && !isOwnedBy(project, currentUser)) {
            throw new AccessDeniedException("Cette alerte ne relève pas de vos projets");
        }

        a.setTraitee(true);
        return toDto(alerteRepository.save(a), project);
    }

    private static boolean isOwnedBy(ProjectRef project, UserPrincipal user) {
        return project != null && user.getId().equals(project.chefProjetId());
    }

    private static AlerteDto toDto(Alerte a, ProjectRef project) {
        AlerteDto dto = new AlerteDto();
        dto.setId(a.getId());
        dto.setProjetId(a.getProjetId());
        if (project != null) {
            dto.setProjetCode(project.code());
            dto.setProjetNom(project.nom());
        }
        dto.setType(a.getType());
        dto.setNiveau(a.getNiveau());
        dto.setMessage(a.getMessage());
        dto.setDateCreation(a.getDateCreation());
        dto.setTraitee(a.getTraitee());
        return dto;
    }

    private void requireAnalyst(UserPrincipal currentUser) {
        if (currentUser.getRole() != Role.ADMIN && currentUser.getRole() != Role.CHEF_PROJET) {
            throw new AccessDeniedException("Les analyses et alertes sont réservées aux chefs de projet et administrateurs");
        }
    }
}
