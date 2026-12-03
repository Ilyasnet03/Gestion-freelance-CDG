package com.cdg.freelance.analyse.controller;

import com.cdg.freelance.analyse.dto.AlerteDto;
import com.cdg.freelance.identity.security.UserPrincipal;
import com.cdg.freelance.analyse.service.AlerteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/alertes")
@PreAuthorize("hasAnyRole('CHEF_PROJET', 'ADMIN')")
@Tag(name = "Alertes", description = "Consultation et traitement des alertes émises par l'analyse prédictive")
public class AlerteController {

    private final AlerteService alerteService;

    public AlerteController(AlerteService alerteService) {
        this.alerteService = alerteService;
    }

    @GetMapping
    @Operation(summary = "Lister les alertes du portefeuille de projets")
    public ResponseEntity<List<AlerteDto>> listAlertes(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(alerteService.listAlertes(principal));
    }

    @GetMapping("/page")
    @Operation(summary = "Lister une page des alertes accessibles")
    public ResponseEntity<Page<AlerteDto>> listAlertesPage(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (page < 0 || size < 1 || size > 100) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Page ou taille de page invalide");
        }
        Pageable pageable = PageRequest.of(page, size,
                Sort.by(Sort.Order.desc("dateCreation"), Sort.Order.desc("id")));
        return ResponseEntity.ok(alerteService.listAlertesPage(principal, pageable));
    }

    @PatchMapping("/{id}/traitee")
    @Operation(summary = "Marquer une alerte comme traitée par le chef de projet")
    public ResponseEntity<AlerteDto> markAsTraitee(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(alerteService.markAsTraitee(id, principal));
    }
}
