# 08 — Module « Écoles » : licences pour les établissements

> Plan validé le 2026-12-25. Suivi de réalisation : `03-plan-implementation.md` (section « Extension — licences école ») et `04-journal-avancement.md`.

## 1. Objectif

Dans le contexte africain, beaucoup d'apprenants n'ont ni carte bancaire ni moyens de payer un cours. Une **école** souscrit une **licence** annuelle ; elle crée les comptes de ses élèves, qui se connectent avec un **identifiant fourni par l'école** (sans email) et suivent gratuitement les **cours de leur niveau scolaire** tant que la licence est active.

## 2. Concepts

| Concept | Description |
|---|---|
| **École** | Nom, ville, pays, contact, **code court unique** (ex. `LDK`) utilisé dans les identifiants des élèves |
| **Formule** | Offre type (Essai, Classe, Établissement, Campus) : nombre de places, durée, prix. Modifiable par l'admin, sans code |
| **Licence** | École + places + date de début et de fin + prix payé + statut (active, suspendue) + origine (paiement, saisie admin) |
| **Niveau scolaire** | Liste commune gérée par l'admin (6e → Terminale, L1 → L3). Distinct du niveau de difficulté d'un cours (débutant, intermédiaire, avancé) |
| **Élève d'école** | Compte apprenant rattaché à une école, avec un matricule et un niveau |
| **Gestionnaire d'école** | Rôle `SCHOOL_ADMIN` : gère les élèves de son école |

## 3. Formules

Inspirées des offres par place dégressives (Udemy Business, Coursera for Campus) et des essais gratuits (Google Workspace for Education), adaptées au contexte africain.

| Formule | Places | Prix / an | Par élève |
|---|---|---|---|
| Essai | 20 | gratuit, 30 jours | — |
| Classe | jusqu'à 50 | 149 € (≈ 97 700 FCFA) | ≈ 3,00 € |
| Établissement | jusqu'à 200 | 449 € (≈ 294 500 FCFA) | ≈ 2,25 € |
| Campus | jusqu'à 1 000 | 1 490 € (≈ 977 400 FCFA) | ≈ 1,50 € |
| Sur mesure | au-delà | sur devis, licence saisie par l'admin | — |

Formules annuelles (12 mois à partir du paiement), tous niveaux inclus. Paiement **en ligne par Stripe** ; une licence renouvelée avant l'échéance démarre à la fin de la licence en cours. L'admin peut aussi saisir une licence (essai offert, partenariat, virement). Passage à une formule supérieure en cours d'année : version ultérieure.

## 4. Cours ouverts aux écoles

1. Le formateur coche **« Éligible aux écoles »** et propose les niveaux adaptés (éditeur de cours).
2. L'admin **confirme ou corrige** ces niveaux en validant le cours (page « Cours à valider »). Une modification ultérieure par le formateur repasse en attente de confirmation.
3. Seuls les cours publiés, éligibles et confirmés sont proposés aux élèves, selon leur niveau.

## 5. Part des formateurs

50 % du prix de chaque licence forment une enveloppe répartie entre les cours **au prorata des inscriptions** faites grâce à cette licence (affichée dans « Mes ventes », ligne « Licences école »). Répartition selon la progression réelle : piste ultérieure.

## 6. Règles

- Le **compte école** n'accède qu'aux cours de la licence : panier, achat et abonnement y sont refusés. Pour acheter, l'élève crée un compte personnel séparé.
- Pas de création d'élève au-delà des places de la licence (`409`) ; matricule unique dans une école.
- Un gestionnaire ne voit que son école.
- À l'expiration, les cours se verrouillent ; progression et certificats restent acquis.
- Élèves (souvent mineurs) : pas de profil public ni d'avis publics.

## 7. Étapes

| # | Étape | Contenu |
|---|---|---|
| 1 | Modèle et admin | Écoles, formules, licences (saisie admin), niveaux scolaires, « Éligible aux écoles » et niveaux dans l'éditeur, confirmation par l'admin |
| 2 | Paiement | Page « Inscrire mon école », gestionnaire, paiement Stripe d'une formule, activation, facture, essai gratuit |
| 3 | Comptes élèves | Création, import CSV, identifiants, mot de passe provisoire, PDF des identifiants, connexion par identifiant |
| 4 | Accès par licence | Cours du niveau, inscription gratuite, verrouillage à l'expiration, achats bloqués sur le compte école |
| 5 | Espace école et formateurs | Tableau de bord, suivi par niveau et par élève, part des formateurs |
| 6 | Clôture | Démo, traductions, e2e, documentation, diagrammes |

Précisions de l'étape 2 : le gestionnaire est un compte personnel existant (celui qui inscrit l'école, ou celui
que l'admin désigne) ; il garde ses autres rôles. L'essai gratuit est réservé aux écoles qui n'ont encore eu aucune
licence. Une licence payée commence à la fin de la licence en cours.

