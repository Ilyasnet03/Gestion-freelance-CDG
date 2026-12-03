package com.cdg.freelance.analyse.repository;

import com.cdg.freelance.analyse.entity.Alerte;
import com.cdg.freelance.analyse.entity.AlerteType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface AlerteRepository extends JpaRepository<Alerte, Long> {
    Page<Alerte> findAllByProjetIdIn(java.util.Collection<Long> projetIds, Pageable pageable);
    List<Alerte> findAllByProjetId(Long projetId);
    List<Alerte> findAllByTraitee(Boolean traitee);
    Optional<Alerte> findByProjetIdAndTypeAndTraitee(Long projetId, AlerteType type, Boolean traitee);
}
