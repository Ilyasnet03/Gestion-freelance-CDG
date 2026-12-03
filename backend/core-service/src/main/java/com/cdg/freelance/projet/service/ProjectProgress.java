package com.cdg.freelance.projet.service;

import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.projet.entity.ProjetStatut;
import com.cdg.freelance.projet.entity.Tache;

import java.util.List;

public final class ProjectProgress {
    private ProjectProgress() {}

    public static int calculate(List<Tache> tasks) {
        if (tasks.isEmpty()) return 0;
        double totalWeight = tasks.stream().mapToDouble(ProjectProgress::weight).sum();
        double progress = tasks.stream()
                .mapToDouble(task -> (task.getAvancement() != null ? task.getAvancement() : 0) * weight(task))
                .sum();
        return (int) Math.round(progress / totalWeight);
    }

    public static void promoteIfStarted(Projet project, List<Tache> tasks) {
        if (project.getStatut() == ProjetStatut.PLANIFIE && calculate(tasks) > 0) {
            project.setStatut(ProjetStatut.EN_COURS);
        }
    }

    private static double weight(Tache task) {
        return task.getHeuresPrevues().signum() > 0 ? task.getHeuresPrevues().doubleValue() : 8.0;
    }
}
