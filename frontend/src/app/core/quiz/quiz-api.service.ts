import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

import { API_BASE_URL } from '../api';
import { LanguageService } from '../i18n/language.service';
import {
  AnswerInput,
  AttemptResult,
  AttemptSummary,
  CourseGrade,
  CourseQuizzes,
  LearnerResult,
  QuestionInput,
  QuizView,
} from './quiz.models';

@Injectable({ providedIn: 'root' })
export class QuizApiService {
  private readonly http = inject(HttpClient);
  private readonly base = API_BASE_URL;
  private readonly language = inject(LanguageService);

  /** Langue de l'interface : titres, questions et réponses traduits pour l'apprenant. */
  private get lang() {
    return { params: { displayLanguage: this.language.current() } };
  }

  courseQuizzes(courseId: number): Observable<CourseQuizzes> {
    return this.http.get<CourseQuizzes>(`${this.base}/courses/${courseId}/quizzes`, this.lang);
  }

  view(quizId: number): Observable<QuizView> {
    return this.http.get<QuizView>(`${this.base}/quizzes/${quizId}`, this.lang);
  }

  submit(quizId: number, answers: AnswerInput[]): Observable<AttemptResult> {
    return this.http.post<AttemptResult>(`${this.base}/quizzes/${quizId}/attempts`, { answers });
  }

  myAttempts(quizId: number): Observable<AttemptSummary[]> {
    return this.http.get<AttemptSummary[]>(`${this.base}/quizzes/${quizId}/attempts/me`);
  }

  courseGrade(courseId: number): Observable<CourseGrade> {
    return this.http.get<CourseGrade>(`${this.base}/courses/${courseId}/grade`);
  }

  // ----- formateur -----

  createControl(chapterId: number, title: string): Observable<QuizView> {
    return this.http.post<QuizView>(`${this.base}/chapters/${chapterId}/control-quiz`, { title });
  }

  createLessonTest(contentId: number, title: string): Observable<QuizView> {
    return this.http.post<QuizView>(`${this.base}/contents/${contentId}/lesson-test`, { title });
  }

  createFinalExam(courseId: number, title: string, maxAttempts = 3): Observable<QuizView> {
    return this.http.post<QuizView>(`${this.base}/courses/${courseId}/final-exam`, { title, maxAttempts });
  }

  /** Questions proposées par l'IA à partir du contenu du chapitre ou du cours ; rien n'est enregistré. */
  suggestQuestions(quizId: number, count: number): Observable<QuestionInput[]> {
    return this.http.post<QuestionInput[]>(`${this.base}/quizzes/${quizId}/question-suggestions`, { count });
  }

  addQuestion(quizId: number, question: QuestionInput): Observable<QuizView> {
    return this.http.post<QuizView>(`${this.base}/quizzes/${quizId}/questions`, question);
  }

  deleteQuestion(questionId: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/questions/${questionId}`);
  }

  deleteQuiz(quizId: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/quizzes/${quizId}`);
  }

  courseResults(courseId: number): Observable<LearnerResult[]> {
    return this.http.get<LearnerResult[]>(`${this.base}/instructor/courses/${courseId}/results`);
  }
}
