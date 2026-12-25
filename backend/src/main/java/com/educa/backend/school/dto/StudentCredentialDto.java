package com.educa.backend.school.dto;

/** Élève créé ou réinitialisé, avec son mot de passe provisoire : renvoyé une seule fois, jamais stocké en clair. */
public record StudentCredentialDto(StudentDto student, String password) {
}