Précisions de l'étape 3 : identifiant `CODE-MATRICULE` ; sans matricule, l'école reçoit un numéro (0001, 0002…).
Un compte élève n'a pas d'email réel (email technique `…@eleves.omnia.invalid`) : en cas d'oubli, c'est l'école qui
crée un nouveau mot de passe provisoire. L'import CSV est tout ou rien. Le changement de mot de passe à la première
connexion est imposé par l'interface et, depuis l'étape 4, par l'API.

Précisions de l'étape 5 : l'enveloppe d'une licence est partagée à parts égales entre les inscriptions faites grâce
à elle **pendant sa période** (une inscription faite sous la licence précédente compte pour celle-là) ; arrondi au
centime inférieur, la somme ne dépasse jamais l'enveloppe. Les licences gratuites (essai, licence offerte) ne
rapportent rien. Le tableau de bord ne compte que les élèves actifs ; « déjà connectés » = mot de passe provisoire
remplacé.

**État (2026-12-25)** : les six étapes sont faites. Démo : école `LUMIERE` (gestionnaire `ecole@educa.dev`, élèves
`LUMIERE-001` à `LUMIERE-005`, mot de passe `password123`) ; diagrammes `assets/cas-utilisation-ecoles.*` et
`assets/mcd-ecoles.*` ; scénario de soutenance `05-demo-soutenance.md` §7 ; contrôles e2e `SCH-01`→`SCH-10`.

![Cas d'utilisation du module Écoles](assets/cas-utilisation-ecoles.png)

![Tables du module Écoles](assets/mcd-ecoles.png)

Hors périmètre de cette version : comptes enseignants de l'école, mode hors ligne, changement de formule au prorata, répartition selon la progression.


## 8. Gestion des licences et des comptes (après S.6, 2026-12-27)

| Besoin | Fonctionnement | Où |
|---|---|---|
| **Registre des licences** (admin) | Toutes les licences, classées par situation calculée (`LicensePhase`) : en cours, bientôt terminée (≤ 30 jours), à venir, renouvelée, **non renouvelée** (école qui a perdu l'accès), suspendue ; recherche par école ; indicateurs (écoles avec licence, fins sous 30 jours, écoles non renouvelées, places utilisées / vendues, licences payées sur 12 mois) | `GET /admin/licenses?phase=&q=`, `GET /admin/licenses/summary` ; page `/admin/licenses` |
| **Blocage d'un élève** (école) | Motif facultatif, visible seulement par l'école ; l'élève **garde sa place et sa progression** (contrairement à l'archivage, qui libère la place) ; ses sessions sont fermées tout de suite (refresh tokens révoqués + `security/AccessRevocations` refuse les jetons d'accès émis avant le blocage) ; à la connexion, avec le bon mot de passe : `403` `SCHOOL_ACCOUNT_SUSPENDED` (ou `SCHOOL_ACCOUNT_ARCHIVED`) + nom de l'école → « Ton compte a été suspendu par ton école (…). Contacte ton école. » | `PATCH /me/school/students/{id}` `{suspended, suspensionReason}` (V35) ; interface `user/ManagedAccountLock` implémentée par `school/SchoolStudentLock` |
| **Passation** (gestionnaire) | La gestion de l'école passe à un autre compte existant (confirmé par le mot de passe) ; licence, élèves et factures restent à l'école ; l'ancien gestionnaire perd le rôle `SCHOOL_ADMIN` (aussi quand l'admin change le gestionnaire) ; notification `SCHOOL_HANDOVER` | `POST /me/school/handover` ; carte « Passation et transfert » de `/my-school` |
| **Suppression du compte du gestionnaire** | Refusée (`409`) tant que son école a une licence non terminée ou des élèves actifs : passation ou transfert d'abord | `user/AccountClosureGuard` implémentée par `school/SchoolManagerClosureGuard` |
| **Transfert de licence** (école qui arrête) | Le gestionnaire demande le transfert de sa licence en cours (pas un essai) vers une autre école, par son code ; une seule demande en attente ; **l'admin valide** (contre la revente) : la licence d'origine s'arrête, l'école destinataire reçoit une licence `TRANSFER` (mêmes places, jusqu'à la même date, prix 0 — pas de nouveau chiffre d'affaires), les élèves de l'école d'origine sont archivés ; refus avec motif ; notifications aux deux gestionnaires | `GET/POST/DELETE /me/school/license-transfer`, `GET /admin/license-transfers`, `POST …/{id}/approve`, `POST …/{id}/reject` (V36) ; demandes en attente en tête de `/admin/licenses` |

Tests : `SchoolStudentTest` (blocage), `SchoolAdminTest` (registre), `SchoolHandoverTransferTest` 3.
