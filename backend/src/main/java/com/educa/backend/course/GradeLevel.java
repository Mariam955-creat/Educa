package com.educa.backend.course;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Niveau scolaire (6e, Terminale, Licence 1…) : liste commune gérée par l'administration, à laquelle les cours
 * ouverts aux écoles sont rattachés. Distinct du niveau de difficulté d'un cours ({@link CourseLevel}).
 */
@Entity
@Table(name = "grade_levels")
@Getter
@Setter
@NoArgsConstructor
public class GradeLevel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Code stable (ex. {@code TLE}), clé de traduction du libellé côté interface. */
    @Column(nullable = false, unique = true, length = 20)
    private String code;

    /** Libellé affiché quand l'interface n'a pas de traduction pour le code. */
    @Column(nullable = false, length = 100)
    private String name;

    @Column(nullable = false)
    private int position;

    @Column(nullable = false)
    private boolean active = true;
}
