package com.cdg.freelance;

import com.cdg.freelance.freelance.dto.CreateFreelanceRequest;
import com.cdg.freelance.freelance.dto.FreelanceDto;
import com.cdg.freelance.freelance.dto.UpdateFreelanceRequest;
import com.cdg.freelance.freelance.entity.Freelance;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.identity.service.UserInfo;
import com.cdg.freelance.shared.exception.BusinessException;
import com.cdg.freelance.shared.mapper.EntityMapper;
import com.cdg.freelance.freelance.repository.FreelanceRepository;
import com.cdg.freelance.identity.service.UserDirectory;
import com.cdg.freelance.identity.security.UserPrincipal;
import com.cdg.freelance.freelance.service.FreelanceService;
import org.springframework.security.access.AccessDeniedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class FreelanceServiceTest {

    @Mock
    private FreelanceRepository freelanceRepository;

    @Mock
    private UserDirectory userDirectory;

    @Mock
    private EntityMapper mapper;

    @InjectMocks
    private FreelanceService freelanceService;

    @Test
    @DisplayName("Retourne la fiche freelance d'un utilisateur via son identifiant")
    void getFreelanceByUserId_returnsMappedDto() {
        UserInfo user = new UserInfo("Tazi", "Mehdi", "mehdi.tazi@cdg.ma", Role.FREELANCE, true);
        user.setId(7L);

        Freelance freelance = new Freelance(user.getId(), new BigDecimal("550.00"), "Java", "ACTIF");
        freelance.setId(33L);

        FreelanceDto expected = new FreelanceDto();
        expected.setId(33L);
        expected.setUtilisateurId(7L);
        expected.setTjm(new BigDecimal("550.00"));
        expected.setSpecialite("Java");
        expected.setStatut("ACTIF");

        when(freelanceRepository.findByUtilisateurId(7L)).thenReturn(Optional.of(freelance));
        when(mapper.toFreelanceDto(freelance)).thenReturn(expected);

        FreelanceDto actual = freelanceService.getFreelanceByUserId(7L, new UserPrincipal(user));

        assertSame(expected, actual);
        assertEquals(7L, actual.getUtilisateurId());
        assertEquals("Java", actual.getSpecialite());
    }

    @Test
    @DisplayName("Une fiche freelance ne peut pas être créée deux fois pour le même utilisateur")
    void createFreelance_throwsWhenUserAlreadyHasProfile() {
        UserInfo user = new UserInfo("Martin", "Sophie", "sophie.martin@cdg.ma", Role.FREELANCE, true);
        user.setId(15L);

        CreateFreelanceRequest request = new CreateFreelanceRequest();
        request.setUtilisateurId(15L);
        request.setTjm(new BigDecimal("600.00"));
        request.setSpecialite("Data");
        request.setStatut("ACTIF");

        when(userDirectory.findUser(15L)).thenReturn(Optional.of(user));
        when(freelanceRepository.findByUtilisateurId(15L)).thenReturn(Optional.of(new Freelance(user.getId(), new BigDecimal("500.00"), "Dev", "ACTIF")));

        BusinessException exception = assertThrows(BusinessException.class, () -> freelanceService.createFreelance(request));

        assertTrue(exception.getMessage().contains("déjà"));
    }

    @Test
    void onlyAdminCanChangeDailyThreshold() {
        UserInfo user = new UserInfo("Tazi", "Mehdi", "mehdi@cdg.ma", Role.FREELANCE, true);
        Freelance freelance = new Freelance(user.getId(), new BigDecimal("550"), "Java", "ACTIF");
        UpdateFreelanceRequest request = new UpdateFreelanceRequest();
        request.setTjm(new BigDecimal("550"));
        request.setSeuilHeuresJour(new BigDecimal("7.5"));
        when(freelanceRepository.findById(33L)).thenReturn(Optional.of(freelance));

        UserInfo chef = new UserInfo("Chef", "CDG", "chef@cdg.ma", Role.CHEF_PROJET, true);
        assertThrows(AccessDeniedException.class, () ->
                freelanceService.updateFreelance(33L, request, new UserPrincipal(chef)));
        assertEquals(new BigDecimal("8.00"), freelance.getSeuilHeuresJour());

        UserInfo admin = new UserInfo("Admin", "CDG", "admin@cdg.ma", Role.ADMIN, true);
        when(freelanceRepository.save(freelance)).thenReturn(freelance);
        freelanceService.updateFreelance(33L, request, new UserPrincipal(admin));
        assertEquals(new BigDecimal("7.5"), freelance.getSeuilHeuresJour());
        verify(freelanceRepository).save(freelance);
    }
}
