# 05 — Scénario de démonstration (soutenance)

Déroulé pas à pas pour présenter **educa** en ~15 min. Chaque étape indique l'acteur, l'action et le point à souligner devant le jury.

> Dernière mise à jour : 2026-09-29 (répétition : parcours rejoué, 49/49).

---

## 0. Préparation (avant la soutenance)

| # | Action | Vérification |
|---|---|---|
| 0.1 | PostgreSQL local démarré (port 5432), bases `educa` et `educa_test` présentes | `psql -l` |
| 0.2 | `.env` présent à la racine avec `POSTGRES_PASSWORD` renseigné | `cat .env` |
| 0.3 | Backend lancé : `cd backend && ./mvnw spring-boot:run` | log « Started BackendApplication », Flyway `V1`→`V11`, API sur `:8081` |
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
| Apprenant certifié | `diplome@educa.dev` | « Sara Diplômée » a déjà terminé « Git et GitHub : travailler en équipe sur du code » — certificat prêt sans rien dérouler |

**Cours seedés** : Seize cours publiés et payants sont seedés, chacun avec une photo de couverture, 3 chapitres, 6 leçons, un contrôle par chapitre, un examen final et des avis : Python : apprendre à programmer par la pratique (39,99 €, en promotion à 13,99 €) ; Développement web : HTML, CSS et JavaScript (39,99 €, en promotion à 14,99 €) ; Intelligence artificielle : comprendre et utiliser l'IA générative (34,99 €, en promotion à 15,99 €) ; Design UI/UX : concevoir une interface de A à Z (39,99 €, en promotion à 16,99 €) ; SQL et analyse de données : de la requête au tableau de bord (34,99 €, en promotion à 17,99 €) ; Marketing digital : trouver ses premiers clients (34,99 €, en promotion à 14,99 €) ; Photographie : maîtriser son appareil et la lumière (24,99 €) ; Gestion de projet agile : Scrum et Kanban (39,99 €, en promotion à 19,99 €) ; Anglais professionnel : réunions, e-mails et présentations (29,99 €) ; Excel : tableaux, formules et graphiques pour le travail (29,99 €, en promotion à 12,99 €) ; Cybersécurité : protéger ses comptes et ses données (19,99 €) ; Git et GitHub : travailler en équipe sur du code (24,99 €) ; Réseaux informatiques : comprendre et dépanner (34,99 €, en promotion à 17,99 €) ; Espagnol débutant : se débrouiller en voyage (24,99 €) ; Budget personnel : reprendre le contrôle de son argent (19,99 €) ; Prise de parole en public : convaincre avec assurance (29,99 €, en promotion à 14,99 €). Textes : `backend/src/main/resources/demo/courses.json` ; photos Unsplash : `demo/covers/` (crédits dans `CREDITS.md`).

**Paiement en démo** : les cours étant payants, lancer avant la démo (clé `sk_test_…` et `STRIPE_ENABLED=true` dans `.env`) : `stripe listen --api-key <sk_test_…> --events checkout.session.completed --forward-to localhost:8081/api/v1/payments/webhooks/stripe` — le secret `whsec_…` affiché doit être celui de `STRIPE_WEBHOOK_SECRET`. Sans ce relais, le paiement aboutit côté Stripe mais le cours n'est jamais débloqué. (`--events` est obligatoire depuis Stripe CLI 1.51.) Si un paiement est resté « en attente » faute de relais : `stripe events resend <evt_…>` renvoie sa confirmation — la page du cours propose alors « S'inscrire » au lieu de faire repayer.

---

## 1. Introduction (1 min — sans écran ou sur le README)

- **Sujet** : plateforme e-learning, 3 rôles, parcours certifiant.
- **Différenciateurs** : interface multilingue FR/EN/DE/NL, chatbot pédagogique borné au cours (API Claude).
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
| 3.4 | Apprenant | Lire les contenus, cliquer « Marquer comme terminé » sur chacun | Barre de progression = contenus vus / total |
| 3.5 | Apprenant | Passer le **contrôle** du chapitre 1 | Correction automatique ; question juste = ensemble des options cochées == bonnes réponses ; score = points obtenus / total |
| 3.6 | Apprenant | Revenir à la page cours → progression **100 %** | Examen final déverrouillé seulement quand : 100 % des contenus vus **ET** tous les contrôles tentés |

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

