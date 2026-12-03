package com.cdg.freelance.facturation.controller;

import com.cdg.freelance.facturation.dto.PaiementDto;
import com.cdg.freelance.facturation.dto.PvDto;
import com.cdg.freelance.facturation.dto.UpdatePaiementRequest;
import com.cdg.freelance.identity.security.UserPrincipal;
import com.cdg.freelance.facturation.service.PaiementService;
import com.cdg.freelance.facturation.service.PvService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Collection;

@RestController
@RequestMapping("/api")
@Tag(name = "Facturation", description = "Procès-Verbaux de réception (PV) et suivi des règlements fournisseurs")
public class FacturationController {

    private final PvService pvService;
    private final PaiementService paiementService;

    public FacturationController(PvService pvService, PaiementService paiementService) {
        this.pvService = pvService;
        this.paiementService = paiementService;
    }

    @GetMapping("/pv")
    @Operation(summary = "Lister les PV de réception selon le périmètre de l'utilisateur")
    public ResponseEntity<List<PvDto>> listPvs(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(pvService.listPvs(principal));
    }

    @GetMapping("/pv/page")
    @Operation(summary = "Lister une page de procès-verbaux accessibles")
    public ResponseEntity<Page<PvDto>> listPvsPage(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @AuthenticationPrincipal UserPrincipal principal) {
        Pageable pageable = checkedPage(page, size);
        return ResponseEntity.ok(pvService.listPvsPage(principal, pageable));
    }

    @GetMapping("/pv/{id}")
    @Operation(summary = "Consulter le détail d'un PV de réception")
    public ResponseEntity<PvDto> getPv(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(pvService.getPvById(id, principal));
    }

    @GetMapping("/pv/{id}/pdf")
    @Operation(summary = "Télécharger le document PDF officiel du PV de réception")
    public ResponseEntity<byte[]> downloadPvPdf(@PathVariable Long id, @AuthenticationPrincipal UserPrincipal principal) {
        byte[] pdfData = pvService.getPdfBytes(id, principal);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"PV-CDG-" + id + ".pdf\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfData);
    }

    @GetMapping("/paiements")
    @PreAuthorize("hasAnyRole('CHEF_PROJET', 'ADMIN')")
    @Operation(summary = "Lister et suivre les paiements des prestations freelances")
    public ResponseEntity<List<PaiementDto>> listPaiements(@AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(paiementService.listPaiements(principal));
    }

    @GetMapping("/paiements/page")
    @PreAuthorize("hasAnyRole('CHEF_PROJET', 'ADMIN')")
    @Operation(summary = "Lister une page de paiements accessibles")
    public ResponseEntity<Page<PaiementDto>> listPaiementsPage(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @AuthenticationPrincipal UserPrincipal principal) {
        Pageable pageable = checkedPage(page, size);
        return ResponseEntity.ok(paiementService.listPaiementsPage(principal, pageable));
    }

    @GetMapping("/paiements/by-timesheets")
    @PreAuthorize("hasAnyRole('CHEF_PROJET', 'ADMIN')")
    public ResponseEntity<List<PaiementDto>> listPaymentsForTimesheets(
            @RequestParam Collection<Long> ids,
            @AuthenticationPrincipal UserPrincipal principal) {
        if (ids.size() > 100) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Trop de feuilles de temps demandées");
        }
        return ResponseEntity.ok(paiementService.listPaiementsForTimesheets(ids, principal));
    }

    @PatchMapping("/paiements/{id}")
    @PreAuthorize("hasAnyRole('CHEF_PROJET', 'ADMIN')")
    @Operation(summary = "Mettre à jour le statut du paiement (ex: EN_ATTENTE -> PAYE)")
    public ResponseEntity<PaiementDto> updatePaiement(@PathVariable Long id, @Valid @RequestBody UpdatePaiementRequest req,
                                                       @AuthenticationPrincipal UserPrincipal principal) {
        return ResponseEntity.ok(paiementService.updatePaiement(id, req, principal));
    }

    private static Pageable checkedPage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Page ou taille de page invalide");
        }
        return PageRequest.of(page, size, Sort.by(Sort.Order.desc("id")));
    }
}
