package com.cdg.freelance.facturation.service;

import com.cdg.freelance.facturation.dto.PaiementDto;
import com.cdg.freelance.facturation.dto.UpdatePaiementRequest;
import com.cdg.freelance.projet.entity.Affectation;
import com.cdg.freelance.timesheet.entity.LigneTimesheet;
import com.cdg.freelance.facturation.entity.Paiement;
import com.cdg.freelance.facturation.entity.PaiementStatut;
import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.projet.entity.Tache;
import com.cdg.freelance.timesheet.entity.Timesheet;
import com.cdg.freelance.shared.exception.BusinessException;
import com.cdg.freelance.shared.exception.ResourceNotFoundException;
import com.cdg.freelance.shared.mapper.EntityMapper;
import com.cdg.freelance.projet.repository.AffectationRepository;
import com.cdg.freelance.timesheet.repository.LigneTimesheetRepository;
import com.cdg.freelance.facturation.repository.PaiementRepository;
import com.cdg.freelance.identity.security.UserPrincipal;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.LocalDate;
import java.util.List;
import java.util.Collection;
import java.util.stream.Collectors;

@Service
public class PaiementService {

    private final PaiementRepository paiementRepository;
    private final LigneTimesheetRepository ligneTimesheetRepository;
    private final AffectationRepository affectationRepository;
    private final EntityMapper mapper;

    public PaiementService(PaiementRepository paiementRepository,
                           LigneTimesheetRepository ligneTimesheetRepository,
                           AffectationRepository affectationRepository,
                           EntityMapper mapper) {
        this.paiementRepository = paiementRepository;
        this.ligneTimesheetRepository = ligneTimesheetRepository;
        this.affectationRepository = affectationRepository;
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public List<PaiementDto> listPaiements(UserPrincipal currentUser) {
        if (currentUser.getRole() == Role.ADMIN) {
            return paiementRepository.findAll().stream()
                    .map(mapper::toPaiementDto)
                    .collect(Collectors.toList());
        }

        if (currentUser.getRole() != Role.CHEF_PROJET) {
            throw new AccessDeniedException("Le suivi des paiements est réservé aux chefs de projet et administrateurs");
        }

        return paiementRepository.findAll().stream()
                .filter(p -> isManagedByChef(p, currentUser.getId()))
                .map(mapper::toPaiementDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public Page<PaiementDto> listPaiementsPage(UserPrincipal currentUser, Pageable pageable) {
        if (currentUser.getRole() == Role.ADMIN) {
            return paiementRepository.findAll(pageable).map(mapper::toPaiementDto);
        }
        List<PaiementDto> visible = listPaiements(currentUser);
        int start = (int) Math.min(pageable.getOffset(), visible.size());
        int end = Math.min(start + pageable.getPageSize(), visible.size());
        return new PageImpl<>(visible.subList(start, end), pageable, visible.size());
    }

    @Transactional(readOnly = true)
    public List<PaiementDto> listPaiementsForTimesheets(Collection<Long> timesheetIds, UserPrincipal currentUser) {
        if (timesheetIds == null || timesheetIds.isEmpty()) return List.of();
        if (currentUser.getRole() != Role.ADMIN && currentUser.getRole() != Role.CHEF_PROJET) {
            throw new AccessDeniedException("Le suivi des paiements est réservé aux chefs de projet et administrateurs");
        }
        return paiementRepository.findAllByPvReceptionTimesheetIdIn(List.copyOf(timesheetIds)).stream()
                .filter(p -> currentUser.getRole() == Role.ADMIN || isManagedByChef(p, currentUser.getId()))
                .map(mapper::toPaiementDto)
                .toList();
    }

    @Transactional
    public PaiementDto updatePaiement(Long id, UpdatePaiementRequest req, UserPrincipal currentUser) {
        Paiement p = paiementRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Paiement non trouvé avec l'id : " + id));

        if (currentUser.getRole() != Role.ADMIN
                && (currentUser.getRole() != Role.CHEF_PROJET || !isManagedByChef(p, currentUser.getId()))) {
            throw new AccessDeniedException("Ce paiement ne relève pas de votre périmètre");
        }
        if (req.getStatut() != PaiementStatut.PAYE) {
            throw new BusinessException("Seule la confirmation du paiement est autorisée");
        }
        if (p.getStatut() == PaiementStatut.PAYE) {
            throw new BusinessException("Ce paiement est déjà confirmé");
        }

        p.setStatut(PaiementStatut.PAYE);
        p.setDatePaiement(req.getDatePaiement() != null ? req.getDatePaiement() : LocalDate.now());
        if (req.getReference() != null) {
            p.setReference(req.getReference().trim());
        }

        Paiement saved = paiementRepository.save(p);
        return mapper.toPaiementDto(saved);
    }

    private boolean isManagedByChef(Paiement paiement, Long chefProjetId) {
        if (paiement.getPvReception() == null || paiement.getPvReception().getTimesheet() == null) {
            return false;
        }

        Timesheet timesheet = paiement.getPvReception().getTimesheet();
        List<LigneTimesheet> lignes = ligneTimesheetRepository.findAllByTimesheetId(timesheet.getId());
        if (!lignes.isEmpty()) {
            return lignes.stream().allMatch(line -> {
                Tache task = line.getTache();
                Projet project = task == null ? null : task.getProjet();
                return project != null
                        && project.getChefProjetId() != null
                        && project.getChefProjetId().equals(chefProjetId);
            });
        }

        if (timesheet.getFreelance() == null || timesheet.getSemaineDebut() == null) {
            return false;
        }
        List<Affectation> affectations = affectationRepository.findActiveAffectationsByFreelanceAndDate(
                timesheet.getFreelance().getId(), timesheet.getSemaineDebut());
        return !affectations.isEmpty() && affectations.stream()
                .allMatch(affectation -> affectation.getProjet() != null
                        && affectation.getProjet().getChefProjetId() != null
                        && affectation.getProjet().getChefProjetId().equals(chefProjetId));
    }
}
