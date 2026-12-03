package com.cdg.freelance;

import com.cdg.freelance.projet.dto.CreateAffectationRequest;
import com.cdg.freelance.projet.dto.CreateProjetRequest;
import com.cdg.freelance.projet.dto.ProjetDto;
import com.cdg.freelance.projet.entity.Affectation;
import com.cdg.freelance.freelance.entity.Freelance;
import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.identity.dto.TypeProjetDto;
import com.cdg.freelance.identity.service.UserInfo;
import com.cdg.freelance.timesheet.entity.LigneTimesheet;
import com.cdg.freelance.facturation.entity.PvReception;
import com.cdg.freelance.projet.entity.Tache;
import com.cdg.freelance.timesheet.entity.Timesheet;
import com.cdg.freelance.timesheet.entity.TimesheetStatut;
import com.cdg.freelance.shared.exception.BusinessException;
import com.cdg.freelance.shared.mapper.EntityMapper;
import com.cdg.freelance.projet.repository.AffectationRepository;
import com.cdg.freelance.freelance.repository.FreelanceRepository;
import com.cdg.freelance.timesheet.repository.LigneTimesheetRepository;
import com.cdg.freelance.projet.repository.ProjetRepository;
import com.cdg.freelance.facturation.repository.PvReceptionRepository;
import com.cdg.freelance.projet.repository.TacheRepository;
import com.cdg.freelance.identity.service.UserDirectory;
import com.cdg.freelance.identity.security.UserPrincipal;
import com.cdg.freelance.projet.service.ProjetService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProjetServiceTest {

    @Mock private ProjetRepository projetRepository;
    @Mock private UserDirectory userDirectory;
    @Mock private FreelanceRepository freelanceRepository;
    @Mock private AffectationRepository affectationRepository;
    @Mock private TacheRepository tacheRepository;
    @Mock private LigneTimesheetRepository ligneTimesheetRepository;
    @Mock private PvReceptionRepository pvReceptionRepository;
    @Mock private EntityMapper mapper;

    @Test
    void paginatedProjectsRespectManagerScope() {
        ProjetService service = new ProjetService(
                projetRepository, userDirectory, freelanceRepository,
                affectationRepository, tacheRepository, ligneTimesheetRepository, pvReceptionRepository, mapper);
        UserInfo manager = new UserInfo("Chef", "Projet", "chef@cdg.ma", Role.CHEF_PROJET, true);
        manager.setId(7L);
        Pageable pageable = PageRequest.of(1, 10);
        when(projetRepository.findAllByChefProjetId(7L, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 11));

        Page<?> result = service.listProjets(new UserPrincipal(manager), pageable);

        assertEquals(11, result.getTotalElements());
        verify(projetRepository).findAllByChefProjetId(7L, pageable);
        verify(projetRepository, never()).findAll(pageable);
    }

    @Test
    void paginatedProjectsRejectFreelancers() {
        ProjetService service = new ProjetService(
                projetRepository, userDirectory, freelanceRepository,
                affectationRepository, tacheRepository, ligneTimesheetRepository, pvReceptionRepository, mapper);
        UserInfo freelance = new UserInfo("Freelance", "Test", "freelance@cdg.ma", Role.FREELANCE, true);
        assertThrows(AccessDeniedException.class,
                () -> service.listProjets(new UserPrincipal(freelance), PageRequest.of(0, 10)));
    }

    @Test
    void paginatedBudgetIncludesOtherProjectsHoursInSharedTimesheet() {
        ProjetService service = new ProjetService(
                projetRepository, userDirectory, freelanceRepository,
                affectationRepository, tacheRepository, ligneTimesheetRepository, pvReceptionRepository, mapper);
        UserInfo admin = new UserInfo("Admin", "Test", "admin@cdg.ma", Role.ADMIN, true);
        Projet project = new Projet();
        project.setId(1L);
        project.setBudget(new BigDecimal("2000"));
        Projet other = new Projet();
        other.setId(2L);
        Tache task = new Tache();
        task.setId(10L);
        task.setProjet(project);
        Tache otherTask = new Tache();
        otherTask.setId(20L);
        otherTask.setProjet(other);
        Timesheet timesheet = new Timesheet();
        timesheet.setId(30L);
        timesheet.setStatut(TimesheetStatut.VALIDEE);
        LigneTimesheet line = new LigneTimesheet(timesheet, task, LocalDate.now(), new BigDecimal("2"));
        LigneTimesheet otherLine = new LigneTimesheet(timesheet, otherTask, LocalDate.now(), new BigDecimal("6"));
        PvReception pv = new PvReception();
        pv.setTimesheet(timesheet);
        pv.setMontant(new BigDecimal("800"));
        Pageable pageable = PageRequest.of(0, 10);
        when(projetRepository.findAll(pageable)).thenReturn(new PageImpl<>(List.of(project), pageable, 1));
        when(ligneTimesheetRepository.findAllByTacheProjetIdIn(List.of(1L))).thenReturn(List.of(line));
        when(ligneTimesheetRepository.findAllByTimesheetIdIn(List.of(30L))).thenReturn(List.of(line, otherLine));
        when(pvReceptionRepository.findAllByTimesheetIdIn(List.of(30L))).thenReturn(List.of(pv));
        when(tacheRepository.findAllByProjetIdIn(List.of(1L))).thenReturn(List.of(task));
        when(mapper.toProjetDto(project)).thenReturn(new ProjetDto());

        ProjetDto result = service.listProjets(new UserPrincipal(admin), pageable).getContent().get(0);

        assertEquals(new BigDecimal("200.00"), result.getBudgetConsomme());
        verify(ligneTimesheetRepository, never()).findAll();
        verify(pvReceptionRepository, never()).findAll();
        verify(tacheRepository, never()).findAll();
    }

    @Test
    void createsProjectWithTwoMonthDefaultEndDate() {
        ProjetService service = new ProjetService(
                projetRepository, userDirectory, freelanceRepository,
                affectationRepository, tacheRepository, ligneTimesheetRepository, pvReceptionRepository, mapper);

        UserInfo manager = new UserInfo("Chef", "Projet", "chef@cdg.ma", Role.CHEF_PROJET, true);
        manager.setId(1L);
        TypeProjetDto type = new TypeProjetDto(2L, "Web");

        CreateProjetRequest request = new CreateProjetRequest();
        request.setCode("PRJ-DEFAULT");
        request.setNom("Projet deux mois");
        request.setBudget(new BigDecimal("100000"));
        request.setHeuresPrevues(new BigDecimal("320"));
        request.setNombreTachesPrevues(4);
        request.setDateDebut(LocalDate.of(2026, 1, 31));
        request.setDateFinPrevue(null);
        request.setTypeProjetId(2L);
        request.setChefProjetId(1L);

        when(projetRepository.existsByCode("PRJ-DEFAULT")).thenReturn(false);
        when(userDirectory.findTypeProjet(2L)).thenReturn(Optional.of(type));
        when(userDirectory.findUser(1L)).thenReturn(Optional.of(manager));
        when(projetRepository.save(any(Projet.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.createProjet(request, new UserPrincipal(manager));

        org.mockito.ArgumentCaptor<Projet> captor = org.mockito.ArgumentCaptor.forClass(Projet.class);
        verify(projetRepository).save(captor.capture());
        assertEquals(LocalDate.of(2026, 3, 31), captor.getValue().getDateFinPrevue());
    }

    @Test
    void preservesExplicitProjectEndDate() {
        ProjetService service = new ProjetService(
                projetRepository, userDirectory, freelanceRepository,
                affectationRepository, tacheRepository, ligneTimesheetRepository, pvReceptionRepository, mapper);

        UserInfo manager = new UserInfo("Chef", "Projet", "chef@cdg.ma", Role.CHEF_PROJET, true);
        manager.setId(1L);
        TypeProjetDto type = new TypeProjetDto(2L, "Web");

        CreateProjetRequest request = new CreateProjetRequest();
        request.setCode("PRJ-EXPLICIT");
        request.setNom("Projet personnalisé");
        request.setBudget(new BigDecimal("100000"));
        request.setHeuresPrevues(new BigDecimal("320"));
        request.setNombreTachesPrevues(4);
        request.setDateDebut(LocalDate.of(2026, 1, 31));
        request.setDateFinPrevue(LocalDate.of(2026, 6, 15));
        request.setTypeProjetId(2L);
        request.setChefProjetId(1L);

        when(projetRepository.existsByCode("PRJ-EXPLICIT")).thenReturn(false);
        when(userDirectory.findTypeProjet(2L)).thenReturn(Optional.of(type));
        when(userDirectory.findUser(1L)).thenReturn(Optional.of(manager));
        when(projetRepository.save(any(Projet.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.createProjet(request, new UserPrincipal(manager));

        org.mockito.ArgumentCaptor<Projet> captor = org.mockito.ArgumentCaptor.forClass(Projet.class);
        verify(projetRepository).save(captor.capture());
        assertEquals(LocalDate.of(2026, 6, 15), captor.getValue().getDateFinPrevue());
    }

    @Test
    void rejectsFreelanceOnThirdOverlappingProject() {
        ProjetService service = new ProjetService(
                projetRepository, userDirectory, freelanceRepository,
                affectationRepository, tacheRepository, ligneTimesheetRepository, pvReceptionRepository, mapper);

        UserInfo manager = new UserInfo("Chef", "Projet", "chef@cdg.ma", Role.CHEF_PROJET, true);
        manager.setId(1L);
        UserPrincipal principal = new UserPrincipal(manager);

        Projet targetProject = new Projet();
        targetProject.setId(30L);
        targetProject.setNom("Projet cible");
        targetProject.setChefProjetId(manager.getId());

        Freelance freelance = new Freelance();
        freelance.setId(10L);
        freelance.setUtilisateurId(60L);

        Projet project1 = new Projet();
        project1.setId(11L);
        Projet project2 = new Projet();
        project2.setId(12L);

        LocalDate periodStart = LocalDate.of(2026, 2, 1);
        LocalDate periodEnd = LocalDate.of(2026, 5, 31);
        Affectation aff1 = new Affectation();
        aff1.setProjet(project1);
        aff1.setDateDebut(periodStart);
        aff1.setDateFin(periodEnd);
        Affectation aff2 = new Affectation();
        aff2.setProjet(project2);
        aff2.setDateDebut(periodStart);
        aff2.setDateFin(periodEnd);

        CreateAffectationRequest request = new CreateAffectationRequest();
        request.setFreelanceId(10L);
        request.setTjmApplique(new BigDecimal("5000"));
        request.setDateDebut(LocalDate.of(2026, 3, 1));
        request.setDateFin(LocalDate.of(2026, 4, 30));

        when(projetRepository.findById(30L)).thenReturn(Optional.of(targetProject));
        when(freelanceRepository.findById(10L)).thenReturn(Optional.of(freelance));
        when(affectationRepository.findAllByFreelanceId(10L)).thenReturn(List.of(aff1, aff2));

        assertThrows(BusinessException.class,
                () -> service.addAffectation(30L, request, principal));
        verify(affectationRepository, never()).save(any());
    }
}
