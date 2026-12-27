# Structure des cours — plan détaillé

> Demande du 2026-12-27 : **tous les cours** suivent la même structure, inspirée d'Udemy. Décisions prises le
> 2026-12-27 (§9) : tests de leçon **et** contrôles de chapitre, leçon validée par un test réussi, navigation libre,
> exercices non notés. Suivi d'avancement : `03-plan-implementation.md` (C.1 → C.5).

## 1. Structure cible

```
Cours
├── Présentation        titre, sous-titre, description, vidéo de démo, objectifs (« plan d'apprentissage »),
│                       prérequis, public visé, formateur, programme
├── Chapitre 1
│   ├── Leçon 1.1       blocs, dans l'ordre choisi par le formateur :
│   │   │                 texte · vidéo · photo (avec légende) · document · exercice
│   │   └── Test de la leçon 1.1      (test intermédiaire, noté)
│   ├── Leçon 1.2  …  └── Test de la leçon 1.2
│   └── Contrôle du chapitre 1        (bilan du chapitre, noté)
├── Chapitre 2 …
└── Examen final        (déverrouillé quand toutes les leçons et tous les tests sont validés) → certificat
```

Parcours de l'apprenant dans le lecteur (`/courses/:slug/learn`) : leçon 1.1 → test 1.1 → leçon 1.2 → test 1.2 →
contrôle du chapitre 1 → … → examen final → certificat. Navigation libre : toute leçon s'ouvre à tout moment ;
seul l'examen final est verrouillé.

**Supports au choix du formateur** : une leçon contient seulement les blocs que le formateur y ajoute. Il peut
mettre un seul support (par exemple une vidéo) ou en combiner plusieurs (texte + photo + exercice…), dans l'ordre
qu'il veut. Aucun type n'est obligatoire : l'apprenant ne voit que les blocs ajoutés, et rien ne s'affiche pour un
type absent (pas de zone « vidéo » vide, par exemple). Seule règle : une leçon a au moins un bloc pour être soumise.

## 2. Ce qui change par rapport à aujourd'hui

| Aujourd'hui | Demain |
|---|---|
| Chapitre → **contenus** (un contenu = un seul texte, une vidéo ou un document) | Chapitre → **leçons** → **blocs** (plusieurs par leçon, de types différents) |
| Pas de photo ni d'exercice | Blocs **photo** (image + légende) et **exercice** (consigne + correction affichée à la demande) |
| Un **contrôle par chapitre** | Un **test après chaque leçon** **et** le contrôle de fin de chapitre (gardé) |
| Progression = contenus marqués terminés + contrôles tentés | Progression = leçons lues + tests de leçon et contrôles **réussis** (≥ seuil du quiz, 50 % par défaut) |
| Note finale = 40 % moyenne des contrôles + 60 % examen | 40 % = moyenne des meilleurs scores de **tous les tests intermédiaires** (tests de leçon et contrôles de chapitre) + 60 % examen final ; seuil du certificat inchangé |

## 3. Données (migration `V34__lessons_and_blocks.sql`)

- Nouvelle table `lessons` : id, chapter_id, title, position, duration_minutes (facultatif).
- La table `contents` devient la table des **blocs** : `lesson_id` remplace `chapter_id` ; types
  `TEXT`, `VIDEO`, `IMAGE`, `DOCUMENT`, `EXERCISE` ; colonnes ajoutées `caption` (photo), `solution` (exercice).
- `quizzes` : nouveau type `LESSON_TEST` + colonne `lesson_id` ; les contrôles de chapitre (`CONTROL`) restent.
- Progression : `progress` porte sur la **leçon** (`lesson_id`) au lieu du contenu.
- **Reprise des données existantes, dans la migration** : chaque contenu actuel devient une leçon (même titre,
  même position) contenant un bloc ; les contrôles de chapitre restent tels quels ; la progression et les
  tentatives déjà enregistrées sont conservées. Une leçon reprise n'a pas encore de test : le cours reste lisible,
  mais le formateur devra en ajouter avant toute nouvelle soumission. Aucun cours, achat, certificat ou avis n'est perdu.

## 4. Backend (module `course`, `quiz`, `enrollment` — pas de nouveau module)

