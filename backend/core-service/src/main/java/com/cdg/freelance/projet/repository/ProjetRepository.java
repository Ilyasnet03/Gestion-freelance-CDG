package com.cdg.freelance.projet.repository;

import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.projet.entity.ProjetStatut;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProjetRepository extends JpaRepository<Projet, Long> {
    Optional<Projet> findByCode(String code);
    boolean existsByCode(String code);
    List<Projet> findAllByChefProjetId(Long chefProjetId);
    Page<Projet> findAllByChefProjetId(Long chefProjetId, Pageable pageable);
    List<Projet> findAllByStatut(ProjetStatut statut);
}
