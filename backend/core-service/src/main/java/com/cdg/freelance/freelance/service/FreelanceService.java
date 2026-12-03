package com.cdg.freelance.freelance.service;

import com.cdg.freelance.freelance.dto.CreateFreelanceRequest;
import com.cdg.freelance.freelance.dto.FreelanceDto;
import com.cdg.freelance.freelance.dto.UpdateFreelanceRequest;
import com.cdg.freelance.freelance.entity.Freelance;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.identity.service.UserInfo;
import com.cdg.freelance.shared.exception.BusinessException;
import com.cdg.freelance.shared.exception.ResourceNotFoundException;
import com.cdg.freelance.shared.mapper.EntityMapper;
import com.cdg.freelance.freelance.repository.FreelanceRepository;
import com.cdg.freelance.identity.service.UserDirectory;
import com.cdg.freelance.identity.security.UserPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.stream.Collectors;

@Service
public class FreelanceService {

    private final FreelanceRepository freelanceRepository;
    private final UserDirectory userDirectory;
    private final EntityMapper mapper;

    public FreelanceService(FreelanceRepository freelanceRepository,
                            UserDirectory userDirectory,
                            EntityMapper mapper) {
        this.freelanceRepository = freelanceRepository;
        this.userDirectory = userDirectory;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<FreelanceDto> listFreelances() {
        return freelanceRepository.findAll().stream()
                .map(mapper::toFreelanceDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Page<FreelanceDto> listFreelances(Pageable pageable) {
        return freelanceRepository.findAll(pageable).map(mapper::toFreelanceDto);
    }

    @Transactional(readOnly = true)
    public FreelanceDto getFreelanceById(Long id, UserPrincipal currentUser) {
        Freelance f = freelanceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Freelance non trouvé avec l'id : " + id));
        if (currentUser.getRole() == Role.FREELANCE
                && (f.getUtilisateurId() == null || !f.getUtilisateurId().equals(currentUser.getId()))) {
            throw new AccessDeniedException("Vous ne pouvez consulter que votre propre fiche freelance");
        }
        return mapper.toFreelanceDto(f);
    }

    @Transactional(readOnly = true)
    public FreelanceDto getFreelanceByUserId(Long userId, UserPrincipal currentUser) {
        if (currentUser.getRole() == Role.FREELANCE && !currentUser.getId().equals(userId)) {
            throw new AccessDeniedException("Vous ne pouvez consulter que votre propre fiche freelance");
        }
        Freelance f = freelanceRepository.findByUtilisateurId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Fiche freelance non trouvée pour cet utilisateur"));
        return mapper.toFreelanceDto(f);
    }

    @Transactional(readOnly = true)
    public FreelanceDto getFreelanceByEmail(String email, UserPrincipal currentUser) {
        if (currentUser.getRole() == Role.FREELANCE && !currentUser.getUsername().equalsIgnoreCase(email)) {
            throw new AccessDeniedException("Vous ne pouvez consulter que votre propre fiche freelance");
        }
        UserInfo found = userDirectory.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Fiche freelance non trouvée pour l'email : " + email));
        Freelance f = freelanceRepository.findByUtilisateurId(found.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Fiche freelance non trouvée pour l'email : " + email));
        return mapper.toFreelanceDto(f);
    }

    @Transactional
    public FreelanceDto createFreelance(CreateFreelanceRequest req) {
        UserInfo user = userDirectory.findUser(req.getUtilisateurId())
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur non trouvé avec l'id : " + req.getUtilisateurId()));

        if (freelanceRepository.findByUtilisateurId(user.getId()).isPresent()) {
            throw new BusinessException("Cet utilisateur possède déjà une fiche freelance");
        }

        userDirectory.changeRole(user.getId(), Role.FREELANCE);

        Freelance f = new Freelance(user.getId(), req.getTjm(), req.getSpecialite(), req.getStatut());
        Freelance saved = freelanceRepository.save(f);
        return mapper.toFreelanceDto(saved);
    }

    @Transactional
    public FreelanceDto updateFreelance(Long id, UpdateFreelanceRequest req, UserPrincipal currentUser) {
        if (currentUser.getRole() != Role.ADMIN && currentUser.getRole() != Role.CHEF_PROJET) {
            throw new AccessDeniedException("Seuls les chefs de projet et administrateurs peuvent gérer les fiches freelance");
        }
        Freelance f = freelanceRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Freelance non trouvé avec l'id : " + id));

        if (currentUser.getRole() == Role.CHEF_PROJET
                && req.getTjm() != null
                && f.getTjm().compareTo(req.getTjm()) != 0) {
            throw new AccessDeniedException("Seul un administrateur peut modifier le TJM de référence");
        }
        if (currentUser.getRole() == Role.CHEF_PROJET && req.getSeuilHeuresJour() != null
                && f.getSeuilHeuresJour().compareTo(req.getSeuilHeuresJour()) != 0) {
            throw new AccessDeniedException("Seul un administrateur peut modifier le seuil journalier");
        }
        if (currentUser.getRole() == Role.ADMIN) {
            f.setTjm(req.getTjm());
            if (req.getSeuilHeuresJour() != null) {
                f.setSeuilHeuresJour(req.getSeuilHeuresJour());
            }
        }
        if (req.getSpecialite() != null) {
            f.setSpecialite(req.getSpecialite());
        }
        if (req.getStatut() != null) {
            f.setStatut(req.getStatut());
        }

        Freelance updated = freelanceRepository.save(f);
        return mapper.toFreelanceDto(updated);
    }
}