- API leçons : `POST /chapters/{id}/lessons`, `PATCH`/`DELETE /lessons/{id}`, ordre des leçons.
- API blocs : `POST /lessons/{id}/blocks` (multipart pour vidéo, photo, document), `PATCH`/`DELETE /blocks/{id}`,
  ordre ; `GET /blocks/{id}/file` (photo affichée en ligne, autres fichiers comme aujourd'hui). Photos : PNG, JPEG,
  WEBP, ≤ 5 Mo, type réel vérifié (`FileTypeDetector`).
- `POST /lessons/{id}/complete` (leçon lue) ; le test de la leçon se passe comme un contrôle aujourd'hui.
- Détail du cours : `chapters[].lessons[].blocks[]` + `lessons[].testQuizId`.
- Notation et déverrouillage (`GradingService`, `QuizUnlockService`) : tests de leçon et contrôles de chapitre
  comptent ensemble dans les 40 % ; l'examen final se débloque quand toutes les leçons sont lues et tous ces tests
  réussis.
- **Validation avant soumission** du cours à l'admin : chaque leçon a au moins un bloc et un test, chaque
  chapitre un contrôle, le cours un examen final (sinon `409` avec la liste de ce qui manque).
- Assistant IA : le contexte du cours est construit à partir des blocs texte et exercice.
- Compatibilité : les écoles, abonnements, certificats et ventes lisent toujours un pourcentage de progression :
  rien à changer de leur côté.

## 5. Éditeur du formateur (`course-editor`)

- Arbre **Chapitres → Leçons**, avec ajout, renommage, suppression et réordonnancement.
- Écran d'une leçon : liste de blocs (ajouter texte / vidéo / photo / document / exercice, monter, descendre,
  supprimer, aperçu) et onglet **« Test de la leçon »** (éditeur de quiz actuel, suggestions de questions par l'IA
  comprises).
- Liste de contrôle avant soumission : ce qui manque est affiché en clair.

## 6. Apprenant

- **Présentation** (`/courses/:slug`) : déjà en place, le programme affiche Chapitre → Leçons → Test.
- **Lecteur** : une étape = une leçon complète (tous ses blocs à la suite : texte, vidéo lue sur place, photo avec
  légende, document, exercice avec « Voir la correction ») puis l'étape « Test de la leçon » ; « Terminer et passer
  au test » ; en fin de chapitre, l'étape « Contrôle du chapitre » ; sommaire Chapitre → Leçon → Test → Contrôle
  avec cases cochées (cochée = réussi).

## 7. Démo

Les 16 cours de démo sont réécrits dans `demo/courses.json` : 3 chapitres × 2 leçons, avec des supports
**variés d'une leçon à l'autre** pour montrer le libre choix du formateur (une leçon avec un seul texte, une autre
avec texte + photo, une autre avec texte + exercice corrigé…), et un test de 3 questions par leçon ; un contrôle
par chapitre (les questions actuelles) et un examen final par cours. Les comptes de démo (diplômée, élèves, avis) sont rejoués sur la nouvelle structure.

## 8. Découpage

| Étape | Contenu |
|---|---|
| C.1 | Backend : migration `V34` avec reprise des données, entités, API leçons et blocs, progression par leçon, tests backend |
| C.2 | Backend : tests de leçon, notation 40/60, déverrouillage de l'examen, validation avant soumission, assistant IA |
| C.3 | Éditeur du formateur : chapitres → leçons → blocs, test de chaque leçon |
| C.4 | Présentation et lecteur sur la nouvelle structure (blocs, photo, exercice, tests de leçon) |
| C.5 | Démo réécrite (16 cours), e2e, scénario de soutenance, documentation, MCD et diagramme mis à jour |

## 9. Décisions (prises le 2026-12-27)

- **D1** : on **garde les deux** — test après chaque leçon **et** contrôle de fin de chapitre, puis examen final.
- **D2** : une leçon est validée quand elle est lue **et** son test **réussi** (≥ seuil du quiz, 50 % par défaut,
  réglable) ; même règle pour les contrôles de chapitre.
- **D3** : navigation **libre** dans le lecteur ; seul l'examen final est verrouillé.
- **D4** : exercices **non notés**, correction affichée à la demande ; la note porte sur les tests, les contrôles
  et l'examen.
