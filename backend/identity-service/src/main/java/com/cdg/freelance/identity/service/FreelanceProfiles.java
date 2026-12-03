package com.cdg.freelance.identity.service;

import java.math.BigDecimal;
import java.util.Optional;

/** Port vers core-service, qui possède les fiches freelance. */
public interface FreelanceProfiles {

    Optional<Long> findFreelanceId(Long userId);

    Long createFreelance(Long userId, BigDecimal tjm, String specialite);
}
