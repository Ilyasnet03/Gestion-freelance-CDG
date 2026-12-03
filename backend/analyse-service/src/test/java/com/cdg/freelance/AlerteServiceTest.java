package com.cdg.freelance;

import com.cdg.freelance.analyse.dto.AlerteDto;
import com.cdg.freelance.analyse.entity.Alerte;
import com.cdg.freelance.analyse.entity.AlerteNiveau;
import com.cdg.freelance.analyse.entity.AlerteType;
import com.cdg.freelance.analyse.port.AnalysisDataSource;
import com.cdg.freelance.analyse.port.AnalysisDataSource.ProjectRef;
import com.cdg.freelance.analyse.repository.AlerteRepository;
import com.cdg.freelance.analyse.service.AlerteService;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.identity.service.UserInfo;
import com.cdg.freelance.identity.security.UserPrincipal;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AlerteServiceTest {

    @Mock
    private AlerteRepository alerteRepository;

    @Mock
    private AnalysisDataSource dataSource;

    @InjectMocks
    private AlerteService alerteService;

    @Test
    @DisplayName("Un chef ne voit que les alertes de ses projets")
    void listAlertes_forChef_returnsOnlyOwnedProjectAlerts() {
        UserInfo chef = utilisateur(11L, Role.CHEF_PROJET);
        Alerte ownAlert = alerte(1L, 101L);
        Alerte otherAlert = alerte(2L, 102L);

        when(alerteRepository.findAll()).thenReturn(List.of(ownAlert, otherAlert));
        when(dataSource.projectsByIds(any())).thenReturn(Map.of(
                101L, projet(101L, 11L),
                102L, projet(102L, 22L)));

        List<AlerteDto> result = alerteService.listAlertes(new UserPrincipal(chef));

        assertEquals(1, result.size());
        assertEquals(1L, result.get(0).getId());
        assertEquals("P101", result.get(0).getProjetCode());
    }

    @Test
    @DisplayName("Un freelance ne peut pas consulter les alertes")
    void listAlertes_forFreelance_isDenied() {
        UserInfo freelance = utilisateur(31L, Role.FREELANCE);

        assertThrows(AccessDeniedException.class,
                () -> alerteService.listAlertes(new UserPrincipal(freelance)));
    }

    @Test
    @DisplayName("Un chef ne peut pas traiter une alerte d'un autre projet")
    void markAsTraitee_forOtherProject_isDenied() {
        UserInfo chef = utilisateur(11L, Role.CHEF_PROJET);
        when(alerteRepository.findById(9L)).thenReturn(java.util.Optional.of(alerte(9L, 102L)));
        when(dataSource.projectsByIds(any())).thenReturn(Map.of(102L, projet(102L, 22L)));

        assertThrows(AccessDeniedException.class,
                () -> alerteService.markAsTraitee(9L, new UserPrincipal(chef)));
    }

    private UserInfo utilisateur(Long id, Role role) {
        UserInfo user = new UserInfo("Test", "User", "user" + id + "@cdg.ma", role, true);
        user.setId(id);
        return user;
    }

    private ProjectRef projet(Long id, Long chefId) {
        return new ProjectRef(id, "P" + id, "Projet " + id, chefId, false, null);
    }

    private Alerte alerte(Long id, Long projetId) {
        Alerte alert = new Alerte();
        alert.setId(id);
        alert.setProjetId(projetId);
        alert.setType(AlerteType.RETARD_PROJET);
        alert.setNiveau(AlerteNiveau.ATTENTION);
        alert.setMessage("Test alert");
        alert.setDateCreation(LocalDateTime.now());
        return alert;
    }
}
