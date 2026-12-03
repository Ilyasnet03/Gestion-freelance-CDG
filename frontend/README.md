# Frontend Angular

Le frontend utilise Angular standalone et PrimeNG (thème Aura adapté aux couleurs CDG). Les appels `/api`
sont envoyés au backend Spring Boot sur `http://localhost:8080`.

## Développement

1. Démarrer PostgreSQL, puis construire et lancer les services depuis la racine du projet :

```powershell
cd backend
.\mvnw.cmd package
cd ..
.\scripts\run-microservices.ps1
```

Le script charge les variables du fichier `.env` et utilise PostgreSQL par défaut.
Les bases `freelances_identity`, `freelances_core` et `freelances_analyse` doivent
exister ; le script d'initialisation Docker ne les crée automatiquement que lors
de la création du volume PostgreSQL. Un ancien volume et ses données ne sont
pas migrés automatiquement.

Pour une démonstration temporaire uniquement, utiliser
`.\scripts\run-microservices.ps1 -Profile h2` : les données H2 sont perdues
à l'arrêt et ne contiennent pas les données PostgreSQL.

2. Depuis ce dossier, installer les dépendances puis démarrer Angular :

```powershell
npm ci
npm start
```

Ouvrir ensuite `http://localhost:4200`.

À chaque connexion, l'application ouvre la première entrée du menu accessible
au compte : « Vue d'ensemble » pour les administrateurs et chefs de projet,
ou « Mes missions » pour les freelances.

## Ordre des tableaux

Par défaut, les tableaux sont triés du plus récent au plus ancien selon leur
date métier : début du projet ou de la tâche, semaine de la feuille ou du PV,
date de paiement, date d'alerte ou date de saisie pour les lignes d'une feuille.
Les lignes sans date valide figurent à la fin, dans leur ordre d'origine.
Les tableaux sans date disponible conservent l'ordre renvoyé par l'API.
La date de paiement est absente tant que le paiement est en attente.

Les tableaux volumineux affichent dix lignes par page et utilisent la
pagination côté serveur : projets, freelances, missions, feuilles de temps,
paiements, PV, alertes et utilisateurs. La première page apparaît dès sa
réponse, sans attendre le chargement de toutes les lignes ; la page suivante
est préchargée en arrière-plan puis mise en cache pour accélérer la navigation.
Les projets sont triés par date de début puis identifiant décroissants. Les
autres tableaux conservent leur tri métier existant.

## Facturation

Les procès-verbaux de réception et les paiements disposent chacun d'une entrée
distincte dans le menu. Les administrateurs et chefs de projet peuvent télécharger
les PV et suivre les paiements depuis leurs pages respectives.

## Tableau de bord administrateur

Les graphiques comparent l'avancement réel à l'avancement attendu et présentent
les budgets consommés. Les heures affichées proviennent des feuilles validées,
regroupées par semaine de saisie sur les huit dernières semaines, semaine
courante comprise. Le bouton « Actualiser » recharge ces données.

## Saisie du temps

Les feuilles affichent leur date de création. Pour les feuilles antérieures à
cette fonctionnalité, la date de début de semaine est affichée comme estimation ;
la date réelle n'est pas connue.

Un projet planifié dont l'avancement global affiché dépasse 0 % passe
automatiquement « En cours ». Les projets suspendus ou terminés conservent leur statut.

L'administrateur peut définir pour chaque freelance un seuil d'alerte entre
0,01 et 10 h/j (8 h par défaut, y compris pour les profils existants). Lors
d'une saisie, le total de toutes les tâches de la journée déclenche un
avertissement au-delà du seuil et est refusé au-delà de 10 h. Les données
historiques ne sont pas modifiées.

Chaque projet indique ses heures prévues et son nombre de tâches prévues. À la
création d'une tâche, son quota proposé correspond aux heures du projet divisées
par ce nombre, arrondi à 0,01 h ; il peut être modifié. Les projets existants
doivent être configurés pour bénéficier de cette proposition. Pour les anciennes
tâches, la charge existante en jours est convertie à raison de 8 h par jour ;
une charge nulle doit être corrigée avant toute nouvelle saisie.

Toutes les heures saisies pour une tâche comptent dans son quota, quel que soit
le statut de la feuille (y compris brouillon et rejetée). Une tâche au quota
n'est plus proposée pour une nouvelle saisie et tout dépassement est refusé.
La suppression d'une ligne libère les heures correspondantes.

L'ancien générateur DEMO cible le schéma monolithique PostgreSQL et ne remplit
pas les trois bases des microservices. Il calcule les charges et l'avancement à partir des heures
validées, puis ajuste les budgets aux montants des PV pour que les trois indicateurs soient cohérents.
Il ne crée pas de journées dépassant 10 h. Ses exemples d'analyse vérifient les
alertes de budget, de retard et de validation.

## Build intégré à Spring Boot

Le backend utilise Spring Boot 4 et nécessite un JDK 21 (configuré dans
`JAVA_HOME`).

```powershell
npm run build
cd ..\backend
.\mvnw.cmd package
```

Le build Angular est copié dans les ressources du JAR de la gateway. Les routes
API `/api/**` restent celles du backend existant.
