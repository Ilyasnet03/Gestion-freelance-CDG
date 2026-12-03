package com.cdg.freelance.projet.service;

import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.projet.entity.ProjetStatut;
import com.cdg.freelance.projet.entity.Tache;
import com.cdg.freelance.projet.repository.ProjetRepository;
import com.cdg.freelance.projet.repository.TacheRepository;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
public class ProjectStatusReconciliation {
    private final ProjetRepository projets;
    private final TacheRepository taches;

    public ProjectStatusReconciliation(ProjetRepository projets, TacheRepository taches) {
        this.projets = projets;
        this.taches = taches;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void reconcile() {
        List<Projet> planned = projets.findAllByStatut(ProjetStatut.PLANIFIE);
        if (planned.isEmpty()) return;
        Map<Long, List<Tache>> byProject = taches.findAllByProjetIdIn(
                planned.stream().map(Projet::getId).toList()).stream()
                .collect(Collectors.groupingBy(task -> task.getProjet().getId()));
        for (Projet project : planned) {
            ProjectProgress.promoteIfStarted(project, byProject.getOrDefault(project.getId(), List.of()));
        }
    }
}
