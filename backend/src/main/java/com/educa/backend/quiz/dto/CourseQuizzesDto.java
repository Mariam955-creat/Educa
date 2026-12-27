package com.educa.backend.quiz.dto;

import java.util.List;

public record CourseQuizzesDto(
        List<QuizRefDto> controls,
        List<QuizRefDto> lessonTests,
        QuizRefDto finalExam) {

    public record QuizRefDto(
            Long quizId,
            Long chapterId,
            Long contentId,
            String type,
            String title,
            int questionCount,
            Integer maxAttempts,
            int passThreshold) {
    }
}
