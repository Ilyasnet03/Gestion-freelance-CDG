package com.cdg.freelance.timesheet.repository;

import com.cdg.freelance.timesheet.entity.Timesheet;
import com.cdg.freelance.timesheet.entity.TimesheetStatut;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface TimesheetRepository extends JpaRepository<Timesheet, Long> {
    Optional<Timesheet> findByFreelanceIdAndSemaineDebut(Long freelanceId, LocalDate semaineDebut);
    List<Timesheet> findAllByFreelanceId(Long freelanceId);
    List<Timesheet> findAllByStatut(TimesheetStatut statut);
    List<Timesheet> findAllBySemaineDebut(LocalDate semaineDebut);

    @Query("""
        SELECT t FROM Timesheet t
        WHERE (:semaine IS NULL OR t.semaineDebut = :semaine)
          AND (:statut IS NULL OR t.statut = :statut)
        """)
    Page<Timesheet> findPageForAdmin(@Param("semaine") LocalDate semaine,
                                     @Param("statut") TimesheetStatut statut,
                                     Pageable pageable);

    @Query("""
        SELECT t FROM Timesheet t
        WHERE t.freelance.id = :freelanceId
          AND (:semaine IS NULL OR t.semaineDebut = :semaine)
          AND (:statut IS NULL OR t.statut = :statut)
        """)
    Page<Timesheet> findPageForFreelance(@Param("freelanceId") Long freelanceId,
                                         @Param("semaine") LocalDate semaine,
                                         @Param("statut") TimesheetStatut statut,
                                         Pageable pageable);

    @Query("""
        SELECT t FROM Timesheet t
        WHERE (:semaine IS NULL OR t.semaineDebut = :semaine)
          AND (:statut IS NULL OR t.statut = :statut)
          AND EXISTS (
              SELECT l FROM LigneTimesheet l
              WHERE l.timesheet = t
                AND l.tache.projet.chefProjetId = :chefProjetId
          )
          AND NOT EXISTS (
              SELECT otherLine FROM LigneTimesheet otherLine
              WHERE otherLine.timesheet = t
                AND (otherLine.tache IS NULL OR otherLine.tache.projet IS NULL
                     OR otherLine.tache.projet.chefProjetId <> :chefProjetId)
          )
        """)
    Page<Timesheet> findPageForChef(@Param("chefProjetId") Long chefProjetId,
                                    @Param("semaine") LocalDate semaine,
                                    @Param("statut") TimesheetStatut statut,
                                    Pageable pageable);

    @Query("SELECT t FROM Timesheet t WHERE t.statut = :statut " +
           "AND t.freelance.id IN (SELECT a.freelance.id FROM Affectation a WHERE a.projet.chefProjetId = :chefProjetId)")
    List<Timesheet> findByStatutAndChefProjetId(@Param("statut") TimesheetStatut statut, @Param("chefProjetId") Long chefProjetId);
}
