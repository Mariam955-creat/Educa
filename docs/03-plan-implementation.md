# 03 — Plan d'implémentation (tableau de bord)

Projet **educa**. Checklist vivante — mise à jour à la fin de chaque phase / session.
Légende statut : `à faire` · `en cours` · `fait` · `bloqué`.
Dernière mise à jour : 2026-09-08.

> **Règle MVP** : le périmètre « Must have » (Phases 0 → 3, + i18n interface & chatbot en Phase 4) est prioritaire sur tout le reste. Les tâches *Should / Could have* sont marquées `(S)` / `(C)`.

---

## Phase 0 — Cadrage  ·  statut : `en cours`

| # | Tâche | Fichiers / modules | Statut | MàJ |
|---|---|---|---|---|
| 0.1 | Rédiger `docs/01-analyse.md` | `docs/01-analyse.md` | fait | 2026-09-08 |
| 0.2 | Rédiger `docs/02-conception.md` (archi, MCD, schéma, API, sécurité, i18n, IA, choix, wireframes) | `docs/02-conception.md` | fait | 2026-09-08 |
| 0.3 | Créer `docs/03-plan-implementation.md` (ce fichier) | `docs/03-plan-implementation.md` | fait | 2026-09-08 |
| 0.4 | Créer `docs/04-journal-avancement.md` | `docs/04-journal-avancement.md` | fait | 2026-09-08 |
| 0.5 | Créer `CLAUDE.md` | `CLAUDE.md` | fait | 2026-09-08 |
| 0.6 | Créer `README.md` | `README.md` | fait | 2026-09-08 |
| 0.7 | **Validation humaine du MCD et de la matrice RBAC** | `docs/02-conception.md` | à faire | — |
| 0.8 | Initialiser git + connecter le remote GitHub + `user.*` en `--local` (commits au nom de l'autrice, sans trailer) | repo | fait | 2026-09-08 |
| 0.9 | Créer `.gitignore` (racine : secrets, Maven, Angular, IDE) | `.gitignore` | fait | 2026-09-08 |
| 0.10 | Installer PostgreSQL en local + pgAdmin ; créer les bases `educa` et `educa_test` | pgAdmin | fait | 2026-09-08 |
| 0.11 | Créer `.env.example` (PostgreSQL, JWT, clé API Claude, chemin `storage`) | `.env.example` | fait | 2026-09-08 |
| 0.12 | Config format : `.editorconfig` + `.gitattributes` (LF). ESLint/Prettier frontend = à l'init Angular (tâche 1.11) | `.editorconfig`, `.gitattributes` | fait | 2026-09-08 |
| 0.13 | Premier commit + push vers `origin/main` (au nom de mariam Balde, sans trailer) | repo | fait | 2026-09-08 |

> `docker-compose.yml` : différé en Phase 0, **ajouté et vérifié en Phase 6.6** comme stack de déploiement (voir `docs/07-deploiement.md`). En dev, PostgreSQL reste local par choix, pas de Docker au quotidien.

**Livrable Phase 0** : documentation validée + PostgreSQL local opérationnel + repo poussé sur GitHub (git, `.gitignore`, `.gitattributes`, `.editorconfig`, `.env.example`) — sans fonctionnalité métier. **Reste : relecture humaine du MCD + matrice RBAC.**

---

## Phase 1 — Socle technique  ·  statut : `terminée` (2026-09-15)

| # | Tâche | Fichiers / modules | Statut | MàJ |
|---|---|---|---|---|
| 1.0 | Squelette *package-by-feature* : `common/error`, `config`, `security`, `user` + `package-info.java` pour `course`/`enrollment`/`quiz`/`certificate`/`storage`/`ai`. Patron figé : **Lombok** sur les entités, **MapStruct** pour les mappers (`annotationProcessorPaths`), DTO en `record` | `com.educa.backend.*` | fait | 2026-09-08 |
| 1.1 | Dépendances Maven : web, validation, data-jpa, **spring-boot-flyway** + flyway-core (+`flyway-database-postgresql`), postgresql, security, jjwt 0.12.6, Lombok, MapStruct 1.6.3 (+ `annotationProcessorPaths`), **spring-boot-starter-webmvc-test** (tests), **springdoc-openapi-starter-webmvc-ui 3.1.1** (Swagger, tâche 1.10) | `backend/pom.xml` | fait | 2026-09-08 |
| 1.2 | `application.yml` (+ `-dev` / `-test`), `spring.config.import` du `.env` racine, `ddl-auto: validate`, propriétés `educa.*` (`EducaProperties`), **port `8081`** (8080 pris par un `mysqld` local) | `backend/src/main/resources/` | fait | 2026-09-08 |
| 1.3 | Migration Flyway `V1__init.sql` (15 tables + contraintes + index partiels quiz ; `VARCHAR(2)` pour les codes langue) et `V2__seed_roles.sql` — **appliquées et validées sur `educa`** | `backend/.../db/migration/` | fait | 2026-09-08 |
| 1.4 | Entités JPA + repositories — **module `user`** (`User`, `Role`, `RefreshToken` + repos). Autres domaines : Phases 2–3 | `com.educa.backend.user` | fait | 2026-09-08 |
| 1.5 | Sécurité : `SecurityConfig` (stateless, CORS, entrypoints JSON 401/403), `PasswordEncoder` BCrypt, `JwtService` (HS256), `JwtAuthenticationFilter`, `AppUserDetailsService`, `CurrentUser` | `com.educa.backend.security` | fait | 2026-09-08 |
| 1.6 | Auth : `POST /auth/register` (201), `/login`, `/refresh` (rotation), `/logout`, `GET/PATCH /auth/me` | `com.educa.backend.user` | fait | 2026-09-08 |
| 1.7 | RBAC : `RoleName` `LEARNER/INSTRUCTOR/ADMIN`, `@EnableMethodSecurity`, `CurrentUser.id()`. `@PreAuthorize` + helper « propriétaire » viendront avec les endpoints métier (Phase 2) | `com.educa.backend.security` | en cours | 2026-09-08 |
| 1.8 | Gestion d'erreurs `@RestControllerAdvice` (`GlobalExceptionHandler`) + `ApiError` homogène + `ApiException`/`ResourceNotFoundException`/`ConflictException` | `com.educa.backend.common.error` | fait | 2026-09-08 |
| 1.9 | Seed rôles (via `V2`) + `DevDataInitializer` (profil `dev`) : `admin@educa.dev`, `formateur@educa.dev`, `apprenant@educa.dev` — mot de passe `password123` | `com.educa.backend.config` | fait | 2026-09-08 |
| 1.10 | Swagger UI (springdoc) accessible en dev | `backend/pom.xml`, `com.educa.backend.config.OpenApiConfig`, `SecurityConfig` | fait — `springdoc-openapi-starter-webmvc-ui` 3.1.1 (compatible Spring Boot 4.1.1 depuis sa release 3.0.1) ; `OpenApiConfig` déclare le schéma de sécurité `bearer-jwt` (bouton *Authorize*) ; `/v3/api-docs` et `/swagger-ui.html` (→ `/swagger-ui/index.html`) ajoutés en `permitAll` dans `SecurityConfig` ; **désactivés en profil `prod`** (`springdoc.api-docs.enabled=false` / `swagger-ui.enabled=false` dans `application-prod.yml`) — jamais exposés publiquement. Vérifié : `/v3/api-docs` liste les 29 endpoints des 9 contrôleurs, `./mvnw test` → 30/30 verts | 2026-09-15 |
| 1.11 | Projet **Angular 19.2** dans `frontend/` (Node 24.12 → CLI *latest* refusée, CLI 19.2 utilisée) ; standalone, `provideRouter` + `provideHttpClient(withInterceptors)` ; structure `core/` + `feature/` ; `ng build` OK | `frontend/` | fait | 2026-09-08 |
| 1.12 | Frontend : shell `AppComponent` avec navigation conditionnée par rôle + déconnexion ; pages **login** / **register** (formulaires réactifs, connexion auto après inscription) | `frontend/src/app` | fait | 2026-09-08 |
| 1.13 | Frontend : `AuthService` (signals, localStorage), `authInterceptor` (Bearer + refresh auto sur 401), `authGuard` + `roleGuard(...)` | `frontend/src/app/core/auth` | fait | 2026-09-08 |
| 1.14 | Frontend : dashboards par rôle `/dashboard` (apprenant), `/instructor`, `/admin` (placeholders) + lazy loading | `frontend/src/app/feature` | fait | 2026-09-08 |
| 1.15 | Tests backend : `AuthControllerTest` (8 tests) — register 201 / doublon 409 / payload invalide 400 / login 200 / mauvais mdp 401 / `/me` sans jeton 401 / `/me` avec jeton 200 / refresh rotation. `./mvnw test` → **9 tests verts** (dont `contextLoads`) sur `educa_test` | `backend/src/test/...` | fait | 2026-09-08 |

**Livrable démontrable** : ✅ un utilisateur ouvre `http://localhost:4200`, crée un compte ou se connecte (`apprenant@educa.dev` / `password123`), et voit le tableau de bord correspondant à son rôle. Navigation et accès aux pages `/instructor` et `/admin` filtrés par `roleGuard`.

**Commande de lancement** : backend `cd backend && ./mvnw spring-boot:run` (port 8081) · frontend `cd frontend && npm start` (port 4200).

---

## Phase 2 — Gestion des formations  ·  statut : `terminée (build OK, à valider au navigateur)`

| # | Tâche | Fichiers / modules | Statut | MàJ |
|---|---|---|---|---|
| 2.1 | CRUD `courses` : `POST/PUT/DELETE /courses`, `slug` auto-unique, `publish`/`unpublish`, `GET /instructor/courses` ; contrainte `control_weight + exam_weight = 100` | `com.educa.backend.course` | fait | 2026-09-08 |
| 2.2 | CRUD `chapters` ordonnés : `POST /courses/{id}/chapters`, `PUT/DELETE /chapters/{id}` (unicité de `position`) | `com.educa.backend.course` | fait | 2026-09-08 |
| 2.3 | CRUD `contents` (`TEXT/VIDEO/DOCUMENT`) ordonnés : `POST /chapters/{id}/contents`, `PUT/DELETE /contents/{id}` | `com.educa.backend.course` | fait | 2026-09-08 |
| 2.4 | Module `storage` : `StorageService` + `FileSystemStorageService` (dossier `${STORAGE_LOCAL_PATH}`, anti-path-traversal) ; `POST /contents/{id}/file` (multipart), `GET /contents/{id}/file` (flux binaire) | `com.educa.backend.storage` | fait | 2026-09-08 |
| 2.5 | Catalogue public `GET /courses` (`q`, `language`, pagination `PageResponse`) + `GET /courses/{slug}` (détail, contenus masqués si non inscrit) | `com.educa.backend.course` | fait | 2026-09-08 |
| 2.6 | `enrollments` : `POST /courses/{id}/enroll` (publié uniquement, unicité), `GET /enrollments/me` (avec %) | `com.educa.backend.enrollment` | fait | 2026-09-08 |
| 2.7 | `progress` : `POST /contents/{id}/complete`, `GET /courses/{id}/progress`, calcul du % (contenus vus / total) | `com.educa.backend.enrollment` | fait | 2026-09-08 |
| 2.8 | Contrôle d'accès objet : `CourseService.requireOwned` (propriétaire ou ADMIN) ; contenus + fichier visibles seulement si inscrit / propriétaire / ADMIN ; `CurrentUser.hasRole` / `optionalId` | `com.educa.backend.course`, `.security` | fait | 2026-09-08 |
| 2.9 | Frontend : `instructor-dashboard` (liste « mes cours », publier/dépublier/supprimer) + `course-editor` (créer/éditer cours, ajouter chapitres, ajouter contenus TEXT/fichier avec upload). `CourseApiService` + modèles | `frontend/src/app/feature/instructor`, `core/courses` | fait | 2026-09-08 |
| 2.10 | Frontend : `catalog` (liste publiés + recherche debounce) + `course-detail` (`/courses/:slug` : s'inscrire, contenus masqués si non inscrit, lecture TEXT, ouverture de fichier via blob, « marquer comme terminé », barre de progression) | `frontend/src/app/feature/catalog`, `.../course` | fait | 2026-09-08 |
| 2.11 | Frontend : `learner-dashboard` branché sur `GET /enrollments/me` (cartes + barres de %) ; `EnrollmentApiService` | `frontend/src/app/feature/dashboard`, `core/enrollments` | fait | 2026-09-08 |
| 2.12 | Tests backend : `CourseFlowTest` (5 tests) — création + slug, apprenant → 403, catalogue = publiés seulement, inscription + progression + doublon 409, contenus masqués si non inscrit. `./mvnw test` → **14 verts** | `backend/src/test/...` | fait | 2026-09-08 |
| 2.13 | (S) Recherche/filtrage avancé du catalogue : `GET /courses` accepte `category`, `level`, `maxPrice` (prix payé, promotion comprise), `minRating`, `promo`, `sort` (`NEWEST`/`POPULAR`/`RATING`/`PRICE_ASC`/`PRICE_DESC`) ; texte cherché aussi dans le sous-titre ; page catalogue avec barre de filtres (repliable sur téléphone), tri, nombre de résultats, pagination, critères dans l’URL | `course` (`CatalogQuery`, `CourseService.catalog`), `feature/catalog` | fait | 2026-11-09 |

**Livrable démontrable** : ✅ backend vérifié en conditions réelles (formateur crée « Bases du Git » + chapitre + contenus + fichier, publie ; apprenant s'inscrit, complète un contenu → 50 %, télécharge le fichier). Reste le frontend (2.9–2.11).

**Note** : `DevDataInitializer` seede aussi un cours de démo publié « Introduction à Python » (2 chapitres, 4 contenus) appartenant à `formateur@educa.dev`.

---

## Phase 3 — Évaluation & certification  ·  statut : `terminée (build/tests OK, à valider au navigateur)`

| # | Tâche | Fichiers / modules | Statut | MàJ |
|---|---|---|---|---|
| 3.1 | CRUD `quizzes` : `CONTROL` (`POST /chapters/{id}/control-quiz`, 1/chapitre) et `FINAL_EXAM` (`POST /courses/{id}/final-exam`, 1/cours) ; `PUT/DELETE /quizzes/{id}` | `com.educa.backend.quiz` | fait | 2026-09-08 |
| 3.2 | CRUD `questions` + `answer_options` (`SINGLE/MULTIPLE/TRUE_FALSE`) ; validation ≥2 options, ≥1 correcte, `TRUE_FALSE`=2, `SINGLE`=1 correcte | `com.educa.backend.quiz` | fait | 2026-09-08 |
| 3.3 | `GET /quizzes/{id}` : version propriétaire (`answersVisible`) vs apprenant (options sans `correct`) ; `403` si non inscrit ou `FINAL_EXAM` verrouillé. `GET /courses/{id}/quizzes` (liste contrôles + examen) | `com.educa.backend.quiz` | fait | 2026-09-08 |
| 3.4 | `POST /quizzes/{id}/attempts` : `GradingService` (score = points obtenus/total ; question juste = ensemble des options cochées == bonnes) ; `max_attempts` ; `409` verrouillé/épuisé | `com.educa.backend.quiz` | fait | 2026-09-08 |
| 3.5 | Persistance `quiz_attempts` + `attempt_answers` (`selected_option_ids bigint[]`) ; score retenu = meilleure tentative | `com.educa.backend.quiz` | fait | 2026-09-08 |
| 3.6 | `QuizUnlockService` : examen final débloqué à 100 % des `contents` vus **et** tous les contrôles tentés | `com.educa.backend.quiz`, `.enrollment` | fait | 2026-09-08 |
| 3.7 | Note finale pondérée (`control_weight`/`exam_weight` du cours) ; moyenne des meilleurs contrôles (non tenté = 0 ; aucun contrôle → note = examen) ; `GET /courses/{id}/grade` | `com.educa.backend.quiz` | fait | 2026-09-08 |
| 3.8 | `GET /quizzes/{id}/attempts/me` + `GET /instructor/courses/{id}/results` (moyenne contrôles, examen, note finale, certifié — par apprenant) | `com.educa.backend.quiz` | fait | 2026-09-08 |
| 3.9 | `openhtmltopdf-pdfbox` 1.0.10 ; gabarit HTML/CSS du certificat (A4 paysage, note finale + composantes) | `backend/pom.xml`, `com.educa.backend.certificate` | fait | 2026-09-08 |
| 3.10 | Génération auto du `certificate` quand note finale ≥ `courses.pass_threshold` : `serial_number` (`EDUCA-AAAA-000001`), `verification_code`, `controls_average`/`final_exam_score`/`final_grade`, `pdf_key` (via `storage`) ; `enrollment` → `COMPLETED` | `com.educa.backend.certificate` | fait | 2026-09-08 |
| 3.11 | `GET /certificates/me`, `GET /certificates/{id}/download` (propriétaire/ADMIN), `GET /certificates/verify/{code}` (public) | `com.educa.backend.certificate` | fait | 2026-09-08 |
| 3.12 | Frontend : `course-editor` — créer un contrôle par chapitre / l'examen final ; `quiz-editor` — ajout de questions (énoncé, type, options + bonnes réponses) | `frontend/src/app/feature/instructor` | fait | 2026-09-08 |
| 3.13 | Frontend : `quiz-take` — passage d'un quiz (radio/checkbox selon le type), écran résultat (score, note finale + certificat si examen final) ; examen final grisé si non déverrouillé | `frontend/src/app/feature/quiz` | fait | 2026-09-08 |
| 3.14 | Frontend : `course-detail` — panneau évaluation (moyenne contrôles, meilleur score par contrôle, note finale, bouton certificat) ; `my-certificates` (liste + PDF) ; `verify/:code` (page publique) ; `course-results` (formateur) | `frontend/src/app/feature/certificate`, `.../course` | fait | 2026-09-08 |
| 3.15 | Tests backend : `QuizFlowTest` (4 tests, dont parcours complet contrôle → déverrouillage → examen final → certificat → vérification). `./mvnw test` → **18 verts** | `backend/src/test/...` | fait | 2026-09-08 |

**Livrable démontrable** : ✅ (test d'intégration) un apprenant passe le contrôle, atteint 100 %, débloque et réussit l'examen final, la note pondérée atteint le seuil, un certificat PDF est généré et vérifiable par code. Reste la validation au navigateur.

---

## Phase 4 — Multilingue & IA  ·  statut : `terminée (MVP) — multilingue validé au navigateur sur tout le périmètre (2026-09-13, cf. Phase 6/6.5) ; réponse IA réelle en attente d'une clé Anthropic`

| # | Tâche | Fichiers / modules | Statut | MàJ |
|---|---|---|---|---|
| 4.1 | Frontend : `@ngx-translate/core` v18 + `provideTranslateHttpLoader` ; `public/i18n/{fr,en,ar}.json` ; `LanguageService` (init depuis `user.preferredLanguage` ou `localStorage`) ; sélecteur de langue dans la barre ; persistance `localStorage` + `PATCH /auth/me` (`updatePreferredLanguage`) | `frontend/public/i18n`, `core/i18n` | fait | 2026-09-08 |
| 4.2 | Frontend : `document.documentElement.dir = rtl` pour l'arabe (+ `lang`) ; overrides `[dir='rtl']` dans `styles.scss` (le reste en flexbox/grid se retourne seul) | `frontend/src/styles`, `LanguageService` | fait, puis **retiré le 2026-09-28** avec l'arabe (aucune langue restante n'est RTL) | 2026-09-28 |
| 4.3 | Frontend : police avec fallback arabe (`'Noto Sans Arabic'` dans la stack `body`) | `frontend/src/styles.scss` | fait, puis **retiré le 2026-09-28** avec l'arabe | 2026-09-28 |
| 4.4 | Backend : module `ai` — interface `AiAssistant`, `ClaudeAiAssistant` (SDK officiel `com.anthropic:anthropic-java` 2.34), `DisabledAiAssistant` (repli) ; `AiConfig` choisit le bean selon `educa.ai.enabled` + clé présente | `com.educa.backend.ai` | fait | 2026-09-08 |
| 4.5 | Backend : `POST /ai/chat` — contexte cours borné (`CourseService.aiContext`, `max-context-chars`), system prompt séparé de la question, historique transmis par le client, **toute erreur/timeout → `{reply, degraded:true}`** (jamais d'exception) | `com.educa.backend.ai` | fait | 2026-09-08 |
| 4.6 | Backend : `AiChatService` exige une inscription active (ou propriétaire/ADMIN) → `403` sinon ; `educa.ai.*` depuis l'env (`ANTHROPIC_API_KEY`, `AI_MODEL` défaut `claude-sonnet-5`, `AI_ENABLED`, `AI_TIMEOUT_MS`) | `com.educa.backend.ai` | fait | 2026-09-08 |
| 4.7 | Frontend : `CourseChatComponent` (widget « Assistant du cours » sur la page cours, visible si inscrit) ; `AiApiService` ; historique local (7 derniers échanges) | `frontend/src/app/feature/course`, `core/ai` | fait | 2026-09-08 |
| 4.8 | Tests backend : `AiChatTest` — `403` si non inscrit ; `{degraded:true}` quand `ai.enabled=false` (profil `test`). `./mvnw test` → **20 verts** | `backend/src/test/...` | fait | 2026-09-08 |
| 4.9 | (S) Tables `languages`, `course_translations`, `chapter_translations` | `V3__languages.sql`, `V5__content_translations.sql` | fait — `languages` (2026-09-15), `course_translations`/`chapter_translations` (2026-09-15, `CourseTranslationController` : gestion par le formateur, lecture via `?displayLanguage=` sur `/courses` et `/courses/{slug}`, repli sur l'original) | 2026-09-15 |
| 4.10 | (S) Persistance `chat_messages` (`V19`) : conversation par (apprenant, cours) enregistrée à chaque échange, `GET`/`DELETE /ai/chat/history?courseId=`, contexte du modèle reconstruit côté serveur (6 derniers échanges, replis exclus, historique du client ignoré) ; widget : historique rechargé, « Effacer la conversation » | `com.educa.backend.ai`, `feature/course/course-chat` | fait | 2026-11-10 |
| 4.11 | (S) Génération assistée de quiz par IA : `POST /quizzes/{id}/question-suggestions` `{count}` (1 à 10) propose des questions à partir du chapitre (contrôle) ou du cours (examen final), en sortie structurée Claude ; suggestions invalides écartées, **rien n’enregistré** ; `503` sans IA. Éditeur de quiz : panneau « Suggestions de l’IA » (ajouter / ignorer / tout ajouter) | `ai` (`QuizGenerator`, `ClaudeQuizGenerator`), `quiz` (`QuestionSuggestionService`), `quiz-editor` | fait | 2026-11-10 |
| 4.12 | (C) Recommandation de formations | — | à faire (Could have) | — |
| 4.13 | (C) Certificat PDF localisé | `common.pdf.PdfDocuments`, `CertificateService`, `PaymentService`, `V10__drop_pdf_cache.sql` | fait — certificat **et** facture générés à chaque téléchargement dans la langue de l'interface (`?lang=`), plus de cache PDF | 2026-09-26 |
| 4.14 | (S) **Traduction automatique des contenus (DeepL)** : module `translation` (`V37__machine_translations.sql`, `MachineTranslator` → `DeepLTranslator` ou repli `DisabledTranslator`, `TranslationService`) ; cours publiés (fiche, objectifs, prérequis, public, chapitres, leçons : texte, légende, exercice, correction) traduits à la première lecture, en arrière-plan, une seule fois par texte (empreinte SHA-256, retraduit si l'original change) ; la traduction du formateur reste prioritaire ; `GET /admin/translations/status` (quota), `POST /admin/courses/translate` (tout le catalogue) ; bloc dans Admin → Langues ; catalogue et page d'un cours rechargés au changement de langue ; `MachineTranslationTest` (2) | `translation/*`, `course/CourseLocalizer` | fait 2026-12-27 (catalogue existant traduit : 17 cours, 1 089 textes, ~129 000 caractères). Étape 3 faite le même jour : témoignages (texte + titre de l'auteur), avis des cours, profils des formateurs (titre, biographie — page d'un cours et `/users/:id`), langue d'origine détectée par DeepL quand elle est inconnue, nouvel essai sur `429` ; données existantes traduites (1 277 traductions, ~148 000 caractères au total). Quiz aussi (titres, énoncés, réponses — pour l'apprenant seulement, le formateur garde l'original ; `POST /admin/quizzes/translate`) : 71 quiz traduits, 3 398 traductions en tout, ~200 000 caractères (20 % du quota mensuel) | — |

> **Langues (mise à jour 2026-09-28)** : l'interface est désormais en **FR / EN / DE / NL** (`V11__four_languages.sql`) — l'arabe (et donc le RTL, tâches 4.2/4.3), l'espagnol et le portugais ont été retirés. Le livrable ci-dessous décrit l'état validé le 2026-09-08.

**Livrable démontrable** : ✅ le sélecteur de langue bascule l'interface FR/EN/AR (avec passage en RTL pour l'arabe, préférence persistée). Le widget chatbot sur la page cours envoie la question à `POST /ai/chat` ; sans clé API réelle il renvoie proprement un message de repli (`degraded`), avec une vraie clé il répond dans le périmètre du cours. Reste la validation au navigateur (et une clé Claude réelle pour des réponses live).

---

## Phase 5 — Tests & durcissement  ·  statut : `terminée` (2026-09-10)

| # | Tâche | Fichiers / modules | Statut | MàJ |
|---|---|---|---|---|
| 5.1 | Tests d'intégration bout-en-bout des parcours critiques (auth, inscription→cours, quiz→certificat) | `backend/src/test/...` | fait (**30 tests backend** : `AuthControllerTest` 8, `CourseFlowTest` 5, `QuizFlowTest` 4, `AiChatTest` 9, `UploadSecurityTest` 3, contexte 1 ; `AiChatTest` étoffé en Phase 6 — voir journal 2026-09-10) | 2026-09-10 |
| 5.2 | Tests frontend : login, passage de quiz | `frontend/src/app/...spec.ts` | fait (`karma.conf.js` + `npm run test:ci` headless ; `auth.service` 4, `login.component` 3, `quiz-take.component` 4, `app.component` 2 → **13 verts**) | 2026-09-10 |
| 5.3 | Revue de sécurité : matrice RBAC vérifiée endpoint par endpoint, accès objet, exposition des bonnes réponses de quiz | `docs/`, code | fait | 2026-09-09 |
| 5.4 | Revue : validation des entrées, tailles/MIME des uploads, en-têtes de sécurité, CORS | code, config | fait (uploads bornés + liste blanche MIME ; download `attachment` par défaut + `nosniff` ; CORS origines explicites) | 2026-09-09 |
| 5.5 | Revue : secrets hors du code, `.env.example` à jour, pas de secret loggé | repo | fait | 2026-09-09 |
| 5.6 | Exécuter `/security-review` et traiter les findings | — | fait — **0 finding** (diff = durcissement pur ; XSS upload neutralisé par `nosniff` + `attachment`) | 2026-09-10 |
| 5.7 | Correctifs de bugs identifiés | — | fait (uploads/downloads durcis ; `413`/`415`/`400` au lieu de `500` ; `app.component.spec` réparé) | 2026-09-10 |
| 5.8 | Vérifier la performance des listes (pagination, index) sur le jeu de démo | — | fait (catalogue paginé + `size` borné 1..100 ; toutes les listes FK indexées : `idx_courses_*`, `idx_enrollments_*`, `idx_quiz_attempts_user_quiz`, `idx_certificates_verification_code`…) | 2026-09-10 |

**Livrable démontrable** : ✅ suite de tests verte (backend 23 + frontend 13) ; revue RBAC endpoint par endpoint sans faille ; uploads/downloads durcis ; `/security-review` sans finding.

**Résiduel (hors MVP)** — aucun résidu de sécurité/performance restant identifié pour un déploiement public. (`server.error.include-message: always` → `never` déjà couvert par le profil `prod`, `application-prod.yml`, Phase 6.6 ; sniffing réel du contenu des uploads et `pg_trgm`/GIN pour la recherche catalogue faits le 2026-09-15, voir journal.)

---

## Phase 6 — Rédaction finale & soutenance  ·  statut : `terminée` (2026-09-14)

| # | Tâche | Fichiers / modules | Statut | MàJ |
|---|---|---|---|---|
| 6.1 | Mise à jour finale de `docs/01`→`04` + `CLAUDE.md` + `README.md` | `docs/`, racine | fait — `README.md` réécrit ; `03`/`04`/`CLAUDE.md` tenus à jour à chaque session ; `01-analyse.md` : statut + note « état de réalisation » (M faites, S/C non faites) ; `02-conception.md` : statut + **nouvelle §0 « écarts conception ↔ implémentation »** (classes IA réelles, module admin non développé, `CHAR`→`VARCHAR(2)`, chemin i18n `public/`, PDF figé, Swagger non intégré, Docker livré en 6.6) + corrections §3/§6.1/§7.2/§8/§10 | 2026-09-10 |
| 6.2 | Jeu de données de démonstration (script de seed : utilisateurs, cours complets, quiz, 1 certificat) | `config/DevDataInitializer` | fait — **4 comptes** (+ `diplome@educa.dev` « Sara Diplômée »), **2 cours publiés** (« Introduction à Python » + « Les bases de Git », chacun 2 chapitres / 4 contenus / 1 contrôle / 1 examen final), et le **parcours complet du compte diplômé** rejoué via les services réels sur le cours Git → certificat émis. Idempotent, erreurs seulement loguées. Vérifié au boot dev : `/certificates/me`, `/certificates/verify/{code}`, PDF 200 | 2026-09-10 |
| 6.3 | Script / scénario de démonstration pour la soutenance | `docs/05-demo-soutenance.md` | fait — déroulé pas à pas ~15 min (préparation, formateur, apprenant, certification, multilingue, IA, sécurité, plan B) | 2026-09-10 |
| 6.4 | Diagrammes propres (archi, MCD) exportés pour le mémoire | `docs/assets/` | fait — `architecture.{mmd,svg,png}` et `mcd.{mmd,svg,png}` générés via `@mermaid-js/mermaid-cli` (Chrome du poste). Archi nettoyée (`<br/>`, libellés à jour) ; MCD réécrit avec les attributs des **15 tables MVP migrées** (les entités *_translation / chat_message restent Should have). `docs/assets/README.md` = mode d'emploi de régénération ; `02-conception.md` §1/§2 renvoient vers les exports | 2026-09-10 |
| 6.5 | Vérification finale : tout le périmètre « Must have » est fonctionnel de bout en bout | `scripts/e2e-mvp.mjs`, `docs/06-verification-mvp.md` | **fait** — logique/API : E2E **47/47 PASS** + backend `./mvnw test` **30/30** + frontend `test:ci` 13/13 + `npm run build` OK. **Relecture UI au navigateur faite** (checklist `docs/06` §4, avec l'utilisatrice, base propre) → **3 bugs réels trouvés et corrigés** : certificat `500` si cours sans contrôle (contrainte `NOT NULL`), i18n incomplet sur 8+ pages (tout en dur en français), formulaire du chatbot qui rechargeait la page au lieu d'envoyer le message. Détail : journal 2026-09-13 | 2026-09-13 |
| 6.6 | Instructions de déploiement cloud (Docker) | `docker-compose.yml`, `backend/Dockerfile`, `frontend/Dockerfile`, `frontend/nginx.conf`, `application-prod.yml`, `.env.docker.example`, `docs/07-deploiement.md`, `README.md` | **fait et vérifié** — stack 3 conteneurs (backend JRE 25 / frontend Angular→nginx avec reverse-proxy `/api` / `postgres:18`), profil `prod` (erreurs masquées, `flyway.clean` off), frontend basculé sur API relative `/api/v1` + proxy Angular en dev (`proxy.conf.json`). `docs/07` = déploiement local + cloud (VM, base managée, PaaS, TLS). **`docker compose build` puis `up` exécutés avec succès** (2026-09-14) : le blocage précédent (« virtualisation non détectée ») était un faux négatif — Docker Desktop n'était simplement pas lancé (l'hyperviseur Windows tournait déjà, masquant les indicateurs WMI bruts). Un vrai bug trouvé et corrigé au passage : volume `db-data` à monter sur `/var/lib/postgresql` (et non `/var/lib/postgresql/data`) avec `postgres:18` (nouvelle convention `pg_ctlcluster` de l'image). Stack complète testée : `db` healthy, `backend` connecté (Flyway + Hibernate OK), `frontend` sert le SPA et le reverse-proxy `/api/v1/courses` répond `200`. Détail : journal 2026-09-14 | 2026-09-14 |

**Livrable** : application MVP complète et démontrable, documentation à jour, support de soutenance prêt.

---

## Résiduel post-plan (Should have) — session du 2026-09-15

Le plan d'implémentation (Phases 0→6) était intégralement terminé depuis le 2026-09-14. Cette session a traité
les résidus hors MVP restants, chacun testé (backend/frontend) et vérifié en conditions réelles avant commit.
Détail complet : `docs/04-journal-avancement.md` (entrées du 2026-09-15).

| # | Tâche | Fichiers / modules | Statut | MàJ |
|---|---|---|---|---|
| R.1 | Tâche 1.10 — Swagger UI (springdoc) | `backend/pom.xml`, `com.educa.backend.config.OpenApiConfig` | fait — voir 1.10 ci-dessus | 2026-09-15 |
| R.2 | Module admin — gestion des utilisateurs (recherche, rôles, statut, garde-fous anti-auto-verrouillage) | `com.educa.backend.user.AdminUserController`, `frontend/src/app/feature/admin` | fait | 2026-09-15 |
| R.3 | Module admin — registre des certificats délivrés | `com.educa.backend.certificate.AdminCertificateController` | fait | 2026-09-15 |
| R.4 | Tâche 4.9 — langues actives + traductions de contenu des cours | voir 4.9 ci-dessus | fait | 2026-09-15 |
| R.5 | Sécurité — sniffing réel du contenu des uploads (Apache Tika, remplace le `Content-Type` déclaré par le client) | `com.educa.backend.storage.FileTypeDetector` | fait | 2026-09-15 |
| R.6 | Performance — `pg_trgm` + index GIN pour la recherche catalogue à l'échelle | `V4__catalog_search_trgm.sql` | fait | 2026-09-15 |
| R.7 | Régression pré-existante — `quiz-take.component.spec.ts` cassé depuis le retrofit i18n du 2026-09-13 | `frontend/src/app/feature/quiz` | fait (découverte et corrigée au passage, sans lien avec R.1→R.6) | 2026-09-15 |
| R.8 | Régénération des diagrammes MCD (tâche 6.4) pour refléter `languages`/`course_translations`/`chapter_translations` | `docs/assets/mcd.{mmd,svg,png}` | fait — **18 tables** (était 15) | 2026-09-15 |

**Résiduel restant (hors MVP)** : clé Anthropic réelle pour des réponses de chatbot live (nécessite une vraie clé, pas une tâche de code).

---

## Extension post-MVP — paiements : abonnement plateforme (session du 2026-09-16)

Hors périmètre du brief initial et du plan Phases 0→6 (qui prévoyait un accès gratuit à tous les cours).
Demandé explicitement par l'utilisatrice en session : educa devient un abonnement payant (mensuel/annuel,
accès à tous les cours), avec deux prestataires ciblant l'Europe et l'Afrique.

> ⚠️ **Ce modèle « abonnement plateforme » a été abandonné le 2026-09-22**, remplacé par un paiement par
> cours (voir section suivante). Tableau conservé tel quel pour l'historique de la session.

| # | Tâche | Fichiers / modules | Statut |
|---|---|---|---|
| P.1 | Mise en forme CSS — nouvel accent (violet) | `frontend/src/styles.scss` + fallbacks | fait |
| P.2 | QR code de vérification sur le certificat PDF | `com.educa.backend.certificate.CertificateService`, `EducaProperties.publicBaseUrl` | fait |
| P.3 | Module `payment` — `Subscription`/`Payment`, migration `V6__payments.sql` | `com.educa.backend.payment.*` | fait, puis remplacé (V7) |
| P.4 | Prestataire Europe — Stripe (Checkout, webhooks signés, réabonnement auto) | `StripePaymentGateway` | fait (repli 503 sans clé — non testé avec de vraies clés) |
| P.5 | Prestataire Afrique — Orange Money (intégration directe, pas d'agrégateur) | `OrangeMoneyPaymentGateway` | fait (repli 503 sans clé — champs API à revérifier contre la doc live, non testé avec de vraies clés) |
| P.6 | Gating abonnement centralisé (accès aux cours) | `com.educa.backend.enrollment.EnrollmentService` | fait, puis remplacé |
| P.7 | Registre admin des paiements | `AdminPaymentController`, onglet `admin-dashboard` | fait |
| P.8 | Frontend — page tarifs/abonnement + intégration `course-detail` | `frontend/src/app/feature/billing`, `core/payment` | fait, puis `billing/` supprimé |
| P.9 | Correction des tests existants cassés par le nouveau gating + seed démo | `AiChatTest`, `CourseFlowTest`, `QuizFlowTest`, `DevDataInitializer` | fait |

**Vérifié à l'époque** : `./mvnw test` → 64/64 verts, `npm run build` + `test:ci` (13/13) OK, vérification
API réelle bout-en-bout (checkout `503` sans clé, enroll `402`/`201` selon abonnement).

---

## Extension post-MVP — paiements : achat individuel de cours (session du 2026-09-22)

Remplace le modèle d'abonnement plateforme ci-dessus par un **paiement par cours** (chaque formateur
fixe le prix de son cours, `0` = gratuit ; achat unique, pas de récurrence). Détail complet :
`docs/02-conception.md §11`, `docs/04-journal-avancement.md` (entrée du 2026-09-22).

| # | Tâche | Fichiers / modules | Statut |
|---|---|---|---|
| Q.1 | `courses.price` + validation formateur | `Course`, `CourseService`, `CourseRequest` | fait |
| Q.2 | Migration `V7__course_pricing.sql` — `payments` scindée sur `course_id`, `subscriptions` supprimée | `backend/src/main/resources/db/migration` | fait |
| Q.3 | `PaymentGateway`/`StripePaymentGateway`/`OrangeMoneyPaymentGateway` adaptés au paiement unique | `com.educa.backend.payment.*` | fait |
| Q.4 | `CourseCheckoutController` (`POST /courses/{id}/checkout`), gating dans `EnrollmentService.enroll` | `com.educa.backend.payment.CourseCheckoutController`, `EnrollmentService` | fait |
| Q.5 | Factures — n° séquentiel + PDF à la Certificate, `PaymentController` (liste + téléchargement) | `PaymentService`, `PaymentController`, migration `V8__invoices.sql` | fait |
| Q.6 | Frontend — achat intégré à `course-detail`, page « Mes achats » (`feature/payment`), suppression de `feature/billing` | `frontend/src/app/feature/course`, `feature/payment` | fait |
| Q.7 | Admin — colonne cours + n° facture dans le registre paiements | `AdminPaymentController`, `admin-dashboard` | fait |
| Q.8 | Seed démo — prix par cours au lieu d'abonnement | `DevDataInitializer` | fait |

**Vérifié** : `./mvnw test` → 64/64 verts (dont `CoursePaymentFlowTest` 6, invoice comprise),
`npm run build` + `test:ci` (13/13) OK.

**Stripe vérifié de bout en bout le 2026-09-26** (mode test : checkout → webhook signé relayé par `stripe listen` → `SUCCEEDED` → inscription → facture PDF). Cours de démo rendus tous payants, prix obligatoire dans `course-editor`, facture PDF mise en forme (voir journal 2026-09-26).

**Résiduel restant** : identifiants sandbox Orange Money (compte Orange Developer) pour tester ce second prestataire — nécessite que l'utilisatrice les fournisse, pas une tâche de code.

---

## Évolutions post-MVP et corrections — 2026-09-26 → 2026-10-04

Hors plan initial. Détail de chaque ligne : entrée correspondante de `docs/04-journal-avancement.md`.

| # | Évolution / correction | Fichiers / modules | Statut | MàJ |
|---|---|---|---|---|
| E.1 | Stripe vérifié de bout en bout (mode test), cours de démo tous payants, prix obligatoire dans `course-editor` | `payment`, `DevDataInitializer`, `course-editor` | fait | 2026-09-26 |
| E.2 | Montants et dates localisés (pipes `money` / `localDate`, `Intl`) | `frontend/src/app/core/i18n` | fait | 2026-09-26 |
| E.3 | Certificat et facture PDF traduits, générés à chaque téléchargement (tâche 4.13) | `common.pdf`, `V10__drop_pdf_cache.sql` | fait | 2026-09-26 |
| E.4 | Langues ES/PT/DE ajoutées (`V9`), puis **réduction à FR/EN/DE/NL** (arabe, espagnol, portugais retirés, néerlandais ajouté, RTL supprimé) | `V9__more_languages.sql`, `V11__four_languages.sql`, `public/i18n` | fait | 2026-09-28 |
| E.5 | Relecture des traductions DE / NL | `public/i18n/{de,nl}.json` | fait | 2026-09-29 |
| E.6 | Bug : suppression d'un cours avec inscrits → désormais refusée en `409` (`CourseDeletionGuard`) | `course`, `enrollment` | fait | 2026-09-29 |
| E.7 | Catalogue de démo enrichi : 4 cours payants supplémentaires (SQL, algorithmique, cybersécurité, Java), 3 chapitres + 1 contrôle par chapitre chacun ; vérif E2E **49/49** | `DevDataInitializer.catalogCourses()`, `scripts/e2e-mvp.mjs` | fait | 2026-09-29 |
| E.8 | Bug : inscription après paiement retentée (attente du webhook), plus de double paiement ; `InvoiceDto.courseId` | `course-detail`, `PaymentService` | fait | 2026-09-29 |
| E.9 | Passe documentaire : plan, conception (§0, §2, §3, §11), MCD exporté (table `payments`, `courses.price`), analyse, rapport de vérification | `docs/`, `docs/assets/mcd.*` | fait | 2026-09-30 |
| E.10 | Pied de page (marque, liens selon le rôle, atouts, choix de langue, copyright) | `app.component`, `public/i18n` | fait | 2026-10-04 |
| E.11 | Cartes de cours refaites : image de couverture (upload formateur, repli en dégradé), nombre d'apprenants, note moyenne, prix | `course` (`CourseCoverService`), `enrollment`, `V12`, `catalog`, `course-editor` | fait | 2026-10-04 |
| E.12 | Notes 1–5 et avis écrits des inscrits ayant suivi au moins 70 % du cours (page cours), modération admin (onglet « Avis ») | module `rating`, `V12`/`V13`, `course-reviews`, `admin-dashboard` | fait | 2026-10-04 |

| E.13 | En-tête réorganisé : navigation réduite (Catalogue, Formateur, Admin) + avatar à initiales ouvrant un menu (identité, Mon compte, Mes cours, Mes certificats, Mes achats, langues, déconnexion) ; nouvelle page « Mon compte » (`/account`) | `core/layout/user-menu`, `feature/account`, `AuthService.updateFullName` | fait | 2026-10-04 |
| E.14 | Espace « Mon compte » (`/account`) : tiroir gauche (tableau de bord à KPI apprenant + formateur, profil modifiable, mes cours, certificats, achats, avis) ; « Mes avis » (`GET/DELETE /me/reviews`) ; anciennes adresses `/dashboard`, `/certificates`, `/invoices` redirigées | `feature/account`, module `rating` (`MyReviewController`) | fait | 2026-10-04 |
| E.15 | En-tête : lien « Catalogue » retiré, le logo **educa** ouvre le catalogue (en-tête et pied de page) | `app.component` | fait | 2026-10-04 |
| E.16 | Espace formateur réorganisé (studio) : tiroir partagé avec « Mon compte » (`shared/drawer-layout`), tableau de bord (revenus, ventes, apprenants, note, cours), « Mes cours » en cartes filtrables avec revenus par cours, « Revenus » (par cours + historique), « Avis reçus » (répartition des étoiles, filtre par cours) ; éditeurs de cours/quiz et résultats dans l'espace ; `GET /instructor/sales`, `GET /instructor/reviews` | `feature/instructor`, `payment`, `rating` | fait | 2026-10-04 |
| E.17 | Formulaire de cours enrichi (`course-info-form`, 4 sections) : sous-titre, catégorie, niveau, durée, objectifs, prérequis, public visé, seuil et pondération (déjà gérés par l'API, absents du formulaire), couverture dès la création ; affichés sur la page cours et les cartes (`V14__course_presentation.sql`) | `course`, `course-info-form`, `course-presentation`, `catalog` | fait | 2026-10-04 |
| E.18 | Inscription et profil enrichis : mot de passe avec confirmation, afficher/masquer, jauge de force et règle lettre + chiffre (front + back) ; pays ; profil en sections (identité : titre, biographie ; coordonnées : téléphone, pays ; préférences ; sécurité : **changement de mot de passe** avec révocation des autres sessions) ; encadré « Votre formateur » sur la page cours ; messages d'erreur d'inscription traduits (`V15__user_profile.sql`, `POST /auth/me/password`) | `user`, `feature/auth`, `feature/account`, `shared/password` | fait | 2026-10-04 |
| E.19 | Jeu de démo enrichi : présentation des 6 cours (sous-titre, catégorie, niveau, durée, objectifs, prérequis, public), profil du formateur de démo, 5 apprenants de démo et 15 avis passés par le parcours réel (achat, suivi > 70 %, `RatingService`) — idempotent, ne remplace pas une présentation déjà saisie | `DevDataInitializer` | fait — vérifié le 2026-10-04 (16 avis, note moyenne 4,4 sur le tableau de bord admin) | 2026-10-04 |
| E.20 | Espace admin réorganisé (tiroir partagé) : tableau de bord à indicateurs (`GET /admin/stats`, nouveau module `admin` sans table), Utilisateurs (recherche instantanée, pagination), **Cours** (tous, y compris brouillons : `GET /admin/courses`), Paiements (statuts traduits, filtre), Certificats (lien de vérification), Avis, Langues ; page à onglets supprimée | `admin`, `course`, `feature/admin`, `shared/pager` | fait | 2026-10-04 |
| E.21 | Corbeille (suppression douce) des **cours** (formateur : les siens, admin : tous), **comptes** et **avis** (admin) : restauration, suppression définitive depuis la corbeille seulement, après saisie de « SUPPRIMER » (mot traduit) ; cours → dépublié puis restauré en brouillon, définitive refusée s'il a des inscrits ; compte → connexion bloquée, sessions révoquées, définitive refusée pour un formateur ayant des cours (`UserDeletionGuard`) ; avis → hors moyenne (`@SQLRestriction`) (`V16__soft_delete.sql`) | `course`, `user`, `rating`, `shared/trash`, `instructor-trash`, `admin-trash` | fait | 2026-10-04 |
| E.22 | Nouvelle charte graphique : bleu `#2563EB` (en-tête, boutons, liens), vert `#10B981` (progression, réussite), jaune `#F59E0B` (étoiles, récompenses, mises en avant), fond blanc / bleu clair `#EFF6FF`, texte `#1F2937` ; couleurs centralisées en variables CSS (`styles.scss`), PDF (certificat, facture) recolorés | `frontend/src`, `CertificateService`, `PaymentService` | fait | 2026-10-04 |
| E.23 | Ajustements de mise en page demandés : en-tête blanc souligné de bleu, tout regroupé à droite (« educa », liens, bouton « avatar + nom ▾ ») ; tiroir des espaces (compte, formateur, admin) à droite, sans doublon du nom ; valeurs de secours sur toutes les variables de couleur (un texte blanc ne doit jamais tomber sur un fond transparent si le navigateur garde une ancienne feuille de style) | `app.component`, `core/layout/user-menu`, `shared/drawer-layout`, 28 fichiers de styles | fait | 2026-10-04 |
| E.24 | Page d'accueil publique (`/`) : bandeau de présentation, quatre atouts, « comment ça marche » en quatre étapes, aperçu de trois cours du catalogue, appel à l'inscription ; traduite FR/EN/DE/NL ; `guestGuard` renvoie un utilisateur connecté vers l'accueil de son rôle ; le logo mène à l'accueil pour un visiteur | `feature/home`, `core/auth/auth.guard.ts`, `app.routes.ts`, `app.component.html`, `public/i18n/*.json` | fait | 2026-10-10 |
| E.25 | Pages Connexion et Inscription : panneau de présentation bleu accolé au formulaire (logo, accroche, quatre atouts — textes `home.*` réutilisés), masqué sous 760 px ; catalogue : bandeau bleu avec titre, accroche (`catalog.subtitle`, 4 langues) et recherche arrondie | `feature/auth`, `feature/catalog`, `public/i18n/*.json` | fait | 2026-10-10 |
| E.26 | Harmonisation visuelle de tout le site : socle commun dans `styles.scss` (titres, liens, boutons, champs, anneau de focus), variables `--danger*`, `--radius*`, `--shadow-*` ; arrondis ramenés à 8 px / 12 px, boutons à une seule taille, pages formateur alignées sur 1100 px, rouge des erreurs passé par `var(--danger, #b91c1c)` | `styles.scss`, 20 feuilles de styles de composants | fait | 2026-10-10 |
| E.27 | Page d'un cours : en-tête en carte blanche à liseré bleu, couverture en bandeau pleine largeur, prix et boutons d'achat mis en avant, progression sur fond bleu clair, chapitres avec ombre légère et titre souligné ; page élargie à 900 px ; seuil d'avertissement `anyComponentStyle` relevé de 4 à 6 kB (`angular.json`) | `feature/course/course-detail.component.scss`, `angular.json` | fait | 2026-10-11 |
| E.28 | Nom affiché de la plateforme : « educa » → **Ganndal** (« le savoir » en pulaar) — en-tête, pied de page, pages connexion/inscription, titre de l'onglet, textes FR/EN/DE/NL, certificat et facture PDF, présentation du chatbot, titre Swagger. Inchangés : préfixe `EDUCA-` des n° de certificat, comptes `@educa.dev`, paquets `com.educa`, bases `educa`/`educa_test`, documentation | `frontend`, `messages*.properties`, `AiChatService`, `OpenApiConfig`, `PaymentService` | fait | 2026-10-13 |
| E.29 | Espaces compte, formateur et admin : titre de l'espace en tête du tiroir, barre bleue sur le lien actif ; cartes d'indicateurs au même relief dans les trois espaces (ombre, chiffres en bleu foncé), dégradé admin aligné sur la charte | `shared/drawer-layout`, `account-overview`, `instructor-overview`, `admin-overview` | fait | 2026-10-13 |
| E.30 | Page de quiz : questions en cartes à liseré bleu, réponses en tuiles cliquables (réponse choisie surlignée), résultat à bandeau vert (réussi) ou jaune (échoué) | `feature/quiz/quiz-take` | fait | 2026-10-20 |
| E.31 | Certificats, achats et vérification publique : médaille et liseré jaunes, pastille de note, montant mis en avant ; carte verte (valide) ou rouge (invalide) sur la page de vérification | `feature/certificate`, `feature/payment` | fait | 2026-10-20 |
| E.32 | Promotions (prix barré, badge « -X % », date de fin facultative, montant facturé = prix promo) et vidéo de démo d'environ une minute (MP4/WEBM ≤ 50 Mo, publique avant achat) ; migration `V17` ; promotions de démo sur Python, SQL et Java ; prix de démo gardés au niveau du marché, sans plafond | `course` (`CoursePreviewService`/`Controller`), `PaymentService`, `DevDataInitializer`, `course-info-form`, `course-editor`, `course-detail` | fait | 2026-10-20 |
| E.33 | Cartes de cours en composant partagé `shared/course-card` (catalogue + accueil) : pictogramme de catégorie, formateur, pastilles, prix en pied de carte ; grilles 4/3/2/1 colonnes, carte horizontale sur téléphone ; tableaux empilés en cartes sous 640 px ; captures vérifiées en 390/820/1366 px, aucun débordement horizontal | `shared/course-card`, `feature/catalog`, `feature/home`, `styles.scss`, `shared/drawer-layout` | fait | 2026-10-20 |
| E.34 | Charte passée du bleu au **mauve clair** : `--accent #8b5cf6`, survol `#7c3aed`, foncé `#6d28d9`, fond `#f5f3ff`, dégradé `#a78bfa → #7c3aed` ; valeurs de secours et couvertures de repli alignées. PDF (certificat, facture) encore en bleu | `styles.scss`, 30 fichiers de styles | fait | 2026-10-20 |
| E.35 | Jeu de démo étendu à 13 cours : HTML/CSS (19,99 €, promo 9,99 €), Excel (24,99 €), anglais professionnel (29,99 €), design UI/UX (34,99 €, promo 17,99 €), marketing digital (39,99 €, promo 24,99 €), gestion de projet agile et Scrum (44,99 €, promo 22,99 €) — 3 chapitres, un contrôle par chapitre, examen final et page de présentation chacun ; toutes les catégories ont au moins un cours | `DevDataInitializer` | fait | 2026-10-20 |
| E.36 | Retour à la charte **bleue** à la demande de l'utilisatrice (annule E.34, couleurs identiques à celles d'avant le mauve) | 30 fichiers de styles | fait | 2026-10-20 |
| E.37 | **Abonnement mensuel** 19,99 € = pass de 30 jours donnant accès à tous les cours payants (Stripe et Orange Money, sans prélèvement automatique, renouvellement qui prolonge l'accès en cours) ; migration `V18` (`payments.kind`, `access_until`, `course_id` facultatif ; `enrollments.via_subscription`) ; contenu verrouillé (`402`) à la fin de l'abonnement pour les inscriptions obtenues par abonnement ; page publique `/subscription`, lien dans l'en-tête et le pied de page, proposition sur la page des cours payants, factures d'abonnement ; compte de démo `abonne@educa.dev` | `payment` (`SubscriptionController`, `PaymentService`, passerelles), `enrollment`, `feature/subscription`, `course-detail`, `my-invoices` | fait | 2026-10-20 |
| E.38 | Abonnement mis en avant : encadré « Tous les cours en illimité » sur l'accueil (prix et durée lus depuis `GET /subscription`), carte « Abonnement » dans le tableau de bord du compte (verte si actif, avec la date de fin) ; nombre d'apprenants gardé sur une ligne à côté d'un prix barré | `feature/home`, `feature/account/account-overview`, `shared/course-card` | fait | 2026-10-20 |
| E.39 | Revenus d'abonnement répartis entre les formateurs : chaque pass est partagé à parts égales entre les cours suivis grâce à lui (inscription avant la fin du pass), parts arrondies au centime inférieur ; lignes « Abonnement » dans les ventes du formateur et total « Dont abonnements » | `payment` (`SubscriptionUsageProvider`, `PaymentService.instructorSales`), `enrollment`, `instructor-sales`, `instructor-overview` | fait | 2026-10-22 |
| E.40 | Prix de l'abonnement porté à 39,99 € par mois (pass de 30 jours) | `application.yml`, `PaymentService`, `feature/subscription` | fait | 2026-10-22 |
| E.41 | Tableau de bord admin : indicateur « Abonnés actifs » (abonnés dont l'accès court encore) avec le montant encaissé en abonnements (`GET /admin/stats` → `subscriptions`) | `PaymentService.subscriptionStats`, `admin`, `admin-overview` | fait | 2026-10-22 |
| E.42 | Trois formateurs de démo de plus, avec titre, biographie et pays : Claire Dubois (`claire@`, HTML/CSS, design UI/UX), Ousmane Diallo (`ousmane@`, marketing digital, gestion de projet agile, Excel), Emma Janssens (`emma@`, anglais professionnel, cybersécurité) ; Karim garde la programmation (Python, Git, SQL, algorithmique, Java) ; cours déjà créés au nom de Karim réattribués au démarrage | `DevDataInitializer` | fait | 2026-10-22 |
| E.43 | Accueil public : la carte d'illustration « Votre progression » (chiffres en dur) retirée du bandeau ; carte réelle dans le tableau de bord `/account` (progression moyenne + barre, moyenne des contrôles et de l'examen final sur les cours certifiés, badge « Certificat obtenu ») ; sections de l'accueil réordonnées (cours, atouts, étapes), lien « Créer un compte » sous les cours et bandeau final « Prêt à commencer ? » retirés ; logo à l'extrême gauche de l'en-tête | [x] |
| E.44 | Nom affiché de la plateforme : **Ganndal → Omnia** — en-tête, pied de page, connexion/inscription, titre de l'onglet, textes FR/EN/DE/NL, certificat et facture PDF, libellé Stripe de l'abonnement, chatbot et générateur de quiz, Swagger, README. Mêmes exceptions que E.28 (`EDUCA-`, `@educa.dev`, `com.educa`, bases, nom du dépôt GitHub) | [x] |
| E.45 | Admin → Utilisateurs : lien « Corbeille » dans l'en-tête de la liste. Un bouton « Supprimer définitivement » a été essayé puis retiré à la demande de l'utilisatrice : la suppression définitive d'un compte reste dans la corbeille uniquement | [x] |
| E.46 | Admin → Avis : lien « 🗑 Corbeille » dans l'en-tête ; la corbeille admin s'ouvre sur l'onglet demandé (`?tab=users|reviews`, cours par défaut) — liens Utilisateurs, Cours et Avis (certificats et langues : rien ne va à la corbeille) | [x] |
| E.47 | Back-office (espace admin) : tiroir de navigation à gauche — `drawer-layout` gagne une entrée `side` (`right` par défaut pour compte et formateur, `left` pour l'admin), y compris le tiroir escamotable sur mobile | [x] |
| E.48 | Inscription formateur : case « Je veux enseigner » à l'inscription → compte apprenant + demande de rôle (`users.instructor_requested_at`, `V20__instructor_requests.sql`) ; admin : filtre « Demandes formateur », badge, boutons Accepter (`POST /admin/users/{id}/instructor-request/approve` → rôle INSTRUCTOR ajouté, LEARNER gardé) / Refuser (`…/reject`, `409` si aucune demande), demandes en tête de liste, lien depuis le tableau de bord admin (`instructorRequests` dans `GET /admin/stats`) ; un changement de rôle manuel vers formateur/admin solde la demande ; encart « demande en attente » dans `/account` | [x] |
| E.49 | Demandes formateur refondues : table `instructor_requests` (`V21`, motivation, état PENDING/APPROVED/REJECTED, motif de refus, historique ; reprise des demandes `V20` puis suppression de la colonne) ; « Devenir formateur » dans `/account` (`GET/POST /me/instructor-request`, une demande en attente à la fois, nouvelle demande possible après un refus) ; page admin « Demandes formateur » avec pastille du nombre en attente dans le menu (`GET /admin/instructor-requests?status=`, `/count`, `POST /{id}/approve`, `POST /{id}/reject` motif obligatoire) — retirée de la liste des utilisateurs ; nouveau module `notification` (`notifications`, `GET /me/notifications`, `POST /{id}/read`, `/read-all`) + cloche dans l'en-tête ; le candidat est notifié (acceptation : session rafraîchie au clic → espace formateur sans reconnexion ; refus : motif affiché) | [x] |
| E.50 | Candidature formateur complète : à l'inscription, « Je veux enseigner » ouvre une 2e étape (motivation + dernier diplôme + CV + pièce d'identité, tous obligatoires, 10 Mo max, type réel vérifié par Tika : PDF/image, Word aussi pour le CV) ; même formulaire dans « Devenir formateur » (`shared/instructor-application`) ; `POST /me/instructor-request` en multipart, table `instructor_request_documents` (`V22`) ; téléchargement admin `GET /admin/instructor-requests/{id}/documents/{docId}` (pièce jointe, nosniff) ; notification des admins au dépôt ; **email** au candidat après la décision (module `notification` : `EmailService` + SMTP `educa.mail.*`/`MAIL_*`, repli journal sans `MAIL_HOST`, envoi après commit, textes FR/EN/DE/NL dans `messages*.properties`) ; `wantsToTeach` retiré de `POST /auth/register` | [x] |
| E.51 | Suivi de la candidature formateur dans le **Profil** (`/account/profile`) : état (en attente / acceptée / refusée + motif), dates, pièces envoyées ; après un refus, formulaire **prérempli** (motivation reprise, pièces déjà envoyées gardées sauf remplacement) et bouton « Renvoyer ma demande » — le serveur reprend les pièces non renvoyées de la demande refusée (même fichier stocké, nouvelle ligne). Tableau de bord : lien vers le profil. Liens de la notification et de l'email de refus → profil | [x] |
| E.52 | **Validation des cours par l'administration** : `courses.review_status` DRAFT/PENDING/APPROVED/REJECTED + motif + dates (`V23`, cours déjà publiés → APPROVED) ; le formateur **soumet** (`POST /courses/{id}/submit-review`, ≥ 1 chapitre), ne peut publier qu'un cours validé (`409` sinon) ; admins notifiés ; page admin « Cours à valider » (pastille, aperçu, Valider = publication / Refuser avec motif : `/admin/course-reviews`) ; formateur notifié + email ; motif affiché dans « Mes cours » et dans un bandeau de l'éditeur, correction puis **resoumission**. Un admin publie directement. Réglage `educa.courses.review-required` (`COURSE_REVIEW_REQUIRED`, `true`, désactivé seulement dans le profil de test hors `CourseReviewTest`). Notifications : champ `subject` (titre du cours) | [x] |
| E.53 | **Recherche de cours dans l'en-tête** (`core/layout/course-search`), sur toutes les pages : suggestions pendant la saisie (dès 2 lettres), clavier, Entrée → `/catalog?q=` ; la page d'un cours se recharge quand on passe d'un cours à un autre | [x] |
| E.54 | **Nouveau catalogue de démo** : 16 cours originaux remplacent les anciens, chacun avec photo de couverture (Unsplash), présentation complète, contrôles, examen et avis ; textes sortis du code Java vers `resources/demo/courses.json` | [x] |
| E.55 | **Réglages du compte** dans `/account` : photo, sécurité (mot de passe, déconnexion des autres appareils), abonnements, modes de paiement, confidentialité, préférences de notification, clôture du compte ; page de **profil public** `/users/:id` | [x] |
| E.56 | **Panier** : ajout depuis les cartes et la page d'un cours, compteur dans l'en-tête, page `/cart` ouverte aux visiteurs, paiement de plusieurs cours en une fois (`POST /cart/checkout`), une facture par cours | [x] |
| E.57 | **Assistant pédagogique propulsé par l'IA** : page `/assistant` (conseils et orientation + une conversation par cours suivi), questions toutes prêtes, réponses mises en forme, bouton flottant (absent pendant les quiz), présentation sur l'accueil ; `V28` | [x] |
| E.58 | **Retrait d'Orange Money** : paiement par carte avec Stripe uniquement (P.5 abandonné) | [x] |

**Vérifié (dernier état)** : `./mvnw test` → **100/100** (2026-10-04, dont `CourseCardTest` 14, `InstructorSpaceTest` 3, `UserProfileTest` 4, `AdminSpaceTest` 3, `TrashTest` 7), `npm run test:ci` → **27/27**, `scripts/e2e-mvp.mjs` (adapté à la corbeille, non rejoué) → **49/49** (2026-09-29, non rejoué depuis).

**Reste avant la soutenance** : relecture humaine du MCD et de la matrice RBAC (0.7) ; clé Anthropic réelle pour un assistant qui répond vraiment.

---

## Extension — licences école (à partir du 2026-12-25)

Plan détaillé et décisions : `08-module-ecoles.md`.

| # | Étape | Fait |
|---|---|---|
| S.1 | **Modèle et administration** : `V29__schools.sql` ; niveaux scolaires (`GET /grade-levels`, gestion admin) ; formules (Essai, Classe, Établissement, Campus ; modifiables) ; écoles et licences saisies par l'admin (renouvellement sans interruption, suspension, prolongation) ; « Éligible aux écoles » et niveaux dans l'éditeur de cours ; confirmation par l'admin en validant le cours, ou dans la file « Ouvertures aux écoles à confirmer » ; pages admin « Écoles », fiche d'une école, « Formules et niveaux » | [x] |
| S.2 | **Paiement** : `V30` ; page publique « Écoles » (`/for-schools` : atouts, formules, inscription d'une école par un compte connecté, qui devient gestionnaire `SCHOOL_ADMIN`) ; espace « Mon école » (`/my-school` : licence en cours, essai gratuit unique, paiement Stripe d'une formule, historique, coordonnées) ; licence créée à la confirmation du paiement (évènement), facture au nom de l'école dans « Mes achats » ; désignation du gestionnaire par l'admin | [x] |
| S.3 | **Comptes élèves** : `V31` ; création un par un ou import CSV (tout ou rien, erreurs par ligne), identifiant `CODE-MATRICULE` (matricule saisi ou numéro attribué), mot de passe provisoire montré une fois, fiches PDF à imprimer, réinitialisation, changement de niveau, archivage ; places de la licence respectées ; connexion par email ou identifiant, changement de mot de passe obligatoire à la première connexion ; page « Élèves » (`/my-school/students`) | [x] |
| S.4 | **Accès par licence** : `V32` ; page « Mes cours d'école » (`/school-courses`), inscription gratuite aux cours du niveau, verrouillage du contenu si la licence n'est plus active (licence ou école suspendue, élève archivé), compte élève sans achat, avis, profil public, candidature formateur ni clôture ; changement du mot de passe provisoire imposé aussi par l'API (claim `pwc`) | [x] |
| S.5 | **Espace école et part des formateurs** : tableau de bord de l'école sur `/my-school` (élèves, déjà connectés, inscriptions, cours terminés, progression moyenne, certificats ; par niveau et par cours), suivi par élève dans `/my-school/students` (cours suivis, progression, certificats) ; part des formateurs = 50 % de chaque licence payée partagés à parts égales entre les inscriptions faites grâce à elle pendant sa période, visible dans « Mes ventes » (`SchoolLicenseShareProvider`, réglage `educa.schools.instructor-share`) | [x] |
| S.6 | **Clôture** : jeu de démo (`config/DemoSchoolSeeder` : 7 cours ouverts aux écoles, Collège Lumière `LUMIERE` + gestionnaire `ecole@educa.dev`, licence Classe payée, 5 élèves inscrits avec progression), e2e `SCH-01`→`SCH-10` (**66/66**), scénario de soutenance §7, diagrammes `cas-utilisation-ecoles` et `mcd-ecoles` | [x] |
| S.7 | **Gestion des licences et des comptes** (`docs/08-module-ecoles.md` §8) : registre admin des licences (situations, non renouvelées, indicateurs), blocage d'un élève avec motif (déconnexion immédiate, message à la connexion, V35), passation de la gestion, suppression du compte du gestionnaire bloquée tant que l'école est active, transfert de licence validé par l'admin (V36) | [x] |

---

## Extension — témoignages (plan du 2026-12-25)

Plan détaillé : [`09-module-temoignages.md`](09-module-temoignages.md).

| # | Étape | Fait |
|---|---|---|
| T.1 | **Backend : cœur** : `V33` (`testimonials`, `testimonial_invitations`), module `testimonial` (éligibilité par profil, élève refusé, un témoignage par compte, modification → en attente, modération avec motif, mise en avant et ordre, liste publique et note moyenne, auteurs désactivés masqués), notifications + emails FR/EN/DE/NL, compteur `pendingTestimonials` du tableau de bord admin ; `TestimonialTest` 3 | [x] |
| T.2 | **Backend : vidéo et invitations** : `POST`/`DELETE /me/testimonial/video` (MP4/WEBM ≤ 50 Mo, type réel détecté, ajout → en attente), `GET /testimonials/{id}/video` (public si publié, sinon auteur/admin) ; évènements `CertificateIssuedEvent`, `CoursePublishedEvent`, `SchoolLicenseActivatedEvent` → invitation unique (`TESTIMONIAL_INVITE` + email FR/EN/DE/NL), jamais pour un élève ; `TestimonialMediaTest` 3 | [x] |
| T.3 | **Frontend : dépôt et modération** : `core/testimonial` (modèles + `TestimonialApiService`) ; page « Mon témoignage » (`/account/testimonial` : profil, note, texte, langue, consentement, statut et motif de refus, vidéo, retrait ; lien masqué pour un élève) ; bandeau d'invitation sur le tableau de bord du compte (masquable) ; page admin `/admin/testimonials` (filtres statut/profil, vidéo à la demande, publier, refuser/retirer avec motif, mise en avant et ordre, suppression), pastille du menu et ligne « à relire » du tableau de bord admin ; notifications et textes FR/EN/DE/NL ; listes de l'API passées à l'enveloppe `PageResponse` | [x] |
| T.4 | **Affichage et clôture** : `shared/testimonial` (carte : étoiles, texte replié, vidéo à la demande, auteur ; liste : titre, note moyenne, lien), accueil (« Ils nous font confiance », 6 mis en avant + note), page publique `/testimonials` (filtre par profil, 12 par page), « Écoles » (profil École), inscription formateur (profil Formateur, panneau de gauche), lien du pied de page ; démo `config/DemoTestimonialSeeder` (6 publiés dont 3 mis en avant, 1 en attente) ; e2e `TEST-01`→`TEST-08` (**74/74**) ; scénario de soutenance §7 bis ; diagramme `docs/assets/cas-utilisation-temoignages.*` | [x] |

## Suivi global

| Phase | État | Début | Fin |
|---|---|---|---|
| 0 — Cadrage | terminée | 2026-09-08 | 2026-09-08 |
| 1 — Socle technique | terminée — backend + frontend Angular, parcours inscription/connexion validé au navigateur, Swagger UI intégré (1.10, 2026-09-15) | 2026-09-08 | 2026-09-15 |
| 2 — Gestion des formations | terminée — backend (14 tests) + frontend, catalogue/inscription/progression | 2026-09-08 | 2026-09-08 |
| 3 — Évaluation & certification | terminée — backend (18 tests, parcours certificat complet) + frontend | 2026-09-08 | 2026-09-08 |
| 4 — Multilingue & IA (MVP) | terminée — i18n validé au navigateur (FR/EN/AR + RTL au MVP, **FR/EN/DE/NL depuis le 2026-09-28**) ; certificat/facture PDF localisés (4.13, 2026-09-26) ; chatbot (SDK Anthropic + repli) ; réponse IA live en attente d'une clé Anthropic. **Résiduel Should have 4.9 fait le 2026-09-15** : tables `languages`/`course_translations`/`chapter_translations`, gestion admin des langues actives, traductions de contenu de cours par le formateur | 2026-09-08 | 2026-09-15 |
| 5 — Tests & durcissement | terminée — backend 23 tests + frontend 13 ; revue RBAC ; uploads/downloads durcis ; `/security-review` 0 finding | 2026-09-09 | 2026-09-10 |
| 6 — Rédaction finale & soutenance | **terminée** — 6.1→6.6 faites (README + docs 01→07, jeu de démo enrichi, diagrammes `docs/assets/`, vérif E2E API 47/47, stack Docker, relecture UI au navigateur le 2026-09-13 → 3 bugs corrigés, **`docker compose build`+`up` vérifiés le 2026-09-14**) | 2026-09-10 | 2026-09-14 |

## Structure des cours (leçons enrichies, test après la leçon — version allégée)

Plan : `docs/10-structure-des-cours.md` (version allégée retenue le 2026-12-27, décisions D1 à D4).

| # | Tâche | État |
|---|---|---|
| C.1 | Backend : `V34`, supports facultatifs d'une leçon (texte, vidéo, photo, document, exercice), test de leçon, note 40/60 et déverrouillage, soumission, assistant IA | [x] |
| C.2 | Éditeur du formateur et lecteur (supports, exercice corrigé, test de leçon, programme) | [x] |
| C.3 | Démo (photos, exercices, tests sur une partie des leçons), e2e, scénario de soutenance, documentation | [x] |
