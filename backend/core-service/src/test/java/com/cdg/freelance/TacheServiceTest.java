package com.cdg.freelance;

import com.cdg.freelance.projet.dto.CreateTacheRequest;
import com.cdg.freelance.projet.dto.TacheDto;
import com.cdg.freelance.projet.dto.UpdateAvancementRequest;
import com.cdg.freelance.projet.dto.UpdateTacheRequest;
import com.cdg.freelance.projet.entity.Affectation;
import com.cdg.freelance.freelance.entity.Freelance;
import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.projet.entity.Tache;
import com.cdg.freelance.projet.entity.TacheStatut;
import com.cdg.freelance.identity.service.UserInfo;
import com.cdg.freelance.shared.exception.BusinessException;
import com.cdg.freelance.shared.mapper.EntityMapper;
import com.cdg.freelance.projet.repository.AffectationRepository;
import com.cdg.freelance.freelance.repository.FreelanceRepository;
import com.cdg.freelance.timesheet.repository.LigneTimesheetRepository;
import com.cdg.freelance.projet.repository.ProjetRepository;
import com.cdg.freelance.projet.repository.TacheRepository;
import com.cdg.freelance.identity.security.UserPrincipal;
import com.cdg.freelance.projet.service.TacheService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TacheServiceTest {
    @Mock private TacheRepository tacheRepository;
    @Mock private ProjetRepository projetRepository;
    @Mock private AffectationRepository affectationRepository;
    @Mock private FreelanceRepository freelanceRepository;
    @Mock private LigneTimesheetRepository ligneTimesheetRepository;
    @Mock private EntityMapper mapper;
    @InjectMocks private TacheService service;

    @Test
    void defaultHoursUsePlannedProjectHoursAndTaskCount() {
        Projet project = new Projet();
        project.setHeuresPrevues(new BigDecimal("100"));
        project.setNombreTachesPrevues(3);
        CreateTacheRequest request = new CreateTacheRequest();
        request.setTitre("Tâche");
        when(projetRepository.findById(1L)).thenReturn(Optional.of(project));
        when(tacheRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(mapper.toTacheDto(any())).thenAnswer(invocation -> {
            TacheDto dto = new TacheDto();
            dto.setHeuresPrevues(invocation.<Tache>getArgument(0).getHeuresPrevues());
            return dto;
        });
        assertEquals(new BigDecimal("33.33"), service.createTache(1L, request).getHeuresPrevues());
        request.setHeuresPrevues(new BigDecimal("17.25"));
        assertEquals(new BigDecimal("17.25"), service.createTache(1L, request).getHeuresPrevues());
    }

    @Test
    void defaultRequiresConfiguredProject() {
        when(projetRepository.findById(1L)).thenReturn(Optional.of(new Projet()));
        CreateTacheRequest request = new CreateTacheRequest();
        request.setTitre("Tâche");
        assertThrows(BusinessException.class, () -> service.createTache(1L, request));
    }

    @Test
    void cannotLowerTaskQuotaBelowHoursAlreadyEntered() {
        Tache task = new Tache();
        task.setHeuresPrevues(new BigDecimal("10"));
        UpdateTacheRequest request = new UpdateTacheRequest();
        request.setTitre("Tâche");
        request.setHeuresPrevues(new BigDecimal("7.99"));
        when(tacheRepository.findForUpdateById(1L)).thenReturn(Optional.of(task));
        when(ligneTimesheetRepository.sumHeuresByTache(1L, null)).thenReturn(new BigDecimal("8"));
        assertThrows(BusinessException.class, () -> service.updateTache(1L, request));
        verify(tacheRepository, never()).save(any());
    }

    @Test
    void legacyTaskChargeIsConvertedToHours() {
        Tache task = new Tache();
        task.setChargeEstimee(new BigDecimal("1.5"));
        assertEquals(0, task.getHeuresPrevues().compareTo(new BigDecimal("12")));
    }

    @Test
    void availableMissionsExcludeTasksAtCapacityWithoutHidingOtherMissions() {
        UserInfo user = new UserInfo("Freelance", "CDG", "test@cdg.ma", Role.FREELANCE, true);
        user.setId(5L);
        Freelance freelance = new Freelance(user.getId(), BigDecimal.TEN, "Dev", "ACTIF");
        freelance.setId(1L);
        Tache full = new Tache();
        full.setId(10L);
        full.setHeuresPrevues(new BigDecimal("8"));
        Tache available = new Tache();
        available.setId(11L);
        available.setHeuresPrevues(new BigDecimal("9"));
        LigneTimesheetRepository.HeuresParTache total = mock(LigneTimesheetRepository.HeuresParTache.class);
        when(total.getTacheId()).thenReturn(10L);
        when(total.getHeures()).thenReturn(new BigDecimal("8"));
        when(freelanceRepository.findByUtilisateurId(5L)).thenReturn(Optional.of(freelance));
        when(tacheRepository.findAllByAffectationFreelanceId(1L)).thenReturn(List.of(full, available));
        when(ligneTimesheetRepository.sumHeuresByTacheIds(List.of(10L, 11L))).thenReturn(List.of(total));
        when(mapper.toTacheDto(any())).thenAnswer(invocation -> new EntityMapper(mock(com.cdg.freelance.identity.service.UserDirectory.class)).toTacheDto(invocation.getArgument(0)));

        assertEquals(1, service.listMesMissions(new UserPrincipal(user), true).size());
        assertEquals(2, service.listMesMissions(new UserPrincipal(user), false).size());
    }

    @Test
    void rejectsFifthSimultaneousTaskForFreelance() {
        LocalDate periodStart = LocalDate.of(2026, 1, 1);
        Projet project = new Projet();
        project.setId(1L);
        project.setDateDebut(periodStart);
        project.setDateFinPrevue(LocalDate.of(2026, 12, 31));

        Freelance freelance = new Freelance();
        freelance.setId(10L);
        Affectation affectation = new Affectation();
        affectation.setId(20L);
        affectation.setFreelance(freelance);
        affectation.setProjet(project);
        affectation.setDateDebut(periodStart);
        affectation.setDateFin(LocalDate.of(2026, 12, 31));

        List<Tache> existingTasks = new java.util.ArrayList<>();
        for (int i = 0; i < 4; i++) {
            Tache task = new Tache();
            task.setId((long) i + 1);
            task.setStatut(TacheStatut.EN_COURS);
            task.setDateDebut(periodStart);
            task.setDateFin(LocalDate.of(2026, 6, 30));
            existingTasks.add(task);
        }

        CreateTacheRequest request = new CreateTacheRequest();
        request.setTitre("Cinquième tâche");
        request.setHeuresPrevues(new BigDecimal("8"));
        request.setAffectationId(20L);
        request.setDateDebut(periodStart);
        request.setDateFin(LocalDate.of(2026, 5, 31));

        when(projetRepository.findById(1L)).thenReturn(Optional.of(project));
        when(affectationRepository.findById(20L)).thenReturn(Optional.of(affectation));
        when(tacheRepository.findAllByAffectationFreelanceId(10L)).thenReturn(existingTasks);

        assertThrows(BusinessException.class, () -> service.createTache(1L, request));
        verify(tacheRepository, never()).save(any());
    }

    @Test
    void createsTaskWithSeveralProjectAssignments() {
        Projet project = new Projet();
        project.setId(1L);
        project.setHeuresPrevues(new BigDecimal("40"));
        project.setNombreTachesPrevues(2);
        Freelance firstFreelance = new Freelance();
        firstFreelance.setId(10L);
        Freelance secondFreelance = new Freelance();
        secondFreelance.setId(11L);
        Affectation first = new Affectation();
        first.setId(20L);
        first.setProjet(project);
        first.setFreelance(firstFreelance);
        Affectation second = new Affectation();
        second.setId(21L);
        second.setProjet(project);
        second.setFreelance(secondFreelance);
        CreateTacheRequest request = new CreateTacheRequest();
        request.setTitre("Tâche partagée");
        request.setHeuresPrevues(new BigDecimal("12"));
        request.setAffectationIds(List.of(20L, 21L));

        when(projetRepository.findById(1L)).thenReturn(Optional.of(project));
        when(affectationRepository.findAllById(List.of(20L, 21L))).thenReturn(List.of(first, second));
        when(tacheRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(mapper.toTacheDto(any())).thenReturn(new TacheDto());

        service.createTache(1L, request);

        org.mockito.ArgumentCaptor<Tache> savedTask = org.mockito.ArgumentCaptor.forClass(Tache.class);
        verify(tacheRepository).save(savedTask.capture());
        assertEquals(2, savedTask.getValue().getAffectations().size());
        assertEquals(first, savedTask.getValue().getAffectation());
    }

    @Test
    void rejectsAssignmentFromAnotherProject() {
        Projet project = new Projet();
        project.setId(1L);
        project.setHeuresPrevues(new BigDecimal("40"));
        project.setNombreTachesPrevues(2);
        Projet otherProject = new Projet();
        otherProject.setId(2L);
        Affectation foreignAssignment = new Affectation();
        foreignAssignment.setId(20L);
        foreignAssignment.setProjet(otherProject);
        CreateTacheRequest request = new CreateTacheRequest();
        request.setTitre("Tâche");
        request.setHeuresPrevues(new BigDecimal("12"));
        request.setAffectationIds(List.of(20L));

        when(projetRepository.findById(1L)).thenReturn(Optional.of(project));
        when(affectationRepository.findAllById(List.of(20L))).thenReturn(List.of(foreignAssignment));

        assertThrows(BusinessException.class, () -> service.createTache(1L, request));
        verify(tacheRepository, never()).save(any());
    }

    @Test
    void updatesTaskAssignmentsWithSeveralFreelancers() {
        Projet project = new Projet();
        project.setId(1L);
        Tache task = new Tache();
        task.setId(30L);
        task.setProjet(project);
        task.setTitre("Tâche existante");
        task.setHeuresPrevues(new BigDecimal("8"));
        Affectation first = new Affectation();
        first.setId(20L);
        first.setProjet(project);
        Affectation second = new Affectation();
        second.setId(21L);
        second.setProjet(project);
        UpdateTacheRequest request = new UpdateTacheRequest();
        request.setTitre("Tâche modifiée");
        request.setHeuresPrevues(new BigDecimal("8"));
        request.setAffectationIds(List.of(20L, 21L));

        when(tacheRepository.findForUpdateById(30L)).thenReturn(Optional.of(task));
        when(affectationRepository.findAllById(List.of(20L, 21L))).thenReturn(List.of(first, second));
        when(tacheRepository.save(task)).thenReturn(task);
        when(mapper.toTacheDto(task)).thenReturn(new TacheDto());

        service.updateTache(30L, request);

        assertEquals(2, task.getAffectations().size());
        assertEquals(first, task.getAffectation());
    }

    @Test
    void taskDatesCannotBeOutsideProjectPeriod() {
        Projet project = new Projet();
        project.setDateDebut(java.time.LocalDate.of(2026, 1, 1));
        project.setDateFinPrevue(java.time.LocalDate.of(2026, 12, 31));
        CreateTacheRequest request = new CreateTacheRequest();
        request.setTitre("Tâche");
        request.setHeuresPrevues(new BigDecimal("8"));
        request.setDateDebut(java.time.LocalDate.of(2025, 12, 31));

        when(projetRepository.findById(1L)).thenReturn(Optional.of(project));

        assertThrows(BusinessException.class, () -> service.createTache(1L, request));
        verify(tacheRepository, never()).save(any());
    }

    @Test
    void settingProgressToZeroResetsTaskStatusToTodo() {
        Projet project = new Projet();
        Tache task = new Tache();
        task.setProjet(project);
        task.setTitre("Tâche");
        task.setHeuresPrevues(new BigDecimal("8"));
        task.setAvancement(50);
        task.setStatut(TacheStatut.EN_COURS);

        UserInfo chef = new UserInfo("Chef", "CDG", "chef@cdg.ma", Role.CHEF_PROJET, true);
        chef.setId(20L);
        project.setChefProjetId(chef.getId());

        UpdateAvancementRequest request = new UpdateAvancementRequest();
        request.setAvancement(0);
        when(tacheRepository.findById(1L)).thenReturn(Optional.of(task));
        when(tacheRepository.save(task)).thenReturn(task);
        when(mapper.toTacheDto(task)).thenReturn(new TacheDto());

        service.updateAvancement(1L, request, new UserPrincipal(chef));

        assertEquals(0, task.getAvancement());
        assertEquals(TacheStatut.A_FAIRE, task.getStatut());
    }
}
