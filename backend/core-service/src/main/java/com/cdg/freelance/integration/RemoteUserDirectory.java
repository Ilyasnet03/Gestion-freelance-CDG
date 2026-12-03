package com.cdg.freelance.integration;

import com.cdg.freelance.identity.dto.TypeProjetDto;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.identity.security.InternalApiKeyFilter;
import com.cdg.freelance.identity.service.UserDirectory;
import com.cdg.freelance.identity.service.UserInfo;
import com.cdg.freelance.shared.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Client REST d'identity-service. Les lectures sont mises en cache 30 s et dégradent
 * en résultat vide si identity est indisponible ; seule la modification de rôle échoue.
 */
@Component
class RemoteUserDirectory implements UserDirectory {

    private static final Logger logger = LoggerFactory.getLogger(RemoteUserDirectory.class);
    private static final long TTL_MS = 30_000;

    private final RestClient client;
    private final TtlCache<Long, UserInfo> users = new TtlCache<>(TTL_MS);
    private final TtlCache<Long, String> names = new TtlCache<>(TTL_MS);
    private final TtlCache<String, List<TypeProjetDto>> types = new TtlCache<>(TTL_MS);
    private final TtlCache<String, String> parameters = new TtlCache<>(TTL_MS);

    RemoteUserDirectory(RestClient.Builder builder,
                        @Value("${services.identity.url}") String identityUrl,
                        @Value("${application.security.internal-api-key}") String internalKey) {
        this.client = builder.baseUrl(identityUrl).defaultHeader(InternalApiKeyFilter.HEADER, internalKey).build();
    }

    @Override
    public Optional<UserInfo> findUser(Long id) {
        if (id == null) {
            return Optional.empty();
        }
        Optional<UserInfo> cached = users.get(id);
        if (cached.isPresent()) {
            return cached;
        }
        Optional<UserInfo> user = fetch(() -> client.get().uri("/internal/users/{id}", id)
                .retrieve().body(UserInfo.class));
        user.ifPresent(u -> users.put(id, u));
        return user;
    }

    @Override
    public Optional<UserInfo> findByEmail(String email) {
        return fetch(() -> client.get().uri(b -> b.path("/internal/users/by-email").queryParam("email", email).build())
                .retrieve().body(UserInfo.class));
    }

    @Override
    public String fullName(Long id) {
        if (id == null) {
            return null;
        }
        return fullNames(Set.of(id)).get(id);
    }

    @Override
    public Map<Long, String> fullNames(Collection<Long> ids) {
        Map<Long, String> result = new HashMap<>();
        Set<Long> missing = ids.stream().filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        missing.removeIf(id -> names.get(id).map(n -> result.put(id, n) != null || true).orElse(false));
        if (missing.isEmpty()) {
            return result;
        }
        String csv = missing.stream().map(String::valueOf).collect(Collectors.joining(","));
        try {
            Map<Long, String> fetched = client.get().uri(b -> b.path("/internal/users/names").queryParam("ids", csv).build())
                    .retrieve().body(new ParameterizedTypeReference<Map<Long, String>>() {});
            if (fetched != null) {
                fetched.forEach((id, name) -> {
                    names.put(id, name);
                    result.put(id, name);
                });
            }
        } catch (RestClientException e) {
            logger.warn("identity-service indisponible, noms utilisateurs non résolus");
        }
        return result;
    }

    @Override
    public Optional<TypeProjetDto> findTypeProjet(Long id) {
        return listTypesProjet().stream().filter(t -> t.getId().equals(id)).findFirst();
    }

    @Override
    public List<TypeProjetDto> listTypesProjet() {
        Optional<List<TypeProjetDto>> cached = types.get("all");
        if (cached.isPresent()) {
            return cached.get();
        }
        try {
            List<TypeProjetDto> fetched = client.get().uri("/internal/types-projet").retrieve()
                    .body(new ParameterizedTypeReference<List<TypeProjetDto>>() {});
            if (fetched != null) {
                types.put("all", fetched);
                return fetched;
            }
        } catch (RestClientException e) {
            logger.warn("identity-service indisponible, types de projet non résolus");
        }
        return List.of();
    }

    @Override
    public Optional<String> parameter(String key) {
        Optional<String> cached = parameters.get(key);
        if (cached.isPresent()) {
            return cached;
        }
        Optional<String> value = fetch(() -> client.get().uri("/internal/parameters/{key}", key)
                .retrieve().body(String.class));
        value.ifPresent(v -> parameters.put(key, v));
        return value;
    }

    @Override
    public void changeRole(Long userId, Role role) {
        try {
            client.put().uri(b -> b.path("/internal/users/{id}/role").queryParam("role", role).build(userId))
                    .retrieve().toBodilessEntity();
            users.evict(userId);
        } catch (RestClientException e) {
            throw new BusinessException("Modification du rôle impossible : service d'identité indisponible");
        }
    }

    private <T> Optional<T> fetch(java.util.function.Supplier<T> call) {
        try {
            return Optional.ofNullable(call.get());
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            logger.warn("identity-service indisponible : {}", e.getMessage());
            return Optional.empty();
        }
    }
}
