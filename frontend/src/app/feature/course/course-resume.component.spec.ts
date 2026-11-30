import { CourseDetail } from '../../core/courses/course.models';
import { CourseGrade, CourseQuizzes } from '../../core/quiz/quiz.models';
import { nextStep } from './course-resume.component';

describe('nextStep', () => {
  const course = {
    chapters: [
      { id: 1, contents: [{ id: 10, title: 'A1' }, { id: 11, title: 'A2' }] },
      { id: 2, contents: [{ id: 20, title: 'B1' }] },
    ],
  } as unknown as CourseDetail;
  const quizzes = {
    controls: [{ quizId: 100, chapterId: 1, title: 'Contrôle A' }],
    finalExam: { quizId: 200, title: 'Examen' },
  } as unknown as CourseQuizzes;
  const grade = (attempts: number, unlocked = false, best: number | null = null) =>
    ({
      controls: [{ quizId: 100, chapterId: 1, bestScore: 0, attempts }],
      finalExamUnlocked: unlocked,
      finalExamBestScore: best,
    }) as unknown as CourseGrade;

  it('suit l’ordre du cours : contenu, contrôle du chapitre, chapitre suivant, examen', () => {
    expect(nextStep(course, [], quizzes, grade(0))?.id).toBe(10);
    expect(nextStep(course, [10], quizzes, grade(0))?.id).toBe(11);
    expect(nextStep(course, [10, 11], quizzes, grade(0))).toEqual({ kind: 'quiz', id: 100, title: 'Contrôle A' });
    expect(nextStep(course, [10, 11], quizzes, grade(1))?.id).toBe(20);
    expect(nextStep(course, [10, 11, 20], quizzes, grade(1, true))?.id).toBe(200);
  });

  it('ramène au contenu sauté et ne propose plus rien une fois l’examen passé', () => {
    expect(nextStep(course, [11, 20], quizzes, grade(1))?.id).toBe(10);
    expect(nextStep(course, [10, 11, 20], quizzes, grade(1, true, 80))).toBeNull();
  });
});
