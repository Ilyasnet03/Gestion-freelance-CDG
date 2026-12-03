package com.cdg.freelance.integration;

import com.cdg.freelance.freelance.entity.Freelance;
import com.cdg.freelance.freelance.repository.FreelanceRepository;
import com.cdg.freelance.shared.exception.BusinessException;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

/** API interne (clé X-Internal-Key) utilisée par identity-service pour gérer les fiches freelance. */
@Hidden
@RestController
@RequestMapping("/internal/freelances")
public class InternalFreelanceController {

    public record CreateRequest(Long utilisateurId, BigDecimal tjm, String specialite) {}

    private final FreelanceRepository freelanceRepository;

    public InternalFreelanceController(FreelanceRepository freelanceRepository) {
        this.freelanceRepository = freelanceRepository;
    }

    @GetMapping("/by-user/{userId}")
    @Transactional(readOnly = true)
    public ResponseEntity<Long> byUser(@PathVariable Long userId) {
        return freelanceRepository.findByUtilisateurId(userId)
                .map(f -> ResponseEntity.ok(f.getId()))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping
    @Transactional
    public Long create(@RequestBody CreateRequest request) {
        if (freelanceRepository.findByUtilisateurId(request.utilisateurId()).isPresent()) {
            throw new BusinessException("Cet utilisateur possède déjà une fiche freelance");
        }
        return freelanceRepository.save(
                new Freelance(request.utilisateurId(), request.tjm(), request.specialite(), "ACTIF")).getId();
    }
}
