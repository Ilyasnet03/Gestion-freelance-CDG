package com.cdg.freelance.identity.internal;

import com.cdg.freelance.identity.security.InternalApiKeyFilter;
import com.cdg.freelance.identity.service.FreelanceProfiles;
import com.cdg.freelance.shared.exception.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

/** Appelle core-service, propriétaire des fiches freelance. */
@Component
class RemoteFreelanceProfiles implements FreelanceProfiles {

    private static final Logger logger = LoggerFactory.getLogger(RemoteFreelanceProfiles.class);

    private final RestClient client;

    RemoteFreelanceProfiles(RestClient.Builder builder,
                            @Value("${services.core.url}") String coreUrl,
                            @Value("${application.security.internal-api-key}") String internalKey) {
        this.client = builder.baseUrl(coreUrl).defaultHeader(InternalApiKeyFilter.HEADER, internalKey).build();
    }

    @Override
    public Optional<Long> findFreelanceId(Long userId) {
        try {
            return Optional.ofNullable(client.get().uri("/internal/freelances/by-user/{id}", userId)
                    .retrieve().body(Long.class));
        } catch (HttpClientErrorException.NotFound e) {
            return Optional.empty();
        } catch (RestClientException e) {
            logger.warn("core-service indisponible, freelanceId non résolu pour l'utilisateur {}", userId);
            return Optional.empty();
        }
    }

    @Override
    public Long createFreelance(Long userId, BigDecimal tjm, String specialite) {
        try {
            Map<String, Object> body = new java.util.HashMap<>();
            body.put("utilisateurId", userId);
            body.put("tjm", tjm);
            body.put("specialite", specialite);
            return client.post().uri("/internal/freelances").body(body).retrieve().body(Long.class);
        } catch (RestClientException e) {
            throw new BusinessException("Création de la fiche freelance impossible : service freelances indisponible");
        }
    }
}
