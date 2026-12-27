package com.educa.backend.school;

import java.util.Optional;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.educa.backend.user.ManagedAccountLock;

/** Explique à un élève pourquoi il ne peut plus se connecter : bloqué ou archivé par son école. */
@Component
class SchoolStudentLock implements ManagedAccountLock {

    private final SchoolStudentRepository students;

    SchoolStudentLock(SchoolStudentRepository students) {
        this.students = students;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Lock> lockOf(Long userId) {
        return students.findByUserId(userId)
                .filter(s -> s.isSuspended() || !s.isActive())
                .map(s -> new Lock(s.isSuspended(), s.getSchool().getName()));
    }
}
