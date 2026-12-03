package com.cdg.freelance;

import com.cdg.freelance.timesheet.dto.AddLigneRequest;
import com.cdg.freelance.timesheet.dto.TimesheetDto;
import com.cdg.freelance.timesheet.dto.LigneTimesheetDto;
import com.cdg.freelance.projet.entity.Affectation;
import com.cdg.freelance.freelance.entity.Freelance;
import com.cdg.freelance.timesheet.entity.LigneTimesheet;
import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.projet.entity.ProjetStatut;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.projet.entity.Tache;
import com.cdg.freelance.projet.entity.TacheStatut;
import com.cdg.freelance.timesheet.entity.Timesheet;
import com.cdg.freelance.timesheet.entity.TimesheetStatut;
import com.cdg.freelance.identity.service.UserInfo;
import com.cdg.freelance.shared.exception.BusinessException;
import com.cdg.freelance.shared.mapper.EntityMapper;
import com.cdg.freelance.projet.repository.AffectationRepository;
import com.cdg.freelance.freelance.repository.FreelanceRepository;
import com.cdg.freelance.timesheet.repository.LigneTimesheetRepository;
import com.cdg.freelance.facturation.repository.PvReceptionRepository;
import com.cdg.freelance.projet.repository.TacheRepository;
import com.cdg.freelance.timesheet.repository.TimesheetRepository;
import com.cdg.freelance.identity.service.UserDirectory;
import com.cdg.freelance.identity.security.UserPrincipal;
import org.springframework.context.ApplicationEventPublisher;
import com.cdg.freelance.timesheet.service.TimesheetService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class TimesheetServiceTest {

    @Mock private TimesheetRepository timesheetRepository;
    @Mock private LigneTimesheetRepository ligneTimesheetRepository;
    @Mock private FreelanceRepository freelanceRepository;
    @Mock private TacheRepository tacheRepository;
    @Mock private AffectationRepository affectationRepository;
    @Mock private UserDirectory userDirectory;
    @Mock private PvReceptionRepository pvReceptionRepository;
    @Mock private ApplicationEventPublisher events;
    @Mock private EntityMapper mapper;

    @InjectMocks
    private TimesheetService timesheetService;

    private UserInfo freelanceUser;
    private Freelance freelance;
    private UserPrincipal userPrincipal;
    private Projet projet;
    private Affectation affectation;
    private Tache tache;
    private Timesheet timesheet;

    @BeforeEach
    void setUp() {
        freelanceUser = new UserInfo("TAZI", "Mehdi", "mehdi.tazi@freelance.cdg.ma", Role.FREELANCE, true);
        freelanceUser.setId(10L);

        freelance = new Freelance(freelanceUser.getId(), new BigDecimal("5000.00"), "Dev Fullstack", "ACTIF");
        freelance.setId(1L);

        userPrincipal = new UserPrincipal(freelanceUser);

        projet = new Projet();
        projet.setId(100L);
        projet.setCode("PRJ-01");
        projet.setNom("Portail CDG");

        affectation = new Affectation();
        affectation.setId(200L);
        affectation.setProjet(projet);
        affectation.setFreelance(freelance);
        affectation.setTjmApplique(new BigDecimal("5000.00"));
        affectation.setDateDebut(LocalDate.now().minusWeeks(2));
        affectation.setDateFin(LocalDate.now().plusWeeks(10));

        tache = new Tache();
        tache.setId(300L);
        tache.setProjet(projet);
        tache.setAffectation(affectation);
        tache.setTitre("Dev Frontend");
        tache.setChargeEstimee(new BigDecimal("10.0"));

        timesheet = new Timesheet();
        timesheet.setId(500L);
        timesheet.setFreelance(freelance);
        // Find a recent Monday
        LocalDate monday = LocalDate.now();
        while (!DayOfWeek.MONDAY.equals(monday.getDayOfWeek())) {
            monday = monday.minusDays(1);
        }
        timesheet.setSemaineDebut(monday);
        timesheet.setStatut(TimesheetStatut.BROUILLON);
    }

    @Test
    @DisplayName("RG1: Une semaine_debut de timesheet doit obligatoirement être un lundi")
    void testOpenTimesheet_MustBeMonday() {
        when(freelanceRepository.findByUtilisateurId(freelanceUser.getId())).thenReturn(Optional.of(freelance));

        // Tuesday
        LocalDate tuesday = LocalDate.of(2026, 12, 8); // Tuesday
        assertThrows(BusinessException.class, () -> {
            timesheetService.openOrCreateTimesheet(tuesday, userPrincipal);
        });
    }

    @Test
    @DisplayName("Une soumission sans confirmation explicite est refusée")
    void testSoumettreTimesheet_RequiresExplicitConfirmation() {
        BusinessException exception = assertThrows(BusinessException.class, () ->
                timesheetService.soumettreTimesheet(500L, false, userPrincipal));

        assertTrue(exception.getMessage().contains("confirmation explicite"));
        verifyNoInteractions(timesheetRepository);
    }

    @Test
    @DisplayName("Le total journalier ne peut pas dépasser 10 h")
    void testAddLigne_Max10hPerDay() {
        when(timesheetRepository.findById(500L)).thenReturn(Optional.of(timesheet));
        when(freelanceRepository.findByUtilisateurIdForUpdate(freelanceUser.getId())).thenReturn(Optional.of(freelance));
        when(tacheRepository.findForUpdateById(300L)).thenReturn(Optional.of(tache));

        LocalDate saisieDate = timesheet.getSemaineDebut();
        when(affectationRepository.findActiveAffectationsByFreelanceAndDate(eq(1L), eq(saisieDate)))
                .thenReturn(List.of(affectation));

        when(ligneTimesheetRepository.sumHeuresByFreelanceAndDate(eq(1L), eq(saisieDate), any()))
                .thenReturn(new BigDecimal("2.01"));

        AddLigneRequest request = new AddLigneRequest(300L, saisieDate, new BigDecimal("8.00"));

        BusinessException exception = assertThrows(BusinessException.class, () -> {
            timesheetService.addOrUpdateLigne(500L, request, userPrincipal);
        });

        assertTrue(exception.getMessage().contains("10 h"));
        verify(ligneTimesheetRepository, never()).save(any());
    }

    @Test
    @DisplayName("Une saisie au-dessus du seuil individuel reste possible jusqu'à 10 h et avertit")
    void testAddLigne_WarnsAboveIndividualThreshold() {
        when(timesheetRepository.findById(500L)).thenReturn(Optional.of(timesheet));
        when(freelanceRepository.findByUtilisateurIdForUpdate(freelanceUser.getId())).thenReturn(Optional.of(freelance));
        when(tacheRepository.findForUpdateById(300L)).thenReturn(Optional.of(tache));
        LocalDate day = timesheet.getSemaineDebut();
        when(affectationRepository.findActiveAffectationsByFreelanceAndDate(1L, day)).thenReturn(List.of(affectation));
        when(ligneTimesheetRepository.sumHeuresByFreelanceAndDate(eq(1L), eq(day), any())).thenReturn(new BigDecimal("2"));
        when(ligneTimesheetRepository.sumHeuresByTache(300L, null)).thenReturn(BigDecimal.ZERO);
        when(ligneTimesheetRepository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(mapper.toLigneTimesheetDto(any())).thenAnswer(invocation -> new LigneTimesheetDto());

        LigneTimesheetDto result = timesheetService.addOrUpdateLigne(500L,
                new AddLigneRequest(300L, day, new BigDecimal("8")), userPrincipal);
        assertTrue(result.getAvertissement().contains("10 h"));
        assertTrue(result.getAvertissement().contains("8 h"));
    }

    @Test
    @DisplayName("Un freelance du projet ne peut pas saisir du temps sur la tâche d'un autre")
    void testAddLigne_RejectsFreelanceNotAssignedToTask() {
        UserInfo otherUser = new UserInfo("Autre", "Freelance", "autre@freelance.cdg.ma", Role.FREELANCE, true);
        otherUser.setId(11L);
        Freelance otherFreelance = new Freelance(11L, new BigDecimal("4000"), "Design", "ACTIF");
        otherFreelance.setId(2L);
        Affectation otherProjectAssignment = new Affectation();
        otherProjectAssignment.setId(201L);
        otherProjectAssignment.setProjet(projet);
        otherProjectAssignment.setFreelance(otherFreelance);
        otherProjectAssignment.setDateDebut(LocalDate.now().minusWeeks(2));
        otherProjectAssignment.setDateFin(LocalDate.now().plusWeeks(10));
        Timesheet otherTimesheet = new Timesheet();
        otherTimesheet.setId(501L);
        otherTimesheet.setFreelance(otherFreelance);
        otherTimesheet.setSemaineDebut(timesheet.getSemaineDebut());

        when(timesheetRepository.findById(501L)).thenReturn(Optional.of(otherTimesheet));
        when(freelanceRepository.findByUtilisateurIdForUpdate(11L)).thenReturn(Optional.of(otherFreelance));
        when(tacheRepository.findForUpdateById(300L)).thenReturn(Optional.of(tache));
        when(affectationRepository.findActiveAffectationsByFreelanceAndDate(
                2L, otherTimesheet.getSemaineDebut())).thenReturn(List.of(otherProjectAssignment));

        BusinessException exception = assertThrows(BusinessException.class, () -> timesheetService.addOrUpdateLigne(
                501L,
                new AddLigneRequest(300L, otherTimesheet.getSemaineDebut(), new BigDecimal("2")),
                new UserPrincipal(otherUser)));

        assertTrue(exception.getMessage().contains("pas affecté à cette tâche"));
        verify(ligneTimesheetRepository, never()).save(any());
    }

    @Test
    @DisplayName("Une modification remplace la ligne existante et respecte le seuil configuré")
    void testAddLigne_ExcludesExistingLineAndUsesConfiguredThreshold() {
        freelance.setSeuilHeuresJour(new BigDecimal("9"));
        LocalDate day = timesheet.getSemaineDebut();
        LigneTimesheet existing = new LigneTimesheet(timesheet, tache, day, new BigDecimal("5"));
        existing.setId(7L);
        when(timesheetRepository.findById(500L)).thenReturn(Optional.of(timesheet));
        when(freelanceRepository.findByUtilisateurIdForUpdate(freelanceUser.getId())).thenReturn(Optional.of(freelance));
        when(tacheRepository.findForUpdateById(300L)).thenReturn(Optional.of(tache));
        when(affectationRepository.findActiveAffectationsByFreelanceAndDate(1L, day)).thenReturn(List.of(affectation));
        when(ligneTimesheetRepository.findByTimesheetIdAndTacheIdAndDateSaisie(500L, 300L, day)).thenReturn(Optional.of(existing));
        when(ligneTimesheetRepository.sumHeuresByFreelanceAndDate(1L, day, 7L)).thenReturn(new BigDecimal("1"));
        when(ligneTimesheetRepository.sumHeuresByTache(300L, 7L)).thenReturn(new BigDecimal("72"));
        when(ligneTimesheetRepository.save(existing)).thenReturn(existing);
        when(mapper.toLigneTimesheetDto(existing)).thenReturn(new LigneTimesheetDto());

        LigneTimesheetDto result = timesheetService.addOrUpdateLigne(500L,
                new AddLigneRequest(300L, day, new BigDecimal("8")), userPrincipal);
        assertNull(result.getAvertissement());
        assertEquals(new BigDecimal("8"), existing.getHeures());
    }

    @Test
    @DisplayName("Les saisies dépassant le plafond de la tâche sont refusées")
    void testAddLigne_RejectsTaskOverrun() {
        LocalDate day = timesheet.getSemaineDebut();
        tache.setHeuresPrevues(new BigDecimal("10.00"));
        when(timesheetRepository.findById(500L)).thenReturn(Optional.of(timesheet));
        when(freelanceRepository.findByUtilisateurIdForUpdate(freelanceUser.getId())).thenReturn(Optional.of(freelance));
        when(tacheRepository.findForUpdateById(300L)).thenReturn(Optional.of(tache));
        when(affectationRepository.findActiveAffectationsByFreelanceAndDate(1L, day)).thenReturn(List.of(affectation));
        when(ligneTimesheetRepository.sumHeuresByFreelanceAndDate(1L, day, null)).thenReturn(BigDecimal.ZERO);
        when(ligneTimesheetRepository.sumHeuresByTache(300L, null)).thenReturn(new BigDecimal("8.50"));

        BusinessException exception = assertThrows(BusinessException.class, () -> timesheetService.addOrUpdateLigne(
                500L, new AddLigneRequest(300L, day, new BigDecimal("1.51")), userPrincipal));
        assertTrue(exception.getMessage().contains("heures prévues"));
        verify(ligneTimesheetRepository, never()).save(any());
    }

    @Test
    @DisplayName("RG6: Une timesheet VALIDEE ne peut plus être modifiée")
    void testAddLigne_CannotModifyValidatedTimesheet() {
        timesheet.setStatut(TimesheetStatut.VALIDEE);
        when(timesheetRepository.findById(500L)).thenReturn(Optional.of(timesheet));
        when(freelanceRepository.findByUtilisateurIdForUpdate(freelanceUser.getId())).thenReturn(Optional.of(freelance));

        AddLigneRequest request = new AddLigneRequest(300L, timesheet.getSemaineDebut(), new BigDecimal("4.00"));

        BusinessException exception = assertThrows(BusinessException.class, () -> {
            timesheetService.addOrUpdateLigne(500L, request, userPrincipal);
        });

        assertTrue(exception.getMessage().contains("verrouillée"));
    }

    @Test
    @DisplayName("La validation d'une timesheet met à jour l'avancement de la tâche")
    void testValiderTimesheet_UpdatesTaskProgress() {
        UserInfo chef = new UserInfo("Chef", "CDG", "chef@cdg.ma", Role.CHEF_PROJET, true);
        chef.setId(20L);
        projet.setChefProjetId(chef.getId());
        tache.setChargeEstimee(new BigDecimal("10.0"));

        LigneTimesheet ligne = new LigneTimesheet(timesheet, tache,
                timesheet.getSemaineDebut(), new BigDecimal("40.00"));
        ligne.setId(400L);
        timesheet.setStatut(TimesheetStatut.SOUMISE);

        UserPrincipal chefPrincipal = new UserPrincipal(chef);

        when(timesheetRepository.findById(500L)).thenReturn(Optional.of(timesheet));
        when(ligneTimesheetRepository.findAllByTimesheetId(500L)).thenReturn(List.of(ligne));
        when(ligneTimesheetRepository.findAllByTacheId(300L)).thenReturn(List.of(ligne));
        when(userDirectory.findUser(20L)).thenReturn(Optional.of(chef));
        when(timesheetRepository.save(timesheet)).thenReturn(timesheet);
        when(tacheRepository.save(tache)).thenReturn(tache);
        when(tacheRepository.findAllByProjetId(100L)).thenReturn(List.of(tache));
        when(mapper.toTimesheetDto(timesheet)).thenReturn(new TimesheetDto());
        when(pvReceptionRepository.findByTimesheetId(500L)).thenReturn(Optional.empty());

        timesheetService.validerTimesheet(500L, chefPrincipal);

        assertEquals(50, tache.getAvancement());
        assertEquals(TacheStatut.EN_COURS, tache.getStatut());
        assertEquals(ProjetStatut.EN_COURS, projet.getStatut());
        verify(tacheRepository).save(tache);
    }

    @Test
    @DisplayName("Une validation ne fait jamais diminuer un avancement déjà supérieur")
    void testValiderTimesheet_DoesNotDecreaseTaskProgress() {
        UserInfo chef = new UserInfo("Chef", "CDG", "chef@cdg.ma", Role.CHEF_PROJET, true);
        chef.setId(20L);
        projet.setChefProjetId(chef.getId());
        tache.setChargeEstimee(new BigDecimal("10.0"));
        tache.setAvancement(75);

        LigneTimesheet ligne = new LigneTimesheet(timesheet, tache,
                timesheet.getSemaineDebut(), new BigDecimal("40.00"));
        ligne.setId(400L);
        timesheet.setStatut(TimesheetStatut.SOUMISE);

        UserPrincipal chefPrincipal = new UserPrincipal(chef);

        when(timesheetRepository.findById(500L)).thenReturn(Optional.of(timesheet));
        when(ligneTimesheetRepository.findAllByTimesheetId(500L)).thenReturn(List.of(ligne));
        when(ligneTimesheetRepository.findAllByTacheId(300L)).thenReturn(List.of(ligne));
        when(userDirectory.findUser(20L)).thenReturn(Optional.of(chef));
        when(timesheetRepository.save(timesheet)).thenReturn(timesheet);
        when(tacheRepository.save(tache)).thenReturn(tache);
        when(mapper.toTimesheetDto(timesheet)).thenReturn(new TimesheetDto());
        when(pvReceptionRepository.findByTimesheetId(500L)).thenReturn(Optional.empty());

        timesheetService.validerTimesheet(500L, chefPrincipal);

        assertEquals(75, tache.getAvancement());
        assertEquals(TacheStatut.EN_COURS, tache.getStatut());
    }

    @Test
    @DisplayName("Le filtrage par statut ne retourne que les timesheets correspondant à l'état demandé")
    void testListTimesheets_FiltersByStatus() {
        Timesheet soumise = new Timesheet();
        soumise.setId(501L);
        soumise.setFreelance(freelance);
        soumise.setSemaineDebut(timesheet.getSemaineDebut().plusWeeks(1));
        soumise.setStatut(TimesheetStatut.SOUMISE);

        when(freelanceRepository.findByUtilisateurId(freelanceUser.getId()))
                .thenReturn(Optional.of(freelance));
        when(timesheetRepository.findAllByFreelanceId(freelance.getId()))
                .thenReturn(List.of(timesheet, soumise));
        when(ligneTimesheetRepository.findAllByTimesheetIdIn(anyList()))
                .thenReturn(List.of());
        when(pvReceptionRepository.findAllByTimesheetIdIn(anyList()))
                .thenReturn(List.of());
        when(mapper.toTimesheetDto(any(Timesheet.class)))
                .thenAnswer(invocation -> {
                    TimesheetDto dto = new TimesheetDto();
                    dto.setId(invocation.<Timesheet>getArgument(0).getId());
                    return dto;
                });

        List<TimesheetDto> result =
                timesheetService.listTimesheets(null, TimesheetStatut.SOUMISE, userPrincipal);

        assertEquals(1, result.size());
        assertEquals(501L, result.get(0).getId());
    }

    @Test
    @DisplayName("Un chef ne voit pas une timesheet couvrant aussi le projet d'un autre chef")
    void testListTimesheets_HidesMixedProjectTimesheetFromChef() {
        UserInfo chef = new UserInfo("Chef", "CDG", "chef@cdg.ma", Role.CHEF_PROJET, true);
        chef.setId(20L);
        UserInfo autreChef = new UserInfo("Autre", "Chef", "autre@cdg.ma", Role.CHEF_PROJET, true);
        autreChef.setId(21L);

        Projet projetDuChef = new Projet();
        projetDuChef.setId(101L);
        projetDuChef.setChefProjetId(chef.getId());
        tache.setProjet(projetDuChef);

        Projet projetAutreChef = new Projet();
        projetAutreChef.setId(102L);
        projetAutreChef.setChefProjetId(autreChef.getId());
        Tache autreTache = new Tache();
        autreTache.setProjet(projetAutreChef);

        LigneTimesheet ligneChef = new LigneTimesheet();
        ligneChef.setTimesheet(timesheet);
        ligneChef.setTache(tache);
        LigneTimesheet ligneAutreChef = new LigneTimesheet();
        ligneAutreChef.setTimesheet(timesheet);
        ligneAutreChef.setTache(autreTache);

        when(timesheetRepository.findAll()).thenReturn(List.of(timesheet));
        when(ligneTimesheetRepository.findAllByTimesheetIdIn(List.of(timesheet.getId())))
                .thenReturn(List.of(ligneChef, ligneAutreChef));

        List<TimesheetDto> result = timesheetService.listTimesheets(null, new UserPrincipal(chef));

        assertTrue(result.isEmpty());
        verifyNoInteractions(mapper);
    }
}
