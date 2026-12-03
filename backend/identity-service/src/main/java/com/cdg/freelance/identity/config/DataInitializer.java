package com.cdg.freelance.identity.config;

import com.cdg.freelance.identity.entity.Parametre;
import com.cdg.freelance.identity.entity.Role;
import com.cdg.freelance.identity.entity.TypeProjet;
import com.cdg.freelance.identity.entity.Utilisateur;
import com.cdg.freelance.identity.repository.ParametreRepository;
import com.cdg.freelance.identity.repository.TypeProjetRepository;
import com.cdg.freelance.identity.repository.UtilisateurRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

/** Données de démonstration d'identity-service (paramètres, types de projet, utilisateurs). */
@Component
@Profile("!prod & !production")
public class DataInitializer implements CommandLineRunner {

    private final UtilisateurRepository utilisateurRepository;
    private final TypeProjetRepository typeProjetRepository;
    private final ParametreRepository parametreRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(UtilisateurRepository utilisateurRepository,
                           TypeProjetRepository typeProjetRepository,
                           ParametreRepository parametreRepository,
                           PasswordEncoder passwordEncoder) {
        this.utilisateurRepository = utilisateurRepository;
        this.typeProjetRepository = typeProjetRepository;
        this.parametreRepository = parametreRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (parametreRepository.count() == 0) {
            parametreRepository.saveAll(List.of(
                    new Parametre("TJM_DEFAUT", "4500"),
                    new Parametre("SEUIL_BUDGET_ATTENTION", "80"),
                    new Parametre("SEUIL_BUDGET_CRITIQUE", "100"),
                    new Parametre("SEUIL_RETARD_ATTENTION", "15"),
                    new Parametre("SEUIL_RETARD_CRITIQUE", "30"),
                    new Parametre("DELAI_VALIDATION_JOURS", "3"),
                    new Parametre("MAX_HEURES_JOUR_INFO", "10"),
                    new Parametre("MAX_HEURES_SEMAINE_INFO", "48")
            ));
        }

        if (typeProjetRepository.count() == 0) {
            typeProjetRepository.saveAll(List.of(
                    new TypeProjet("Digital Factory - Web / Mobile"),
                    new TypeProjet("Système d'Information Épargne"),
                    new TypeProjet("Modernisation Prévoyance"),
                    new TypeProjet("Infrastructure Cloud & Data"),
                    new TypeProjet("Cybersécurité & Conformité")
            ));
        }

        if (utilisateurRepository.count() == 0) {
            String pwd = passwordEncoder.encode("password123");
            utilisateurRepository.saveAll(List.of(
                    new Utilisateur("BENLOUALI", "Ilyas", "admin@cdg.ma", pwd, Role.ADMIN, true),
                    new Utilisateur("EL ALAMI", "Karim", "cdp.alami@cdg.ma", pwd, Role.CHEF_PROJET, true),
                    new Utilisateur("BENNANI", "Sofia", "cdp.bennani@cdg.ma", pwd, Role.CHEF_PROJET, true),
                    new Utilisateur("TAZI", "Mehdi", "mehdi.tazi@freelance.cdg.ma", pwd, Role.FREELANCE, true),
                    new Utilisateur("CHRAIBI", "Youssef", "youssef.chraibi@freelance.cdg.ma", pwd, Role.FREELANCE, true),
                    new Utilisateur("IDRISSI", "Fatima", "fatima.idrissi@freelance.cdg.ma", pwd, Role.FREELANCE, true)
            ));
        }
    }
}
