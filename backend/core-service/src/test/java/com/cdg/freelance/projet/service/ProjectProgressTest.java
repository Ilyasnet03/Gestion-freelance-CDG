package com.cdg.freelance.projet.service;

import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.projet.entity.ProjetStatut;
import com.cdg.freelance.projet.entity.Tache;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ProjectProgressTest {
    @Test
    void promotionUsesTheSameRoundedWeightedProgressAsTheProjectList() {
        Projet project = new Projet();
        Tache small = new Tache();
        small.setHeuresPrevues(BigDecimal.ONE);
        small.setAvancement(10);
        Tache large = new Tache();
        large.setHeuresPrevues(new BigDecimal("99"));
        large.setAvancement(0);

        ProjectProgress.promoteIfStarted(project, List.of(small, large));
        assertEquals(0, ProjectProgress.calculate(List.of(small, large)));
        assertEquals(ProjetStatut.PLANIFIE, project.getStatut());

        small.setAvancement(100);
        ProjectProgress.promoteIfStarted(project, List.of(small, large));
        assertEquals(ProjetStatut.EN_COURS, project.getStatut());
    }

    @Test
    void suspendedAndCompletedProjectsKeepTheirStatus() {
        Tache task = new Tache();
        task.setAvancement(100);
        for (ProjetStatut status : List.of(ProjetStatut.SUSPENDU, ProjetStatut.TERMINE)) {
            Projet project = new Projet();
            project.setStatut(status);
            ProjectProgress.promoteIfStarted(project, List.of(task));
            assertEquals(status, project.getStatut());
        }
    }
}
