package com.educa.backend.school;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Lecture du fichier d'import des élèves : en-tête obligatoire (« nom ; niveau ; matricule », matricule facultatif,
 * ordre libre, libellés FR/EN/DE/NL), séparateur « ; », « , » ou tabulation détecté sur l'en-tête, champs entre
 * guillemets acceptés. Les lignes vides sont ignorées.
 */
final class StudentCsvParser {

    /** Ligne lue : numéro dans le fichier (l'en-tête est la ligne 1), nom, niveau, matricule ({@code null} si vide). */
    record Row(int line, String fullName, String level, String matricule) {
    }

    static final class CsvException extends RuntimeException {
        CsvException(String message) {
            super(message);
        }
    }

    private StudentCsvParser() {
    }

    static List<Row> parse(byte[] content) {
        String text = new String(content, StandardCharsets.UTF_8);
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1); // BOM ajouté par Excel
        }
        String[] lines = text.split("\\r?\\n|\\r");
        int headerIndex = 0;
        while (headerIndex < lines.length && lines[headerIndex].isBlank()) {
            headerIndex++;
        }
        if (headerIndex == lines.length) {
            throw new CsvException("Le fichier est vide");
        }
        char separator = detectSeparator(lines[headerIndex]);
        List<String> header = split(lines[headerIndex], separator);
        int name = column(header, "nom", "name", "nomcomplet", "fullname", "eleve", "student", "naam", "schuler");
        int level = column(header, "niveau", "level", "classe", "class", "grade", "stufe", "klasse", "niveaux");
        int matricule = column(header, "matricule", "id", "numero", "number", "studentnumber", "nummer", "identifiant");
        if (name < 0 || level < 0) {
            throw new CsvException("En-tête attendu : nom;niveau;matricule (le matricule est facultatif)");
        }
        List<Row> rows = new ArrayList<>();
        for (int i = headerIndex + 1; i < lines.length; i++) {
            if (lines[i].isBlank()) {
                continue;
            }
            List<String> cells = split(lines[i], separator);
            rows.add(new Row(i + 1, cell(cells, name), cell(cells, level), blankToNull(cell(cells, matricule))));
        }
        return rows;
    }

    /** Comparaison sans accents, espaces, ponctuation ni casse (« Niveau », « N° élève », « 6ᵉ »…). */
    static String normalize(String value) {
        String noAccents = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return noAccents.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static char detectSeparator(String header) {
        long semicolons = header.chars().filter(c -> c == ';').count();
        long commas = header.chars().filter(c -> c == ',').count();
        long tabs = header.chars().filter(c -> c == '\t').count();
        if (tabs > semicolons && tabs > commas) {
            return '\t';
        }
        return commas > semicolons ? ',' : ';';
    }

    private static int column(List<String> header, String... names) {
        for (int i = 0; i < header.size(); i++) {
            String h = normalize(header.get(i));
            for (String n : names) {
                if (h.equals(n)) {
                    return i;
                }
            }
        }
        return -1;
    }

    private static String cell(List<String> cells, int index) {
        return index >= 0 && index < cells.size() ? cells.get(index).trim() : "";
    }

    /** Découpe une ligne ; un champ entre guillemets peut contenir le séparateur, « "" » vaut un guillemet. */
    static List<String> split(String line, char separator) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else if (c == '"') {
                    quoted = false;
                } else {
                    current.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == separator) {
                cells.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        cells.add(current.toString());
        return cells;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
