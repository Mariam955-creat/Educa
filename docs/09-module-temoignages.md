# Module « Témoignages » — plan détaillé

> Plan validé le 2026-12-25 (conditions pour témoigner, modération obligatoire, note obligatoire, quatre
> emplacements, vidéo et invitation dès cette version). Suivi d'avancement : `03-plan-implementation.md` (T.1 → T.4).
> **Statut : module terminé le 2026-12-26** (T.1 → T.4). Diagramme : `docs/assets/cas-utilisation-temoignages.{puml,svg,png}`.

## 1. Objectif

Montrer aux visiteurs des témoignages **sur la plateforme Omnia elle-même** (« grâce à Omnia, j'ai obtenu mon
certificat et trouvé un stage »), écrits par de vrais utilisateurs et validés par l'admin. À ne pas confondre avec
les **avis sur un cours** (module `rating`), qui restent inchangés.

## 2. Qui peut témoigner

Seuls les comptes qui ont réellement utilisé la plateforme (vérifié par le serveur, jamais par l'interface) :

| Profil affiché | Condition |
|---|---|
| Apprenant | au moins un cours terminé (100 %) ou un certificat |
| Formateur | au moins un cours publié |
| École | gestionnaire d'une école ayant eu au moins une licence (essai compris) |

- **Élèves d'école exclus** (comptes gérés, souvent mineurs) : `403`, même règle que pour les avis et le profil public.
- Comptes désactivés ou supprimés : ne peuvent pas témoigner, et leur témoignage n'est plus affiché.
- Un compte qui remplit plusieurs conditions **choisit son profil** parmi ceux auxquels il a droit (par exemple
  un formateur qui est aussi apprenant certifié).
- **Un seul témoignage par compte.**

## 3. Contenu d'un témoignage

| Champ | Règle |
|---|---|
| Profil | parmi les profils autorisés (§2) |
| Texte | **obligatoire**, 30 à 600 caractères, texte brut (aucun HTML) |
| Note | **obligatoire**, 1 à 5 étoiles |
| Langue | celle de l'interface au moment du dépôt (modifiable : fr, en, de, nl) |
| Vidéo | **facultative** : MP4 ou WEBM, 50 Mo maximum (environ une minute), type réel détecté sur le contenu (Tika), comme la vidéo de démo d'un cours |
| Consentement | **obligatoire** : « J'accepte que ce témoignage soit publié avec mon nom et ma photo » (date enregistrée) |

Affiché avec le témoignage, **lu au moment de l'affichage** (un changement de profil se reflète aussitôt) : nom,
photo ou initiales, titre du profil (« Développeuse junior »), pays, badge du profil, nom de l'école pour un
gestionnaire. Jamais d'email ni de téléphone.

## 4. Cycle de vie et modération

```
(aucun) ──dépôt──▶ EN ATTENTE ──validé──▶ PUBLIÉ
                      │  ▲                  │
                 refusé│  │modification      │retiré par l'admin (motif)
                      ▼  │                  ▼
                    REFUSÉ ◀────────────────┘
```

- **Modification** (texte, note, vidéo…) : le témoignage repasse **en attente** et disparaît du public jusqu'à
  la nouvelle validation (règle simple : jamais de contenu public non relu).
- **Retrait par son auteur** : suppression définitive (vidéo comprise). Il peut en déposer un nouveau.
- **Admin** : valider, refuser avec un motif (obligatoire), retirer un témoignage publié (motif), supprimer
  définitivement, **mettre en avant** et fixer l'**ordre** des témoignages mis en avant.
- **Notifications** (cloche) et **emails** (si l'utilisateur les accepte), FR/EN/DE/NL :
  - aux admins : nouveau témoignage à valider ;
  - à l'auteur : témoignage publié, ou refusé/retiré avec le motif.
- Indicateur « Témoignages à valider » dans le tableau de bord admin.

## 5. Invitation à témoigner

Une invitation, **une seule fois par compte**, au moment où il devient éligible :

| Évènement | Profil invité |
|---|---|
| Premier certificat obtenu | Apprenant |
| Premier cours validé et publié | Formateur |
| Première licence activée (essai, paiement ou licence saisie par l'admin) | École |

- Notification « Partage ton expérience » + email, avec un lien vers « Mon témoignage ».
- Rien si le compte a déjà un témoignage, est un élève d'école, ou a déjà été invité.
- Techniquement : les modules `certificate`, `course` et `school` publient un évènement après validation de la
  transaction (`CertificateIssuedEvent`, `CoursePublishedEvent`, `SchoolLicenseActivatedEvent`) ; le module
  `testimonial` l'écoute. Ces modules ne dépendent donc pas de `testimonial` (pas de cycle).
- Dans « Mon compte », tant qu'un compte éligible n'a pas de témoignage, un encart l'invite aussi à témoigner.

## 6. Affichage public

| Emplacement | Contenu |
|---|---|
| Accueil (visiteurs), section « Ils nous font confiance » | jusqu'à 6 témoignages **mis en avant**, dans l'ordre choisi, + note moyenne (« 4,8/5 sur 23 témoignages ») et lien « Voir tous les témoignages » |
| Page `/testimonials` (publique) | tous les témoignages publiés, filtre par profil (Tous, Apprenants, Formateurs, Écoles), 12 par page |
| Page « Écoles » (`/for-schools`) | témoignages du profil École (3 maximum) |
| Inscription formateur (`/register?teach=1`) | témoignages du profil Formateur (3 maximum) |

- **Langue** : les témoignages rédigés dans la langue de l'interface d'abord, puis les autres (pas de traduction
  automatique).
- **Carte de témoignage** (`shared/testimonial-card`) : guillemet décoratif, étoiles, texte (replié au-delà de
  4 lignes, « Lire la suite »), auteur (avatar, nom, titre, pays, badge) ; si une vidéo existe, un bouton ▶
  ouvre le lecteur (`controls`, `preload="metadata"`, jamais de lecture automatique). Le texte reste obligatoire :
  il sert aussi de résumé pour qui ne peut pas regarder la vidéo.

## 7. Technique

### Backend — nouveau module `com.educa.backend.testimonial`

Migration `V33__testimonials.sql` :

```
testimonials
  id, user_id (UNIQUE, FK users ON DELETE CASCADE), audience (LEARNER | INSTRUCTOR | SCHOOL),
  body (VARCHAR 600), stars (SMALLINT 1..5), language (VARCHAR 2), consent_at,
  video_key, video_type, status (PENDING | APPROVED | REJECTED), rejection_reason,
  featured (BOOLEAN), position (INT), created_at, updated_at, reviewed_at, reviewed_by
testimonial_invitations
  user_id (PK, FK users ON DELETE CASCADE), audience, sent_at
```

Dépendances : `testimonial` → `user` (profil public, comptes gérés, admins), `enrollment` et `certificate`
(apprenant), `course` (formateur), `school` (gestionnaire, nom de l'école), `notification`, `storage`. Aucun
module ne dépend de `testimonial`.

| Méthode | Route | Accès | Rôle |
|---|---|---|---|
| GET | `/testimonials?audience=&featured=&page=` | public | témoignages publiés, langue de l'interface d'abord |
| GET | `/testimonials/summary` | public | note moyenne et nombre |
| GET | `/testimonials/{id}/video` | public si publié ; auteur et admin sinon | vidéo (`inline`, `nosniff`) |
| GET | `/me/testimonial` | connecté | mon témoignage, profils autorisés, éligibilité |
| PUT | `/me/testimonial` | connecté éligible | créer ou modifier (→ en attente) |
| DELETE | `/me/testimonial` | connecté | retirer |
| POST/DELETE | `/me/testimonial/video` | connecté | ajouter ou remplacer / supprimer la vidéo (→ en attente) |
| GET | `/admin/testimonials?status=&audience=` | ADMIN | file de modération |
| POST | `/admin/testimonials/{id}/approve` | ADMIN | publier |
| POST | `/admin/testimonials/{id}/reject` | ADMIN | refuser ou retirer, motif obligatoire |
| PATCH | `/admin/testimonials/{id}` | ADMIN | mise en avant, ordre |
| DELETE | `/admin/testimonials/{id}` | ADMIN | suppression définitive |

Codes : `403` non éligible ou élève d'école ; `400` texte, note, profil ou consentement invalides ; `413`/`415`
vidéo ; `404` témoignage inexistant ou non publié.

### Frontend

- `core/testimonial/TestimonialApiService` + modèles.
- `shared/testimonial-card` (carte), `shared/testimonial-list` (bloc réutilisé par l'accueil, « Écoles » et
  l'inscription formateur).
- « Mon compte » → section **Mon témoignage** (`/account/testimonial`) : choix du profil, étoiles, texte avec
  compteur, langue, vidéo (envoi, aperçu, suppression), consentement, état (en attente, publié, refusé + motif),
  retrait. Encart d'invitation dans le tableau de bord du compte.
- Admin → page **Témoignages** (`/admin/testimonials`) : onglets En attente / Publiés / Refusés, aperçu (texte et
  vidéo), valider, refuser avec motif, mettre en avant, ordre, supprimer ; compteur dans le tableau de bord admin.
- Page publique `/testimonials` ; section dans `catalog-extras` (accueil), `/for-schools` et `/register?teach=1`.
- Textes FR/EN/DE/NL ; nouveaux types de notification traduits dans la cloche.

### Démo (`DevDataInitializer`)

Six témoignages publiés (apprenants auteurs d'avis, `diplome@`, formatrice `claire@`, gestionnaire `ecole@`),
dont trois mis en avant, dans plusieurs langues, et un témoignage en attente pour montrer la modération.
Pas de vidéo de démo, sauf si une courte vidéo libre de droits est fournie.

## 8. Tests

- **Backend** : éligibilité par profil (refus sans cours terminé, sans cours publié, sans licence) ; élève d'école
  `403` ; un seul témoignage ; validation des champs et du consentement ; seuls les publiés en public ; une
  modification repasse en attente ; modération (motif obligatoire), mise en avant et ordre ; vidéo (type réel,
  taille, accès avant publication) ; invitation unique après le premier certificat ; notifications.
- **Frontend** : formulaire « Mon témoignage » (validation, consentement), carte de témoignage.
- **E2E** : contrôles `TEST-01` → `TEST-08` dans `scripts/e2e-mvp.mjs` (dépôt, refus d'un élève, modération,
  affichage public).

## 9. Étapes

| # | Étape | Contenu |
|---|---|---|
| T.1 | Backend : cœur | `V33`, module, éligibilité, dépôt/modification/retrait, modération, mise en avant, affichage public, notifications et emails, tests |
| T.2 | Backend : vidéo et invitations | envoi et lecture de la vidéo, évènements des modules `certificate`/`course`/`school`, invitation unique, tests |
| T.3 | Frontend : dépôt et modération | « Mon témoignage », encart d'invitation, page admin, compteur admin |
| T.4 | Affichage et clôture | carte et liste partagées, accueil, `/testimonials`, « Écoles », inscription formateur, démo, e2e, scénario de soutenance, documentation, diagramme de cas d'utilisation |

## 10. Hors périmètre

Traduction automatique des témoignages, réponses publiques de l'équipe, « j'aime » sur les témoignages,
sous-titres des vidéos.
