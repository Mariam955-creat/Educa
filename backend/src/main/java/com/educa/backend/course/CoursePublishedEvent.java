package com.educa.backend.course;

/** Publié quand un cours passe de non publié à publié (validation par l'admin ou publication directe). */
public record CoursePublishedEvent(Long courseId, Long instructorId) {
}
