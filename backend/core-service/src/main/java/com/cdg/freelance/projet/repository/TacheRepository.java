package com.cdg.freelance.projet.repository;

import com.cdg.freelance.projet.entity.Tache;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface TacheRepository extends JpaRepository<Tache, Long> {
    List<Tache> findAllByProjetId(Long projetId);
    List<Tache> findAllByProjetIdIn(List<Long> projetIds);
    List<Tache> findAllByAffectationId(Long affectationId);
    @Query("SELECT DISTINCT t FROM Tache t LEFT JOIN t.affectations a " +
            "WHERE a.freelance.id = :freelanceId OR t.affectation.freelance.id = :freelanceId")
    List<Tache> findAllByAffectationFreelanceId(@Param("freelanceId") Long freelanceId);

    @Query(value = "SELECT DISTINCT t FROM Tache t LEFT JOIN t.affectations a " +
            "WHERE a.freelance.id = :freelanceId OR t.affectation.freelance.id = :freelanceId",
            countQuery = "SELECT COUNT(DISTINCT t) FROM Tache t LEFT JOIN t.affectations a " +
                    "WHERE a.freelance.id = :freelanceId OR t.affectation.freelance.id = :freelanceId")
    Page<Tache> findAllByAffectationFreelanceId(@Param("freelanceId") Long freelanceId, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM Tache t WHERE t.id = :id")
    Optional<Tache> findForUpdateById(@Param("id") Long id);
}
