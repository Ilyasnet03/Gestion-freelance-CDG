package com.cdg.freelance.config;

import com.cdg.freelance.freelance.entity.Freelance;
import com.cdg.freelance.freelance.repository.FreelanceRepository;
import com.cdg.freelance.identity.dto.TypeProjetDto;
import com.cdg.freelance.identity.service.UserDirectory;
import com.cdg.freelance.identity.service.UserInfo;
import com.cdg.freelance.projet.entity.Affectation;
import com.cdg.freelance.projet.entity.Projet;
import com.cdg.freelance.projet.entity.ProjetStatut;
import com.cdg.freelance.projet.entity.Tache;
import com.cdg.freelance.projet.entity.TacheStatut;
import com.cdg.freelance.projet.repository.AffectationRepository;
import com.cdg.freelance.projet.repository.ProjetRepository;
import com.cdg.freelance.projet.repository.TacheRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Données de démonstration de core-service. Les ids utilisateurs viennent d'identity-service,
 * qui peut démarrer après : l'initialisation s'exécute en arrière-plan avec nouvelles tentatives.
 */
@Component
@Profile("!prod & !production")
public class DataInitializer implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(DataInitializer.class);
    private static final int MAX_ATTEMPTS = 60;
    private static final long RETRY_DELAY_MS = 3_000;

    private final FreelanceRepository freelanceRepository;
    private final ProjetRepository projetRepository;
    private final AffectationRepository affectationRepository;
    private final TacheRepository tacheRepository;
    private final UserDirectory userDirectory;

    public DataInitializer(FreelanceRepository freelanceRepository,
                           ProjetRepository projetRepository,
                           AffectationRepository affectationRepository,
                           TacheRepository tacheRepository,
                           UserDirectory userDirectory) {
        this.freelanceRepository = freelanceRepository;
        this.projetRepository = projetRepository;
        this.affectationRepository = affectationRepository;
        this.tacheRepository = tacheRepository;
        this.userDirectory = userDirectory;
    }

    @Override
    public void run(ApplicationArguments args) {
        Thread thread = new Thread(this::initializeWithRetry, "core-data-initializer");
        thread.setDaemon(true);
        thread.start();
    }

    private void initializeWithRetry() {
        for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
            try {
                if (initialize()) {
                    return;
                }
            } catch (RuntimeException e) {
                logger.warn("Initialisation des données core échouée : {}", e.getMessage());
            }
            try {
                Thread.sleep(RETRY_DELAY_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return;
            }
        }
        logger.warn("Données de démonstration non initialisées : identity-service injoignable");
    }

    /** @return true quand l'initialisation est terminée (ou inutile). */
    synchronized boolean initialize() {
        if (freelanceRepository.count() == 0) {
            Optional<UserInfo> mehdi = userDirectory.findByEmail("mehdi.tazi@freelance.cdg.ma");
            Optional<UserInfo> youssef = userDirectory.findByEmail("youssef.chraibi@freelance.cdg.ma");
            Optional<UserInfo> fatima = userDirectory.findByEmail("fatima.idrissi@freelance.cdg.ma");
            if (mehdi.isEmpty() || youssef.isEmpty() || fatima.isEmpty()) {
                return false;
            }
            freelanceRepository.save(new Freelance(mehdi.get().getId(), new BigDecimal("5000.00"),
                    "Développeur Fullstack Angular / Spring Boot", "ACTIF"));
            freelanceRepository.save(new Freelance(youssef.get().getId(), new BigDecimal("4500.00"),
                    "Ingénieur Data & Python FastAPI", "ACTIF"));
            freelanceRepository.save(new Freelance(fatima.get().getId(), new BigDecimal("4800.00"),
                    "Expert DevOps & Cloud Docker", "ACTIF"));
        }
        return initializeDemoProject();
    }

    private boolean initializeDemoProject() {
        if (projetRepository.count() > 0) {
            return true;
        }

        TypeProjetDto tpWeb = userDirectory.listTypesProjet().stream()
                .filter(t -> "Digital Factory - Web / Mobile".equals(t.getLibelle()))
                .findFirst().orElse(null);
        UserInfo cdpAlami = userDirectory.findByEmail("cdp.alami@cdg.ma").orElse(null);
        Freelance fMehdi = userDirectory.findByEmail("mehdi.tazi@freelance.cdg.ma")
                .flatMap(u -> freelanceRepository.findByUtilisateurId(u.getId()))
                .orElse(null);

        if (tpWeb == null || cdpAlami == null || fMehdi == null) {
            return false;
        }

        Projet p1 = new Projet();
        p1.setCode("PRJ-CDG-PORTAIL-2026");
        p1.setNom("Portail Numérique Épargne & Prévoyance CDG");
        p1.setDescription("Refonte du portail web adhérents avec espace personnel et déclaration en ligne.");
        p1.setBudget(new BigDecimal("350000.00"));
        p1.setHeuresPrevues(new BigDecimal("400.00"));
        p1.setNombreTachesPrevues(2);
        p1.setDateDebut(LocalDate.now().minusMonths(2));
        p1.setDateFinPrevue(LocalDate.now().plusMonths(4));
        p1.setStatut(ProjetStatut.EN_COURS);
        p1.setTypeProjetId(tpWeb.getId());
        p1.setChefProjetId(cdpAlami.getId());
        Projet savedP1 = projetRepository.save(p1);

        Affectation affMehdi = new Affectation();
        affMehdi.setProjet(savedP1);
        affMehdi.setFreelance(fMehdi);
        affMehdi.setTjmApplique(new BigDecimal("5000.00"));
        affMehdi.setDateDebut(p1.getDateDebut());
        affMehdi.setDateFin(p1.getDateFinPrevue());
        Affectation savedAff = affectationRepository.save(affMehdi);

        Tache t1 = new Tache();
        t1.setProjet(savedP1);
        t1.setAffectation(savedAff);
        t1.setTitre("Architecture des microservices & API Gateway");
        t1.setChargeEstimee(new BigDecimal("20.0"));
        t1.setAvancement(75);
        t1.setStatut(TacheStatut.EN_COURS);
        t1.setDateDebut(p1.getDateDebut());
        t1.setDateFin(p1.getDateDebut().plusWeeks(6));
        tacheRepository.save(t1);

        Tache t2 = new Tache();
        t2.setProjet(savedP1);
        t2.setAffectation(savedAff);
        t2.setTitre("Développement des composants Frontend Angular & Material");
        t2.setChargeEstimee(new BigDecimal("30.0"));
        t2.setAvancement(40);
        t2.setStatut(TacheStatut.EN_COURS);
        t2.setDateDebut(p1.getDateDebut().plusWeeks(3));
        t2.setDateFin(p1.getDateDebut().plusWeeks(10));
        tacheRepository.save(t2);
        return true;
    }
}
