package com.cdg.freelance.facturation.repository;

import com.cdg.freelance.facturation.entity.PvReception;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.List;

@Repository
public interface PvReceptionRepository extends JpaRepository<PvReception, Long> {
    Page<PvReception> findAllByTimesheetFreelanceUtilisateurId(Long utilisateurId, Pageable pageable);
    Optional<PvReception> findByTimesheetId(Long timesheetId);
    List<PvReception> findAllByTimesheetIdIn(List<Long> timesheetIds);
    Optional<PvReception> findByNumero(String numero);
    boolean existsByTimesheetId(Long timesheetId);
}
