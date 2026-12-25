# docs/assets — diagrammes exportés

Diagrammes du projet **educa**, sous forme de sources Mermaid (`.mmd`) et d'images générées
(`.svg` vectoriel pour le mémoire, `.png` pour un aperçu rapide / insertion Word).

| Sujet | Source | Images | Doc de référence |
|---|---|---|---|
| Architecture générale | `architecture.mmd` | `architecture.svg`, `architecture.png` | `../02-conception.md` §1 |
| Modèle de données (MCD, périmètre MVP implémenté) | `mcd.mmd` | `mcd.svg`, `mcd.png` | `../02-conception.md` §2–§3 |
| Cas d'utilisation (global, visiteur, apprenant, formateur, administrateur, **écoles**) | `cas-utilisation-*.puml` (PlantUML) | `cas-utilisation-*.svg`, `cas-utilisation-*.png` | `../01-analyse.md` §3, `../08-module-ecoles.md` |
| Tables du module « Écoles » (`V29`→`V32`) | `mcd-ecoles.mmd` | `mcd-ecoles.svg`, `mcd-ecoles.png` | `../08-module-ecoles.md` |

> Le `mcd.mmd` reflète les **19 tables** migrées jusqu'à `V11` (Flyway `V1`→`V11`, régénéré le 2026-09-30) —
> `languages`, `course_translations`, `chapter_translations` et `payments` (achat par cours, factures)
> incluses avec leurs attributs réels ; `courses.price` ajouté, `certificates.pdf_key` retiré (`V10`). Seule
> `chat_messages` reste au stade conception (*Should have*, voir `../02-conception.md` §2) et n'est pas
> dans le schéma.

## Régénérer les images

Prérequis : Node.js + un navigateur Chrome/Chromium installé.

```bash
# fichier de config pointant sur le Chrome du poste (une fois)
cat > puppeteer.json <<'JSON'
{ "executablePath": "C:/Program Files/Google/Chrome/Application/chrome.exe", "args": ["--no-sandbox"] }
JSON

export PUPPETEER_SKIP_DOWNLOAD=1
MMDC="npx -y @mermaid-js/mermaid-cli@11 -p puppeteer.json -t neutral"

$MMDC -i architecture.mmd -o architecture.svg -b transparent
$MMDC -i architecture.mmd -o architecture.png -b white -s 3
$MMDC -i mcd.mmd          -o mcd.svg          -b transparent
$MMDC -i mcd.mmd          -o mcd.png          -b white -s 3
$MMDC -i mcd-ecoles.mmd   -o mcd-ecoles.svg   -b transparent
$MMDC -i mcd-ecoles.mmd   -o mcd-ecoles.png   -b white -s 3
```

Les sources `.mmd` se visualisent aussi directement sur GitHub, dans VS Code
(extension *Markdown Preview Mermaid*) ou sur <https://mermaid.live>.

## Régénérer les diagrammes de cas d'utilisation (PlantUML)

Mermaid n'a pas de diagramme de cas d'utilisation UML : ces diagrammes sont écrits en **PlantUML**
(acteurs, ellipses, héritage, «include»/«extend»). Le moteur de mise en page intégré
(`!pragma layout smetana`) évite d'installer Graphviz ; seul Java est nécessaire.

```bash
# récupérer le jar depuis Maven Central (une fois)
(cd ../../backend && ./mvnw -q dependency:get -Dartifact=net.sourceforge.plantuml:plantuml:1.2024.7)
J=~/.m2/repository/net/sourceforge/plantuml/plantuml/1.2024.7/plantuml-1.2024.7.jar

java -Djava.awt.headless=true -jar $J -charset UTF-8 -tsvg cas-utilisation-*.puml
java -Djava.awt.headless=true -jar $J -charset UTF-8 -tpng -Sdpi=200 cas-utilisation-*.puml
```