## 6. Volet chatbot pédagogique (1,5 min)

| # | Action | À souligner |
|---|---|---|
| 6.1 | Sur la page d'un cours **où l'apprenant est inscrit** : widget « Assistant du cours » | Visible seulement si inscrit (ou propriétaire / ADMIN) — sinon `403` |
| 6.2 | Poser une question dans le périmètre du cours | Contexte borné : titre + description + chapitres + contenus TEXT tronqués (`max-context-chars`) ; system prompt « répondre uniquement dans le périmètre du cours » |
| 6.3 | Expliquer le repli | Sans clé Anthropic réelle → réponse `{degraded:true}` propre, **jamais** d'erreur 500. Isolation derrière l'interface `AiAssistant` (`ClaudeAiAssistant` / `DisabledAiAssistant` selon la config) |

> Si une vraie `ANTHROPIC_API_KEY` est disponible le jour J : la mettre dans `.env`, redémarrer le backend, aucune autre modification.

---

## 7. Sécurité & qualité (1 min — parler, montrer si demandé)

- **Auth** : JWT access + refresh **opaque haché SHA-256**, rotation à chaque `/refresh`, révocation au `/logout`. BCrypt pour les mots de passe.
- **RBAC** : `@PreAuthorize("hasAnyRole('INSTRUCTOR','ADMIN')")` sur les mutations **+** contrôle objet « propriétaire ou ADMIN » dans le service. Revue endpoint par endpoint (Phase 5) sans faille.
- **Uploads** : taille bornée (`413`), liste blanche MIME (`415`), téléchargement en `attachment` par défaut + `X-Content-Type-Options: nosniff`.
- **Erreurs** : `GlobalExceptionHandler` homogène (`400/401/403/404/409/413/415/500`).
- **Intégrité** : un cours qui a des inscrits ne peut pas être supprimé (`409`) — la suppression effacerait en cascade leurs certificats et factures ; le formateur le dépublie.
- **Tests** : backend **69** (`./mvnw test`), frontend **22** (`npm run test:ci`), parcours bout-en-bout **49/49** (`node scripts/e2e-mvp.mjs`). `/security-review` → **0 finding**.
- **Migrations** : Flyway append-only (`V1` → `V11`).

---

## 8. Conclusion (30 s)

- Périmètre MVP (« Must have ») **complet et démontré de bout en bout**.
- **Déploiement Docker** (3 conteneurs : `db`/`backend`/`frontend`, reverse-proxy nginx) écrit et **vérifié** (`docker compose build` + `up`, 2026-09-14) — voir `docs/07-deploiement.md`.
- Extensions déjà réalisées au-delà du MVP : module admin, traductions du contenu des cours, achat de cours (Stripe / Orange Money) + factures PDF, Swagger UI.
- Extensions identifiées et cadrées : persistance de l'historique de chat, génération de quiz par IA, recommandations, déploiement cloud (VM/PaaS/base managée).
- Renvoyer vers `docs/01`→`04` pour l'analyse, la conception et le journal de bord.

---

## Annexe — Plan B si un serveur ne démarre pas

| Problème | Action |
|---|---|
| Backend ne démarre pas (PostgreSQL) | Vérifier le service PostgreSQL + `POSTGRES_PASSWORD` dans `.env` ; `flyway:clean` puis redémarrer |
| Port 8081 occupé | Adapter `SERVER_PORT` dans `.env` + `core/api.ts` côté frontend |
| Frontend ne compile pas | `npm ci` dans `frontend/` ; vérifier Node ≥ 24.12 et Angular CLI 19.2 |
| Chatbot muet | Comportement attendu sans clé réelle : montrer la réponse `degraded` et expliquer l'architecture de repli |
| Démo « à froid » | Lancer `node scripts/e2e-mvp.mjs` (backend up) → 49 contrôles verts qui rejouent tout le parcours ; ou montrer `QuizFlowTest` (parcours complet contrôle → examen → certificat → vérification) |
| PostgreSQL local capricieux / poste de secours | Basculer sur Docker (voir 0.7) : `WEB_PORT=8090 BACKEND_PROFILE=dev docker compose --env-file .env.docker.example up -d --build` démarre `db`+`backend`+`frontend` sans dépendre de l'install PostgreSQL locale ; appli sur `http://localhost:8090` (le 8080 est pris par `mysqld` local) |
