package com.cdg.freelance;

import com.cdg.freelance.freelance.entity.Freelance;
import com.cdg.freelance.projet.entity.Affectation;
import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.projet.entity.Tache;
import com.cdg.freelance.projet.repository.TacheRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=create-drop")
class TacheRepositoryTest {
    @Autowired private EntityManager entityManager;
    @Autowired private TacheRepository tacheRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void findsSharedAndLegacyAssignmentsWithPagedQueries() {
        Projet project = new Projet();
        project.setCode("TEST-MULTI");
        project.setNom("Projet de test");
        project.setBudget(new BigDecimal("10000"));
        project.setDateDebut(LocalDate.of(2026, 1, 1));
        project.setDateFinPrevue(LocalDate.of(2026, 12, 31));
        project.setTypeProjetId(1L);
        project.setChefProjetId(1L);
        entityManager.persist(project);
        entityManager.flush();

        Freelance firstFreelance = persistFreelance(101L);
        Freelance secondFreelance = persistFreelance(102L);
        Affectation firstAssignment = persistAssignment(project, firstFreelance);
        Affectation secondAssignment = persistAssignment(project, secondFreelance);

        Tache sharedTask = new Tache();
        sharedTask.setProjet(project);
        sharedTask.setTitre("Tâche partagée");
        sharedTask.setAffectations(List.of(firstAssignment, secondAssignment));
        entityManager.persist(sharedTask);

        Tache legacyTask = new Tache();
        legacyTask.setProjet(project);
        legacyTask.setTitre("Tâche historique");
        entityManager.persist(legacyTask);
        entityManager.flush();
        jdbcTemplate.update("UPDATE tache SET affectation_id = ? WHERE id = ?",
                firstAssignment.getId(), legacyTask.getId());
        entityManager.clear();

        List<Tache> firstFreelanceTasks =
                tacheRepository.findAllByAffectationFreelanceId(firstFreelance.getId());
        assertEquals(2, firstFreelanceTasks.size());
        assertEquals(1, firstFreelanceTasks.stream()
                .filter(task -> task.getTitre().equals("Tâche historique"))
                .findFirst()
                .orElseThrow()
                .getAffectations()
                .size());
        assertEquals(1, tacheRepository.findAllByAffectationFreelanceId(secondFreelance.getId()).size());
        assertEquals(2, tacheRepository.findAllByAffectationFreelanceId(
                firstFreelance.getId(), PageRequest.of(0, 10)).getTotalElements());
    }

    @Test
    void persistsAddedAssignmentOnAnExistingTask() {
        Projet project = new Projet();
        project.setCode("TEST-UPDATE");
        project.setNom("Projet modification");
        project.setBudget(new BigDecimal("10000"));
        project.setDateDebut(LocalDate.of(2026, 1, 1));
        project.setDateFinPrevue(LocalDate.of(2026, 12, 31));
        project.setTypeProjetId(1L);
        project.setChefProjetId(1L);
        entityManager.persist(project);
        entityManager.flush();

        Freelance firstFreelance = persistFreelance(103L);
        Freelance secondFreelance = persistFreelance(104L);
        Affectation firstAssignment = persistAssignment(project, firstFreelance);
        Affectation secondAssignment = persistAssignment(project, secondFreelance);
        Tache task = new Tache();
        task.setProjet(project);
        task.setTitre("Tâche à modifier");
        task.setAffectation(firstAssignment);
        entityManager.persist(task);
        entityManager.flush();
        Long taskId = task.getId();
        entityManager.clear();

        Tache persistedTask = tacheRepository.findById(taskId).orElseThrow();
        Affectation persistedFirst = entityManager.find(Affectation.class, firstAssignment.getId());
        Affectation persistedSecond = entityManager.find(Affectation.class, secondAssignment.getId());
        persistedTask.setAffectations(List.of(persistedFirst, persistedSecond));
        tacheRepository.saveAndFlush(persistedTask);
        entityManager.clear();

        Tache updatedTask = tacheRepository.findAllByAffectationFreelanceId(secondFreelance.getId())
                .stream()
                .filter(candidate -> candidate.getId().equals(taskId))
                .findFirst()
                .orElseThrow();
        assertEquals(2, updatedTask.getAffectations().size());
    }

    private Freelance persistFreelance(Long userId) {
        Freelance freelance = new Freelance(userId, new BigDecimal("5000"), "Développement", "ACTIF");
        entityManager.persist(freelance);
        entityManager.flush();
        return freelance;
    }

    private Affectation persistAssignment(Projet project, Freelance freelance) {
        Affectation assignment = new Affectation();
        assignment.setProjet(project);
        assignment.setFreelance(freelance);
        assignment.setTjmApplique(new BigDecimal("5000"));
        assignment.setDateDebut(LocalDate.of(2026, 1, 1));
        assignment.setDateFin(LocalDate.of(2026, 12, 31));
        entityManager.persist(assignment);
        entityManager.flush();
        return assignment;
    }
}
