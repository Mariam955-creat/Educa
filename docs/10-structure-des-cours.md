# Structure des cours — leçons enrichies (version allégée)

> Demande du 2026-12-27 : tous les cours suivent une structure claire, inspirée d'Udemy. Un premier plan
> (chapitres → leçons → blocs, nouvelle table et reprise des données) a été jugé trop long ; la **version allégée**
> a été retenue le même jour : on garde le modèle actuel et on enrichit la leçon. Décisions D1 à D4 au §8.
> Suivi d'avancement : `03-plan-implementation.md` (C.1 → C.3).

## 1. Structure

```
Cours
├── Présentation        titre, sous-titre, description, vidéo de démo, objectifs (« plan d'apprentissage »),
│                       prérequis, public visé, formateur, programme
├── Chapitre 1
│   ├── Leçon 1.1       supports facultatifs, affichés dans cet ordre :
│   │   │                 vidéo · texte · photo (avec légende) · document · exercice (avec correction)
│   │   └── Test de la leçon 1.1      (facultatif, noté)
│   ├── Leçon 1.2  …
│   └── Contrôle du chapitre 1        (bilan du chapitre, noté)
├── Chapitre 2 …
└── Examen final        (déverrouillé quand les leçons sont lues et les tests validés) → certificat
```

Parcours dans le lecteur (`/courses/:slug/learn`) : leçon 1.1 → test 1.1 → leçon 1.2 → contrôle du chapitre 1 → …
→ examen final → certificat. Navigation libre : seul l'examen final est verrouillé.

**Supports au choix du formateur** : une leçon (ligne de la table `contents`) peut porter un texte, une vidéo,
une photo avec sa légende, un document et un exercice avec sa correction, chacun facultatif. Le formateur en met
un seul ou plusieurs ; l'apprenant ne voit que ceux qui sont remplis. L'ordre d'affichage est fixe. Seule règle :
une leçon a au moins un support pour que le cours puisse être soumis à validation.

## 2. Ce qui change

| Avant | Maintenant |
|---|---|
| Un contenu = un seul texte, **ou** une vidéo, **ou** un document | Une leçon cumule les supports qu'on veut |
| Pas de photo ni d'exercice | Photo (PNG/JPEG/WEBP/GIF ≤ 5 Mo) avec légende ; exercice avec correction affichée à la demande |
| Un contrôle par chapitre | Un test facultatif après chaque leçon, en plus du contrôle de chapitre |
| Examen final : contenus terminés + contrôles **tentés** | Leçons lues + tests de leçon et contrôles **validés** (réussis, ou toutes leurs tentatives utilisées) |
| 40 % = moyenne des contrôles | 40 % = moyenne des meilleurs scores des tests de leçon **et** des contrôles ; 60 % = examen final |

## 3. Données — `V34__lesson_supports_and_tests.sql`

- `contents` : colonnes ajoutées `video_key/name/type`, `image_key/type/caption`, `exercise_body`,
  `exercise_solution`. Les colonnes `file_*` deviennent l'emplacement **document**. Les vidéos déjà
  enregistrées passent dans `video_*` (le fichier stocké ne bouge pas). `type` reste, comme **support
  principal** recalculé (vidéo, sinon document, sinon texte) pour les écrans qui l'affichent.
- `quizzes` : type `LESSON_TEST` + colonne `content_id` (leçon testée, un test au plus par leçon) ; le test est
  aussi rattaché au chapitre de la leçon.
- Aucune donnée déplacée d'une table à l'autre ; progression, tentatives, achats et certificats inchangés.

## 4. Backend (modules `course` et `quiz`)

- `POST /chapters/{id}/contents` et `PUT /contents/{id}` : `type` devient facultatif ; champs ajoutés
  `imageCaption`, `exerciseBody`, `exerciseSolution` (un champ vide retire le support).
- Fichiers d'une leçon : `POST`/`DELETE`/`GET /contents/{id}/video`, `…/document`, `…/image` (type réel vérifié
  par `FileTypeDetector`, réservé au propriétaire ou à l'admin ; lecture par les inscrits). Les routes historiques
  `/contents/{id}/file` restent.
- Test de leçon : `POST /contents/{id}/lesson-test` (`409` s'il existe déjà) ; questions, tentatives et
  suggestions par l'IA comme pour un contrôle. `GET /courses/{id}/quizzes` renvoie `lessonTests`.
- `GET /courses/{id}/grade` : `controls` liste tous les tests intermédiaires avec `type`, `contentId`, `passed`.
- Soumission refusée (`400`) si une leçon n'a aucun support, avec le titre des leçons concernées.
- Assistant IA : le contexte du cours inclut le texte et la consigne d'exercice de chaque leçon.

## 5. Formateur (`course-editor`)

Formulaire d'une leçon en sections facultatives : texte, vidéo, photo + légende, document, exercice + correction ;
bouton « Ajouter un test à cette leçon » qui ouvre l'éditeur de quiz actuel (suggestions IA comprises).

## 6. Apprenant

- Programme (`/courses/:slug`) : leçons et tests de leçon sous chaque chapitre.
- Lecteur : une étape = une leçon (ses supports dans l'ordre fixe, exercice avec « Voir la correction »), puis
  l'étape « Test de la leçon » s'il y en a un ; cases cochées dans le sommaire (cochée = validé).

## 7. Découpage

| Étape | Contenu |
|---|---|
| C.1 | Backend : `V34`, supports d'une leçon, test de leçon, note et déverrouillage, soumission, IA, tests |
| C.2 | Éditeur du formateur et lecteur (supports, exercice, test de leçon, programme) |
| C.3 | Démo (photos, exercices, tests sur une partie des leçons), e2e, scénario, documentation |

## 8. Décisions (2026-12-27)

- **D1** : on garde les deux — test après la leçon (facultatif pour le formateur) **et** contrôle de chapitre.
- **D2** : un test intermédiaire est validé quand il est **réussi** (≥ seuil du quiz, 50 % par défaut) ; pour ne
  jamais bloquer un apprenant, il l'est aussi quand toutes ses tentatives sont utilisées (le score obtenu compte
  dans la note).
- **D3** : navigation libre ; seul l'examen final est verrouillé.
- **D4** : exercices non notés, correction affichée à la demande.
