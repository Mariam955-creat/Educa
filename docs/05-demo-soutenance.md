# 05 — Scénario de démonstration (soutenance)

Déroulé pas à pas pour présenter **educa** en ~15 min. Chaque étape indique l'acteur, l'action et le point à souligner devant le jury.

> Dernière mise à jour : 2026-12-15 (ajout du panier et de l'assistant pédagogique, retrait d'Orange Money).

---

## 0. Préparation (avant la soutenance)

| # | Action | Vérification |
|---|---|---|
| 0.1 | PostgreSQL local démarré (port 5432), bases `educa` et `educa_test` présentes | `psql -l` |
| 0.2 | `.env` présent à la racine avec `POSTGRES_PASSWORD` renseigné | `cat .env` |
| 0.3 | Backend lancé : `cd backend && ./mvnw spring-boot:run` | log « Started BackendApplication », Flyway `V1`→`V32`, API sur `:8081` |
| 0.4 | Frontend lancé : `cd frontend && npm start` | `http://localhost:4200` s'ouvre |
| 0.5 | (Optionnel) Base propre : rejouer le seed en repartant d'une base vide (`flyway:clean` dev puis redémarrage backend) | comptes + 16 cours de démo avec photos recréés |
| 0.6 | Onglets navigateur prêts : 1 fenêtre normale (formateur) + 1 fenêtre privée (apprenant) pour éviter les collisions de session | — |
| 0.7 | *(Alternative)* Lancer toute la stack en un seul bloc via Docker au lieu de 0.3+0.4, **sans toucher au `.env` local** : `WEB_PORT=8090 BACKEND_PROFILE=dev docker compose --env-file .env.docker.example up -d --build` | Appli sur `http://localhost:8090` (frontend + reverse-proxy `/api`) ; `docker compose logs -f backend` → « Started BackendApplication » ; **build + démarrage vérifiés le 2026-09-14** |

