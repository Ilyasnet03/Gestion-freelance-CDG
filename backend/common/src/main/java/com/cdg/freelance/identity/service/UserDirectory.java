package com.cdg.freelance.identity.service;

import com.cdg.freelance.identity.dto.TypeProjetDto;
import com.cdg.freelance.identity.entity.Role;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Contrat du service d'identité vu par les autres services.
 * Implémenté côté client par un appel REST vers identity-service.
 */
public interface UserDirectory {

    Optional<UserInfo> findUser(Long id);

    Optional<UserInfo> findByEmail(String email);

    String fullName(Long id);

    Map<Long, String> fullNames(Collection<Long> ids);

    Optional<TypeProjetDto> findTypeProjet(Long id);

    List<TypeProjetDto> listTypesProjet();

    Optional<String> parameter(String key);

    void changeRole(Long userId, Role role);
}
