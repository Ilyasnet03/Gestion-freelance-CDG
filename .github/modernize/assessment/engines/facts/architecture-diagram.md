# Architecture Diagram

Cette vue décrit l'architecture observée dans le dépôt et les relations principales entre ses composants. Les composants nombreux sont regroupés par couche et domaine fonctionnel.

## Application Architecture

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
```mermaid
flowchart TD
    subgraph ClientLayer["Client"]
        Browser1["Navigateur"]
        Angular1["Angular et PrimeNG"]
        Session1[("Session Storage")]
    end
    subgraph AppLayer["Application - Spring Boot"]
        Api1["API REST et securite JWT"]
        Services1["Services metier et analyses"]
        Pdf1["Generation PDF"]
        Scheduler1["Planification quotidienne"]
        FastClient1["Client FastAPI declare"]
    end
    subgraph DataLayer["Persistance"]
        Jpa1["Spring Data JPA"]
        Postgres1[("PostgreSQL")]
        H2_1[("H2 en memoire")]
        Files1[("Fichiers PDF des PV")]
    end
    subgraph ExternalLayer["Integration externe configuree"]
        FastApi1["Service FastAPI externe"]
    end

    Browser1 -->|"affiche"| Angular1
    Angular1 -->|"conserve le jeton"| Session1
    Angular1 -->|"REST et Bearer JWT"| Api1
    Api1 -->|"delegue"| Services1
    Scheduler1 -->|"declenche"| Services1
    Services1 -->|"genere des documents"| Pdf1
    Services1 -->|"accede aux donnees"| Jpa1
    Jpa1 -->|"SQL par defaut"| Postgres1
    Jpa1 -.->|"profil h2"| H2_1
    Pdf1 -->|"stocke les PV"| Files1
    FastClient1 -.->|"client HTTP non utilise"| FastApi1
```

### Technology Stack Summary

| Layer | Technology | Version | Purpose |
|---|---|---|---|
| Client | Angular, TypeScript, RxJS | Angular 21.2, TypeScript 5.9, RxJS 7.8 | Interface web, état de session et appels HTTP |
| Client | PrimeNG et PrimeIcons | 21.1, 7.0 | Composants et icônes de l'interface |
| API et métier | Java, Spring Boot Web MVC | Java 21, Spring Boot 4.2.0 | API REST, services métier et analyses |
| Sécurité | Spring Security, JJWT | Spring Boot 4.2.0, JJWT 0.12.6 | Authentification sans session serveur et contrôle des accès |
| Persistance | Spring Data JPA et Hibernate | Gérées par Spring Boot | Entités, repositories et transactions |
| Base de données | PostgreSQL, H2 | PostgreSQL 15 dans Docker Compose ; H2 gérée par Spring Boot | PostgreSQL par défaut ; H2 en mémoire pour le profil `h2` |
| Documents | OpenPDF | 1.3.39 | Génération des PV et rapports mensuels |
| Documentation API | springdoc OpenAPI | 3.2.1 | Documentation des endpoints, désactivée par le profil `prod` |
| Intégration | Spring RestClient | Gérée par Spring Boot | Client FastAPI déclaré, sans appelant identifié dans les sources principales |

### Data Storage & External Services

Les données métier sont stockées dans PostgreSQL ; le profil `h2` utilise une base en mémoire distincte. Les PDF des procès-verbaux sont enregistrés sur le système de fichiers, par défaut dans `./uploads/pv` ; les rapports mensuels sont générés en mémoire. Le jeton de connexion est conservé dans le `sessionStorage` du navigateur. Un client HTTP pour un service FastAPI externe est configuré, mais les contrôleurs et le planificateur utilisent `AnalyseService` local et aucun appelant de ce client n'a été identifié dans les sources principales. Aucun cache serveur ni courtier de messages n'a été identifié.

### Key Architectural Decisions

- L'interface Angular consomme l'API REST Spring ; en développement, le proxy transmet `/api` au backend. Le build Maven peut également embarquer les fichiers compilés de l'interface.
- Les contrôleurs délèguent aux services métier, qui utilisent des repositories Spring Data JPA et des transactions ; les droits sont contrôlés par Spring Security et les rôles.
- Les analyses et rapports mensuels sont produits localement en Java ; une tâche planifiée déclenche aussi l'analyse quotidienne.