**Docker (repli tout-en-un)** : si PostgreSQL local ou les serveurs `mvnw`/`npm` posent problème le jour J, toute la stack (`db` + `backend` + `frontend`) démarre en une commande avec Docker — voir `docs/07-deploiement.md`. Deux précisions propres à **ce poste** :
- **⚠️ port 8080 déjà pris par `mysqld` local** → utiliser `WEB_PORT=8090` (ou tout autre port libre), pas le défaut 8080.
- **⚠️ ne pas faire `cp .env.docker.example .env`** en pleine démo : ça écraserait le `.env` local (utilisé par `mvnw`/`npm`) — préférer `--env-file .env.docker.example` (option ci-dessus), qui laisse le `.env` local intact.
- Nécessite Docker Desktop **lancé** (pas seulement installé) ; sur ce poste, la virtualisation est bien active malgré un faux négatif observé en PowerShell (`VirtualizationFirmwareEnabled` reste à `False` même quand tout fonctionne, car l'hyperviseur Windows/WSL2 tourne déjà).

**Comptes de démo** (mot de passe commun `password123`) :

| Rôle | Email | Usage en démo |
|---|---|---|
| Administrateur | `admin@educa.dev` | espace admin |
| Formateur | `formateur@educa.dev` | crée/publie les cours, consulte les résultats |
| Apprenant | compte **neuf** créé via « Inscription » (les comptes seedés sur une base existante peuvent déjà être inscrits) | déroule le parcours en direct (achat → inscription → certificat) |
| Gestionnaire d'école | `ecole@educa.dev` | « Aïssatou Ndiaye », Collège Lumière de Dakar : tableau de bord, élèves, licence |
| Élève d'école | identifiant `LUMIERE-001` | « Fatou Sow », 3e : cours de son niveau, déjà inscrite à Python et Cybersécurité (`LUMIERE-004` doit encore changer son mot de passe provisoire) |
| Apprenant certifié | `diplome@educa.dev` | « Sara Diplômée » a déjà terminé « Git et GitHub : travailler en équipe sur du code » — certificat prêt sans rien dérouler |

**Cours seedés** : Seize cours publiés et payants sont seedés, chacun avec une photo de couverture, 3 chapitres, 6 leçons, un contrôle par chapitre, un examen final et des avis : Python : apprendre à programmer par la pratique (39,99 €, en promotion à 9,99 €) ; Développement web : HTML, CSS et JavaScript (39,99 €, en promotion à 9,99 €) ; Intelligence artificielle : comprendre et utiliser l'IA générative (34,99 €, en promotion à 8,99 €) ; Design UI/UX : concevoir une interface de A à Z (39,99 €, en promotion à 9,99 €) ; SQL et analyse de données : de la requête au tableau de bord (34,99 €, en promotion à 8,99 €) ; Marketing digital : trouver ses premiers clients (34,99 €, en promotion à 8,99 €) ; Photographie : maîtriser son appareil et la lumière (24,99 €) ; Gestion de projet agile : Scrum et Kanban (39,99 €, en promotion à 9,99 €) ; Anglais professionnel : réunions, e-mails et présentations (29,99 €) ; Excel : tableaux, formules et graphiques pour le travail (29,99 €, en promotion à 7,99 €) ; Cybersécurité : protéger ses comptes et ses données (19,99 €) ; Git et GitHub : travailler en équipe sur du code (24,99 €) ; Réseaux informatiques : comprendre et dépanner (34,99 €, en promotion à 8,99 €) ; Espagnol débutant : se débrouiller en voyage (24,99 €) ; Budget personnel : reprendre le contrôle de son argent (19,99 €) ; Prise de parole en public : convaincre avec assurance (29,99 €, en promotion à 7,99 €). Textes : `backend/src/main/resources/demo/courses.json` ; photos Unsplash : `demo/covers/` (crédits dans `CREDITS.md`).

**Paiement en démo** : les cours étant payants, lancer avant la démo (clé `sk_test_…` et `STRIPE_ENABLED=true` dans `.env`) : `stripe listen --api-key <sk_test_…> --events checkout.session.completed --forward-to localhost:8081/api/v1/payments/webhooks/stripe` — le secret `whsec_…` affiché doit être celui de `STRIPE_WEBHOOK_SECRET`. Sans ce relais, le paiement aboutit côté Stripe mais le cours n'est jamais débloqué. (`--events` est obligatoire depuis Stripe CLI 1.51.) Si un paiement est resté « en attente » faute de relais : `stripe events resend <evt_…>` renvoie sa confirmation — la page du cours propose alors « S'inscrire » au lieu de faire repayer.

---

## 1. Introduction (1 min — sans écran ou sur le README)

- **Sujet** : plateforme e-learning, 3 rôles, parcours certifiant.
- **Différenciateurs** : interface multilingue FR/EN/DE/NL, assistant pédagogique propulsé par l'IA (API Claude), général ou limité à un cours.
- **Stack** : Angular 19 + Spring Boot 4 (Java 25) + PostgreSQL, architecture *package-by-feature*, sécurité JWT/RBAC.
- Annoncer le plan de la démo : côté formateur → côté apprenant → certification → volets multilingue & IA → sécurité.

---

## 2. Côté formateur — créer et publier une formation (3 min)

| # | Acteur | Action | À souligner |
|---|---|---|---|
| 2.1 | Formateur | Se connecter (`formateur@educa.dev`) → espace formateur (`/instructor`) | Navigation filtrée par rôle (`roleGuard`) : l'apprenant ne voit pas ce menu |
| 2.2 | Formateur | « Nouveau cours » : titre *« Découverte du Web »*, langue FR, description courte → créer | `slug` généré automatiquement et unique ; poids contrôles/examen 40/60 imposés |
| 2.3 | Formateur | Ajouter un chapitre *« HTML de base »* (position 1) | Position unique par cours |
| 2.4 | Formateur | Ajouter 2 contenus : un `TEXT` (rédigé) et un `DOCUMENT` (upload d'un petit PDF) | Upload multipart ; taille bornée + liste blanche MIME (un `.html` serait refusé en `415`) |
| 2.5 | Formateur | Ajouter un **contrôle** au chapitre : 2 questions (choix unique + vrai/faux), marquer les bonnes réponses | Validation : ≥ 2 options, ≥ 1 correcte, `TRUE_FALSE` = 2 options |
| 2.6 | Formateur | Ajouter l'**examen final** du cours : 2 questions, `max_attempts` = 3 | 1 seul examen final par cours (contrainte base) |
| 2.7 | Formateur | **Publier** le cours | Tant que non publié : invisible au catalogue, inscription impossible |

> Repli si le temps manque : utiliser directement le cours seedé « Python : apprendre à programmer par la pratique » (déjà chapitres + contrôle + examen).

---

## 3. Côté apprenant — s'inscrire, apprendre, progresser (3 min)

| # | Acteur | Action | À souligner |
|---|---|---|---|
| 3.1 | Apprenant (fenêtre privée) | Créer un compte **neuf** (« Inscription ») → **Catalogue** | Seuls les cours publiés apparaissent ; recherche avec debounce |
| 3.2 | Apprenant | Ouvrir « Python : apprendre à programmer par la pratique » → contenus **masqués** | Détail public mais corps des contenus caché tant que non inscrit |
| 3.3 | Apprenant | **Acheter** le cours (bouton Stripe, carte de test `4242 4242 4242 4242`, `12/34`, CVC `123`) → retour sur la page, inscription automatique → les contenus apparaissent | Inscription refusée (`402`) tant que le paiement n'est pas confirmé par le webhook Stripe signé ; facture PDF dans « Mes achats » ; unicité de l'inscription (une 2ᵉ tentative → 409) |
| 3.4 | Apprenant | « Commencer le cours » → lecteur : lire chaque leçon, « Terminer et continuer » | Barre de progression = leçons lues / total ; une leçon n'affiche que les supports remplis (vidéo, texte, photo, document, exercice) |
| 3.4 bis | Apprenant | Cours **Git** ou **Python** : leçon 1.1 → photo avec légende ; leçon avec **exercice** → « Voir la correction » ; « Terminer et passer au test » → **test de la leçon** | Supports au choix du formateur ; exercices non notés ; le test de leçon compte dans les 40 % et doit être validé pour ouvrir l'examen |
| 3.5 | Apprenant | Passer le **contrôle** du chapitre 1 | Correction automatique ; question juste = ensemble des options cochées == bonnes réponses ; score = points obtenus / total |
| 3.3 bis | Apprenant | *(Variante)* Ajouter deux cours au **panier** depuis leurs cartes (icône de l'en-tête) → « Panier » → payer en une seule fois | Une seule redirection Stripe, puis un paiement, une facture et une inscription par cours ; prix relus côté serveur (le panier du navigateur ne garde que les identifiants) ; un cours déjà acheté → `409` |
| 3.6 | Apprenant | Revenir à la page cours → progression **100 %** | Examen final déverrouillé seulement quand : toutes les leçons lues **ET** tous les tests de leçon et contrôles validés (réussis, ou toutes leurs tentatives utilisées) |

---

## 4. Certification (2 min)

> **Raccourci si le temps manque** : se connecter en `diplome@educa.dev` (« Sara Diplômée ») → « Mes certificats » : le certificat de « Git et GitHub : travailler en équipe sur du code » est déjà là. Passer directement à 4.4 (télécharger le PDF) et 4.5 (vérification publique).

| # | Acteur | Action | À souligner |
|---|---|---|---|
| 4.1 | Apprenant | Passer l'**examen final** | Tentatives limitées (`max_attempts`) ; meilleure tentative retenue |
| 4.2 | Apprenant | Écran résultat : moyenne des contrôles, score examen, **note finale pondérée 40/60** | Contrôle non tenté = 0 ; si aucun contrôle → note = examen |
| 4.3 | Apprenant | Note ≥ seuil (défaut 70 %) → **certificat généré** automatiquement | `enrollment` passe à `COMPLETED` ; n° de série `EDUCA-AAAA-000001` |
| 4.4 | Apprenant | « Mes certificats » → **télécharger le PDF** | Rendu HTML → PDF (openhtmltopdf), A4 paysage, note + composantes |
| 4.5 | N'importe qui | Ouvrir la page publique `/verify/<code>` (sans être connecté) | Vérification publique par `verification_code` : nom, cours, note, date |
| 4.6 | Formateur | Espace formateur → « Résultats » du cours | Tableau par apprenant : moyenne contrôles / examen / note finale / certifié |

---

## 5. Volet multilingue (1,5 min)

| # | Action | À souligner |
|---|---|---|
| 5.1 | Sélecteur de langue (barre) : FR → EN | Libellés de navigation mis à jour **sans rechargement** |
| 5.2 | EN → NL | Interface en néerlandais ; montants et dates au format néerlandais (`€ 29,99`) |
| 5.3 | Recharger la page (F5) | Langue conservée → persistance `localStorage` |
| 5.4 | Se déconnecter / reconnecter | Langue conservée → persistance serveur (`PATCH /auth/me`, `preferredLanguage`) |

---

## 6. Assistant pédagogique propulsé par l'IA (2 min)

| # | Action | À souligner |
|---|---|---|
| 6.1 | Apprenant connecté : bouton flottant de l'assistant (en bas à droite) ou lien « Assistant IA » → page `/assistant` | Conversation générale, ouverte à tout compte connecté. Pas de bouton pendant un quiz ni dans les espaces formateur et administration |
| 6.2 | Cliquer une question toute prête (ex. demander un cours à suivre) | Le modèle reçoit le catalogue publié, le fonctionnement d'Omnia et l'avancement de l'apprenant, **sans son nom ni son email** ; il ne recommande que des cours du catalogue, avec un lien vers leur page |
| 6.3 | Ouvrir un cours **où l'apprenant est inscrit** : l'assistant y est limité au contenu du cours | Accès réservé aux inscrits (ou propriétaire / ADMIN), sinon `403` ; contexte borné (titre, chapitres, contenus texte tronqués à `max-context-chars`) |
| 6.4 | Demander la réponse d'une question du contrôle | L'assistant explique et propose des exercices, mais **ne donne pas** les réponses des contrôles et de l'examen |
| 6.5 | Recharger la page | Historique conservé en base (`chat_messages`) ; contexte du modèle reconstruit côté serveur ; la conversation peut être effacée |
| 6.6 | Expliquer le repli | Sans clé Anthropic réelle → message « assistant indisponible », **jamais** de fausse réponse ni d'erreur 500. Isolation derrière l'interface `AiAssistant` (`ClaudeAiAssistant` / `DisabledAiAssistant` selon la config) |
| 6.7 | *(Formateur, si le temps le permet)* Éditeur de quiz → suggestion de questions par l'IA | Questions générées à partir du chapitre, à relire avant enregistrement (rien n'est enregistré automatiquement) ; `503` sans clé |

> Si une vraie `ANTHROPIC_API_KEY` est disponible le jour J : la mettre dans `.env`, redémarrer le backend, aucune autre modification. **À répéter avant la soutenance** : la qualité des réponses du vrai modèle n'a jamais été vérifiée faute de clé.

---

## 7. Licences école — le contexte africain (2 min)

Idée : beaucoup d'élèves n'ont pas les moyens d'acheter des cours ; **l'école achète une licence** et inscrit ses
élèves, qui se connectent avec leur identifiant école et accèdent aux cours de leur niveau.

| # | Action | Ce qu'on montre |
|---|---|---|
| 7.1 | En visiteur, lien « Écoles » de l'en-tête (`/for-schools`) | Formules : essai gratuit 20 places / 30 jours, Classe 50 places 149 €, Établissement 200 places 449 €, Campus 1 000 places 1 490 € (paiement Stripe) |
| 7.2 | Se connecter avec `ecole@educa.dev` → « Mon école » | Licence en cours, places utilisées, **tableau de bord** : élèves, inscriptions, progression moyenne, par niveau et par cours |
| 7.3 | « Gérer les élèves » | Liste avec identifiants `LUMIERE-…`, colonne « Suivi » dépliable (cours, progression) ; ajouter un élève → mot de passe provisoire affiché une fois ; fiches PDF d'identifiants ; import CSV |
| 7.4 | Fenêtre privée : se connecter avec `LUMIERE-001` / `password123` | Arrivée sur « Mes cours d'école » : cours de la 3e, « Inclus dans ta licence », pas de prix ni de panier |
| 7.5 | Ouvrir un cours hors licence (ex. Git) | « Non inclus dans la licence de ton école » — l'achat est refusé aussi côté API (`403`) |
| 7.6 | (Option) `LUMIERE-004` / `password123` | Changement du mot de passe provisoire imposé (interface **et** API) |
| 7.7 | Se connecter avec `formateur@educa.dev` → « Mes ventes » | Lignes « licence école » : 50 % du prix de la licence partagés au prorata des inscriptions |

À dire : l'admin confirme les cours ouverts aux écoles ; si la licence expire ou que l'école est suspendue, les
cours se verrouillent mais la progression et les certificats restent acquis.

---

## 7 bis. Témoignages (1,5 min)

Idée : des avis **sur Omnia elle-même**, écrits par de vrais utilisateurs (le serveur vérifie qu'ils ont utilisé la
plateforme) et relus par l'admin avant publication.

| # | Action | Ce qu'on montre |
|---|---|---|
| 7b.1 | En visiteur, bas de l'accueil | « Ils nous font confiance » : 3 témoignages mis en avant (apprenante, formateur, école), note moyenne 4,8/5, lien « Voir tous les témoignages » |
| 7b.2 | Page `/testimonials` | Filtre Tous / Apprenants / Formateurs / Écoles ; le témoignage en anglais passe après les français (langue de l'interface d'abord) ; changer la langue en EN → il passe devant |
| 7b.3 | Se connecter avec `apprenant@educa.dev` → « Mon compte » → « Mon témoignage » | Pas encore éligible : la page explique pourquoi (aucun cours terminé) |
| 7b.4 | Se connecter avec `lucas@educa.dev` → « Mon témoignage » | Témoignage publié ; le modifier → « En attente de relecture », il disparaît du public |
| 7b.5 | Se connecter avec `admin@educa.dev` → « Témoignages » (pastille) | File « À relire » (dont celui de Mehdi) ; publier, ou refuser avec un motif (l'auteur reçoit notification + email) ; mettre en avant et choisir l'ordre |
| 7b.6 | (Option) « Enseigner sur Omnia » et « Écoles » | Témoignages de formateurs dans le panneau d'inscription, d'écoles sur la page Écoles |

À dire : un compte élève d'école ne peut pas témoigner ; un nouvel utilisateur est invité une seule fois, à son
premier certificat, premier cours publié ou première licence.

---

## 8. Sécurité & qualité (1 min — parler, montrer si demandé)

- **Auth** : JWT access + refresh **opaque haché SHA-256**, rotation à chaque `/refresh`, révocation au `/logout`. BCrypt pour les mots de passe.
- **RBAC** : `@PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")` sur les mutations **+** contrôle objet « propriétaire ou ADMIN » dans le service. Revue endpoint par endpoint (Phase 5) sans faille.
- **Uploads** : taille bornée (`413`), liste blanche MIME (`415`), téléchargement en `attachment` par défaut + `X-Content-Type-Options: nosniff`.
- **Erreurs** : `GlobalExceptionHandler` homogène (`400/401/403/404/409/413/415/500`).
- **Intégrité** : un cours qui a des inscrits ne peut pas être supprimé (`409`) — la suppression effacerait en cascade leurs certificats et factures ; le formateur le dépublie.
- **Tests** : backend **173** (`./mvnw test`), frontend **37** (`npm run test:ci`), parcours bout-en-bout **66/66** (`node scripts/e2e-mvp.mjs`). `/security-review` → **0 finding**.
- **Migrations** : Flyway append-only (`V1` → `V32`).

---

## 9. Conclusion (30 s)

- Périmètre MVP (« Must have ») **complet et démontré de bout en bout**.
- **Déploiement Docker** (3 conteneurs : `db`/`backend`/`frontend`, reverse-proxy nginx) écrit et **vérifié** (`docker compose build` + `up`, 2026-09-14) — voir `docs/07-deploiement.md`.
- Extensions déjà réalisées au-delà du MVP : module admin, validation des cours, traductions du contenu des cours, achat de cours et panier (Stripe) + factures PDF, abonnement mensuel, notes et avis, notifications et emails, assistant pédagogique général avec historique, suggestion de questions de quiz par IA, Swagger UI.
- Extensions identifiées : recommandations personnalisées, déploiement cloud (VM/PaaS/base managée).
- Renvoyer vers `docs/01`→`04` pour l'analyse, la conception et le journal de bord.

---

## Annexe — Plan B si un serveur ne démarre pas

| Problème | Action |
|---|---|
| Backend ne démarre pas (PostgreSQL) | Vérifier le service PostgreSQL + `POSTGRES_PASSWORD` dans `.env` ; `flyway:clean` puis redémarrer |
| Port 8081 occupé | Adapter `SERVER_PORT` dans `.env` + `core/api.ts` côté frontend |
| Frontend ne compile pas | `npm ci` dans `frontend/` ; vérifier Node ≥ 24.12 et Angular CLI 19.2 |
| Assistant muet | Comportement attendu sans clé réelle : montrer le message d'indisponibilité et expliquer l'architecture de repli |
| Démo « à froid » | Lancer `node scripts/e2e-mvp.mjs` (backend up) → 56 contrôles verts qui rejouent tout le parcours ; ou montrer `QuizFlowTest` (parcours complet contrôle → examen → certificat → vérification) |
| PostgreSQL local capricieux / poste de secours | Basculer sur Docker (voir 0.7) : `WEB_PORT=8090 BACKEND_PROFILE=dev docker compose --env-file .env.docker.example up -d --build` démarre `db`+`backend`+`frontend` sans dépendre de l'install PostgreSQL locale ; appli sur `http://localhost:8090` (le 8080 est pris par `mysqld` local) |
