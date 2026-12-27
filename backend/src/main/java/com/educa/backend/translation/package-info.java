/**
 * Module <b>translation</b> — traduction automatique (DeepL) des contenus saisis en base (cours, leçons, témoignages…)
 * vers les langues de l'interface. Sans dépendance métier : les modules lui confient leurs textes et relisent les
 * traductions. Une traduction est faite une fois, gardée en base, refaite si le texte d'origine change.
 * Sans clé DeepL, rien n'est traduit et l'original s'affiche (repli {@link DisabledTranslator}).
 */
package com.educa.backend.translation;
