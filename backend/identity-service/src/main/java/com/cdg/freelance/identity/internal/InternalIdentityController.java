package com.cdg.freelance.identity.internal;

import com.cdg.freelance.identity.dto.TypeProjetDto;
import com.cdg.freelance.identity.entity.Parametre;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.identity.entity.Utilisateur;
import com.cdg.freelance.identity.repository.ParametreRepository;
import com.cdg.freelance.identity.repository.TypeProjetRepository;
import com.cdg.freelance.identity.repository.UtilisateurRepository;
import com.cdg.freelance.identity.service.UserInfo;
import com.cdg.freelance.identity.service.UserMapper;
import com.cdg.freelance.shared.exception.ResourceNotFoundException;
import io.swagger.v3.oas.annotations.Hidden;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** API interne (clé X-Internal-Key) consommée par core-service et analyse-service. */
@Hidden
@RestController
@RequestMapping("/internal")
public class InternalIdentityController {

    private final UtilisateurRepository utilisateurRepository;
    private final TypeProjetRepository typeProjetRepository;
    private final ParametreRepository parametreRepository;
    private final UserMapper mapper;

    public InternalIdentityController(UtilisateurRepository utilisateurRepository,
                                      TypeProjetRepository typeProjetRepository,
                                      ParametreRepository parametreRepository,
                                      UserMapper mapper) {
        this.utilisateurRepository = utilisateurRepository;
        this.typeProjetRepository = typeProjetRepository;
        this.parametreRepository = parametreRepository;
        this.mapper = mapper;
    }

    @GetMapping("/users/{id}")
    public ResponseEntity<UserInfo> user(@PathVariable Long id) {
        return utilisateurRepository.findById(id)
                .map(u -> ResponseEntity.ok(mapper.toUserInfo(u)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/users/by-email")
    public ResponseEntity<UserInfo> byEmail(@RequestParam String email) {
        return utilisateurRepository.findByEmail(email)
                .map(u -> ResponseEntity.ok(mapper.toUserInfo(u)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/users/names")
    public Map<Long, String> names(@RequestParam Collection<Long> ids) {
        Map<Long, String> names = new HashMap<>();
        utilisateurRepository.findAllById(ids)
                .forEach(u -> names.put(u.getId(), u.getPrenom() + " " + u.getNom()));
        return names;
    }

    @PutMapping("/users/{id}/role")
    @Transactional
    public ResponseEntity<Void> changeRole(@PathVariable Long id, @RequestParam Role role) {
        Utilisateur user = utilisateurRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Utilisateur non trouvé avec l'id : " + id));
        user.setRole(role);
        utilisateurRepository.save(user);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/types-projet")
    public List<TypeProjetDto> types() {
        return typeProjetRepository.findAll().stream().map(mapper::toTypeProjetDto).toList();
    }

    @GetMapping("/types-projet/{id}")
    public ResponseEntity<TypeProjetDto> type(@PathVariable Long id) {
        return typeProjetRepository.findById(id)
                .map(t -> ResponseEntity.ok(mapper.toTypeProjetDto(t)))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/parameters/{key}")
    public ResponseEntity<String> parameter(@PathVariable String key) {
        return parametreRepository.findByCle(key)
                .map(Parametre::getValeur)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
