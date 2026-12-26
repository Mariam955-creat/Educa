# Omnia

> Nom de code du dépôt : `educa`.

Plateforme e-learning — Projet de Fin d'Études.

Trois rôles (**apprenant**, **formateur**, **administrateur**). Parcours cœur :
un formateur publie des formations (cours → chapitres → contenus), un **contrôle** par chapitre et un **examen final** par cours ;
un apprenant s'inscrit, apprend à son rythme, atteint 100 % de progression, débloque et passe l'examen final.
**Note finale pondérée = 40 % moyenne des contrôles + 60 % examen final** ; au-dessus du seuil du cours (défaut 70 %), un **certificat PDF vérifiable** est délivré.
Volets différenciants : **interface multilingue FR / EN / DE / NL** et **chatbot pédagogique** (API Claude / Anthropic).

Dépôt : https://github.com/Mariam955-creat/Educa

---

## Stack

| Couche | Techno |
|---|---|
| Frontend | Angular 19.2 (standalone) + TypeScript, i18n `@ngx-translate` (FR/EN/DE/NL) |
| Backend | Java 25 + Spring Boot 4.1.1 (Maven), API REST `/api/v1` sur le port **8081** |
| Persistance | PostgreSQL + Spring Data JPA, migrations Flyway |
| BDD (dev) | PostgreSQL installé en local + pgAdmin (pas de Docker pour l'instant) |
| Auth | Spring Security + JWT (access + refresh haché, rotation), BCrypt, RBAC `@PreAuthorize` |
| Fichiers | Module `storage` — système de fichiers local en dev, S3-compatible en cible |
| PDF | openhtmltopdf (gabarit HTML → certificat A4 paysage) |
| IA | SDK officiel `com.anthropic:anthropic-java`, isolé dans `com.educa.backend.ai`, repli `degraded` si clé absente |
| Déploiement | `docker-compose.yml` (backend + frontend/nginx + PostgreSQL) — **build et démarrage vérifiés**, voir [`docs/07-deploiement.md`](docs/07-deploiement.md). En dev : PostgreSQL local, pas de Docker |

> Le détail et la justification des choix : [`docs/02-conception.md`](docs/02-conception.md) §8.

---

## Structure du dépôt

```
backend/            API Spring Boot (Maven) — package-by-feature : user, course, enrollment, quiz, certificate, storage, ai (+ common, security)
frontend/           Application Angular — core/ (transverses) + feature/ (un dossier par domaine)
docs/               Analyse, conception, plan d'implémentation, journal, démo, vérification, déploiement
scripts/            e2e-mvp.mjs — vérification bout-en-bout du parcours MVP contre l'API
docker-compose.yml  Stack de déploiement (backend + frontend/nginx + PostgreSQL)
CLAUDE.md           Contexte condensé du projet (à lire en premier)
```

---

## Documentation

| Fichier | Contenu |
|---|---|
| [`docs/01-analyse.md`](docs/01-analyse.md) | Contexte, personas, user stories, exigences, risques |
| [`docs/02-conception.md`](docs/02-conception.md) | Architecture, MCD, schéma BDD, API, sécurité, i18n, IA, wireframes |
| [`docs/03-plan-implementation.md`](docs/03-plan-implementation.md) | Tableau de bord : checklist des phases 0 → 6 |
| [`docs/04-journal-avancement.md`](docs/04-journal-avancement.md) | Journal daté par session de travail |
| [`docs/05-demo-soutenance.md`](docs/05-demo-soutenance.md) | Scénario de démonstration pas à pas pour la soutenance |
| [`docs/06-verification-mvp.md`](docs/06-verification-mvp.md) | Vérification bout-en-bout du périmètre MVP (résultats + couverture) |
| [`docs/07-deploiement.md`](docs/07-deploiement.md) | Déploiement Docker (local + cloud) |
| [`docs/assets/`](docs/assets/) | Diagrammes exportés (architecture, MCD) — sources Mermaid + SVG/PNG |

---

## Démarrage (développement)

### Prérequis
- JDK 25
- Node.js (poste en 24.12 → Angular CLI 19.2 ; ne pas passer à Angular 20+ tant que Node < 24.15)
- PostgreSQL installé localement (port 5432) + pgAdmin
- Créer, via pgAdmin, les bases `educa` (dev) et `educa_test` (tests)

### Configuration
```bash
cp .env.example .env      # renseigner au minimum POSTGRES_PASSWORD (mot de passe local actuel : change-me)
                          # ANTHROPIC_API_KEY reste un placeholder → le chatbot répond en mode "degraded"
```

### Backend
```bash
cd backend
./mvnw spring-boot:run    # http://localhost:8081/api/v1  — profil dev, données de démo seedées
./mvnw test               # profil test → base educa_test (56 tests)
```

### Frontend
```bash
cd frontend
npm install
npm start                 # http://localhost:4200
npm run build             # build de production
npm run test:ci           # Karma headless (13 tests)
```

### Vérification bout-en-bout

Backend lancé (profil `dev`), puis :

```bash
node scripts/e2e-mvp.mjs   # rejoue tout le parcours contre l'API — 74 contrôles (E2E_BASE pour une autre adresse)
```

### Comptes de démonstration (profil `dev`)

| Rôle | Email | Mot de passe |
|---|---|---|
| Administrateur | `admin@educa.dev` | `password123` |
| Formateur | `formateur@educa.dev` | `password123` |
| Apprenant | `apprenant@educa.dev` | `password123` |
| Apprenant (déjà certifié) | `diplome@educa.dev` | `password123` |
| Gestionnaire d'école | `ecole@educa.dev` | `password123` |
| Élève (Collège Lumière, 3e) | identifiant `LUMIERE-001` | `password123` |

Seize cours publiés et payants sont seedés, chacun avec une photo de couverture, 3 chapitres, 6 leçons, un contrôle par chapitre, un examen final et des avis : Python : apprendre à programmer par la pratique (39,99 €, en promotion à 9,99 €) ; Développement web : HTML, CSS et JavaScript (39,99 €, en promotion à 9,99 €) ; Intelligence artificielle : comprendre et utiliser l'IA générative (34,99 €, en promotion à 8,99 €) ; Design UI/UX : concevoir une interface de A à Z (39,99 €, en promotion à 9,99 €) ; SQL et analyse de données : de la requête au tableau de bord (34,99 €, en promotion à 8,99 €) ; Marketing digital : trouver ses premiers clients (34,99 €, en promotion à 8,99 €) ; Photographie : maîtriser son appareil et la lumière (24,99 €) ; Gestion de projet agile : Scrum et Kanban (39,99 €, en promotion à 9,99 €) ; Anglais professionnel : réunions, e-mails et présentations (29,99 €) ; Excel : tableaux, formules et graphiques pour le travail (29,99 €, en promotion à 7,99 €) ; Cybersécurité : protéger ses comptes et ses données (19,99 €) ; Git et GitHub : travailler en équipe sur du code (24,99 €) ; Réseaux informatiques : comprendre et dépanner (34,99 €, en promotion à 8,99 €) ; Espagnol débutant : se débrouiller en voyage (24,99 €) ; Budget personnel : reprendre le contrôle de son argent (19,99 €) ; Prise de parole en public : convaincre avec assurance (29,99 €, en promotion à 7,99 €). Textes : `backend/src/main/resources/demo/courses.json` ; photos Unsplash : `demo/covers/` (crédits dans `CREDITS.md`). Le compte `diplome@educa.dev` a déjà acheté et suivi « Git et GitHub : travailler en équipe sur du code » de bout en bout : son certificat est disponible dans « Mes certificats » et vérifiable sur `/verify/<code>`.

**Licences école** (démo) : le « Collège Lumière de Dakar » (code `LUMIERE`) a une licence « Classe » (50 places,
un an, 149 €) et cinq élèves de 3e, seconde et terminale (`LUMIERE-001` à `LUMIERE-005`) déjà inscrits à des cours
ouverts aux écoles ; `LUMIERE-004` doit encore changer son mot de passe provisoire. Sept cours sont ouverts aux
écoles (Python, Développement web, Cybersécurité, Excel, Espagnol, Budget, Anglais). Détail : `docs/08-module-ecoles.md`.

---

## Déploiement (Docker)

```bash
cp .env.docker.example .env        # renseigner POSTGRES_PASSWORD + JWT_SECRET
docker compose up -d --build       # backend + frontend/nginx + PostgreSQL
# → http://localhost:8080
```

Détail (cloud, base managée, TLS, données de démo) : [`docs/07-deploiement.md`](docs/07-deploiement.md).

---

## État d'avancement

**Phases 0 → 6 terminées** — plan d'implémentation complet. Relecture visuelle au navigateur faite le 2026-09-13 (voir [`docs/06-verification-mvp.md`](docs/06-verification-mvp.md) §4) ; déploiement Docker (`docker compose build` + `up`) vérifié le 2026-09-14 (voir [`docs/07-deploiement.md`](docs/07-deploiement.md)).
Suivi détaillé : [`docs/03-plan-implementation.md`](docs/03-plan-implementation.md) et [`docs/04-journal-avancement.md`](docs/04-journal-avancement.md).

Résiduel connu (hors périmètre MVP) : clé Anthropic réelle pour le chatbot live.

Documentation API interactive (Swagger UI, profil `dev`) : `http://localhost:8081/swagger-ui.html` (spec JSON sur `/v3/api-docs`) — désactivée en profil `prod`.