## Component Relationships

<!-- mermaid-checked: no \n, no em-dash/en-dash, no {} in labels, subgraphs are id["label"], arrows are -->|"label"|, all subgraphs closed by end, ids unique -->
```mermaid
flowchart LR
    subgraph cPresentation["Presentation"]
        cViews["Vues Angular"]
        cAuthFront["AuthService Angular"]
        cApiFront["ApiService Angular"]
        cControllers["Controleurs REST"]
    end
    subgraph cBusiness["Logique metier"]
        cAuthBusiness["Service authentification"]
        cBusinessServices["Services projets et gestion"]
        cTimeServices["Services feuilles et facturation"]
        cAnalysis["Services analyses et alertes"]
    end
    subgraph cData["Acces aux donnees"]
        cRepositories["Repositories JPA"]
        cEntities["Entites JPA"]
    end
    subgraph cInfra["Infrastructure"]
        cSecurity["SecurityConfig et filtre JWT"]
        cScheduler["Planificateur quotidien"]
        cPdf["Generation PDF"]
        cErrors["Gestion des exceptions"]
    end

    cViews -->|"authentification"| cAuthFront
    cViews -->|"donnees"| cApiFront
    cAuthFront -->|"requete"| cApiFront
    cApiFront -->|"HTTP REST"| cControllers
    cSecurity -.->|"controle les acces"| cControllers
    cControllers -->|"delegue"| cAuthBusiness
    cControllers -->|"delegue"| cBusinessServices
    cControllers -->|"delegue"| cTimeServices
    cControllers -->|"delegue"| cAnalysis
    cScheduler -->|"declenche"| cAnalysis
    cAuthBusiness -->|"utilisateurs"| cRepositories
    cBusinessServices -->|"donnees metier"| cRepositories
    cTimeServices -->|"feuilles et paiements"| cRepositories
    cAnalysis -->|"donnees et alertes"| cRepositories
    cAnalysis -->|"donnees projets"| cBusinessServices
    cTimeServices -->|"produit des PV"| cPdf
    cAnalysis -->|"produit des rapports"| cPdf
    cRepositories -->|"gere"| cEntities
    cErrors -.->|"traite les erreurs"| cControllers
```

### Component Inventory

| Component | Layer | Type | Responsibility |
|---|---|---|---|
| Vues Angular | Présentation | Composants | Afficher les écrans, tableaux, dialogues et formulaires |
| `AuthService` Angular | Présentation | Service | Gérer l'utilisateur courant et la connexion |
| `ApiService` Angular | Présentation | Service HTTP | Appeler l'API et ajouter le jeton Bearer |
| Contrôleurs REST | Présentation | Contrôleurs Spring | Exposer authentification, administration, projets, feuilles, facturation et analyses |
| `AuthService` Java | Métier | Service | Authentifier et produire les informations de connexion |
| Services projets et gestion | Métier | Services | Gérer projets, tâches, freelances, administration et tableau de bord |
| Services feuilles et facturation | Métier | Services | Gérer feuilles de temps, PV et paiements ; produire les PV lors de la validation |
| Services analyses et alertes | Métier | Services | Calculer les analyses, gérer les alertes et préparer les rapports mensuels |
| Repositories et entités | Données | Spring Data JPA | Accéder aux données et représenter le modèle métier ; les DTO portent les échanges API |
| Sécurité | Infrastructure | Configuration et filtre | Vérifier les JWT et appliquer les règles d'accès |
| Planificateur quotidien | Infrastructure | Composant planifié | Déclencher l'analyse quotidienne locale |
| Génération PDF | Infrastructure | Services et utilitaires OpenPDF | Générer les PV et rapports mensuels |
| Gestion des exceptions | Infrastructure | Gestionnaire global | Transformer les exceptions en réponses HTTP |

Le client `FastApiClientService`, présent dans le code, n'est pas relié aux parcours ci-dessus : aucun appelant n'a été identifié dans les sources principales.
