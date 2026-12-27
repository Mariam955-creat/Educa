import { Routes } from '@angular/router';

import { authGuard, roleGuard, notSchoolStudentGuard } from './core/auth/auth.guard';

export const routes: Routes = [
  {
    path: '', // accueil = catalogue, public : un visiteur peut découvrir les cours
    pathMatch: 'full',
    loadComponent: () => import('./feature/catalog/catalog.component').then((m) => m.CatalogComponent),
  },
  {
    path: 'login',
    loadComponent: () => import('./feature/auth/login.component').then((m) => m.LoginComponent),
  },
  {
    path: 'register',
    loadComponent: () => import('./feature/auth/register.component').then((m) => m.RegisterComponent),
  },
  // Anciennes adresses : leurs pages vivent désormais dans l'espace « Mon compte »
  { path: 'dashboard', pathMatch: 'full', redirectTo: 'account/courses' },
  { path: 'certificates', pathMatch: 'full', redirectTo: 'account/certificates' },
  { path: 'invoices', pathMatch: 'full', redirectTo: 'account/invoices' },
  {
    path: 'catalog', // ancienne adresse du catalogue (liens et favoris) : renvoie à l'accueil, filtres compris
    pathMatch: 'full',
    redirectTo: '',
  },
  {
    path: 'cart', // public : la connexion n'est demandée qu'au moment de payer
    canActivate: [notSchoolStudentGuard],
    loadComponent: () => import('./feature/cart/cart.component').then((m) => m.CartComponent),
  },
  {
    path: 'assistant', // public : un visiteur y voit la présentation de l'assistant
    loadComponent: () => import('./feature/assistant/assistant.component').then((m) => m.AssistantComponent),
  },
  {
    path: 'courses/:slug/plan', // programme du cours, ouvert par « Commencer le cours »
    canActivate: [authGuard],
    loadComponent: () => import('./feature/course/course-plan.component').then((m) => m.CoursePlanComponent),
  },
  {
    path: 'courses/:slug/learn', // lecteur de cours : une étape à la fois, sommaire « Contenu du cours »
    canActivate: [authGuard],
    loadComponent: () =>
      import('./feature/course/course-player.component').then((m) => m.CoursePlayerComponent),
  },
  {
    path: 'courses/:slug',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./feature/course/course-detail.component').then((m) => m.CourseDetailComponent),
  },
  {
    path: 'users/:id',
    canActivate: [authGuard],
    loadComponent: () =>
      import('./feature/profile/public-profile.component').then((m) => m.PublicProfileComponent),
  },
  {
    path: 'quizzes/:id',
    canActivate: [authGuard],
    loadComponent: () => import('./feature/quiz/quiz-take.component').then((m) => m.QuizTakeComponent),
  },
  {
    path: 'account',
    canActivate: [authGuard],
    loadComponent: () => import('./feature/account/account-layout.component').then((m) => m.AccountLayoutComponent),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'overview' },
      {
        path: 'overview',
        loadComponent: () =>
          import('./feature/account/account-overview.component').then((m) => m.AccountOverviewComponent),
      },
      {
        path: 'profile',
        loadComponent: () =>
          import('./feature/account/account-profile.component').then((m) => m.AccountProfileComponent),
      },
      {
        path: 'photo',
        loadComponent: () =>
          import('./feature/account/account-photo.component').then((m) => m.AccountPhotoComponent),
      },
      {
        path: 'security',
        loadComponent: () =>
          import('./feature/account/account-security.component').then((m) => m.AccountSecurityComponent),
      },
      {
        path: 'subscription',
        loadComponent: () =>
          import('./feature/account/account-subscription.component').then((m) => m.AccountSubscriptionComponent),
      },
      {
        path: 'payment-methods',
        loadComponent: () =>
          import('./feature/account/account-payment-methods.component').then((m) => m.AccountPaymentMethodsComponent),
      },
      {
        path: 'privacy',
        loadComponent: () =>
          import('./feature/account/account-privacy.component').then((m) => m.AccountPrivacyComponent),
      },
      {
        path: 'notifications',
        loadComponent: () =>
          import('./feature/account/account-notifications.component').then((m) => m.AccountNotificationsComponent),
      },
      {
        path: 'close',
        loadComponent: () =>
          import('./feature/account/account-close.component').then((m) => m.AccountCloseComponent),
      },
      {
        path: 'courses',
        loadComponent: () =>
          import('./feature/dashboard/learner-dashboard.component').then((m) => m.LearnerDashboardComponent),
      },
      {
        path: 'certificates',
        loadComponent: () =>
          import('./feature/certificate/my-certificates.component').then((m) => m.MyCertificatesComponent),
      },
      {
        path: 'invoices',
        loadComponent: () => import('./feature/payment/my-invoices.component').then((m) => m.MyInvoicesComponent),
      },
      {
        path: 'reviews',
        loadComponent: () => import('./feature/account/my-reviews.component').then((m) => m.MyReviewsComponent),
      },
      {
        path: 'testimonial',
        loadComponent: () => import('./feature/account/my-testimonial.component').then((m) => m.MyTestimonialComponent),
      },
    ],
  },
  {
    path: 'subscription',
    canActivate: [notSchoolStudentGuard],
    loadComponent: () =>
      import('./feature/subscription/subscription.component').then((m) => m.SubscriptionComponent),
  },
  {
    path: 'testimonials', // public : tous les témoignages publiés
    loadComponent: () =>
      import('./feature/testimonial/testimonials-page.component').then((m) => m.TestimonialsPageComponent),
  },
  {
    path: 'for-schools', // public : offre et inscription d'une école (pas pour un élève d'école)
    canActivate: [notSchoolStudentGuard],
    loadComponent: () => import('./feature/school/for-schools.component').then((m) => m.ForSchoolsComponent),
  },
  {
    path: 'my-school',
    canActivate: [roleGuard('SCHOOL_ADMIN')],
    loadComponent: () => import('./feature/school/my-school.component').then((m) => m.MySchoolComponent),
  },
  {
    path: 'school-courses',
    canActivate: [authGuard],
    loadComponent: () => import('./feature/school/school-courses.component').then((m) => m.SchoolCoursesComponent),
  },
  {
    path: 'my-school/students',
    canActivate: [roleGuard('SCHOOL_ADMIN')],
    loadComponent: () => import('./feature/school/school-students.component').then((m) => m.SchoolStudentsComponent),
  },
  {
    path: 'verify/:code',
    loadComponent: () => import('./feature/certificate/verify.component').then((m) => m.VerifyComponent),
  },
  {
    path: 'instructor',
    canActivate: [roleGuard('INSTRUCTOR', 'ADMIN')],
    loadComponent: () =>
      import('./feature/instructor/instructor-layout.component').then((m) => m.InstructorLayoutComponent),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'overview' },
      {
        path: 'overview',
        loadComponent: () =>
          import('./feature/instructor/instructor-overview.component').then((m) => m.InstructorOverviewComponent),
      },
      {
        path: 'courses',
        loadComponent: () =>
          import('./feature/instructor/instructor-courses.component').then((m) => m.InstructorCoursesComponent),
      },
      {
        path: 'courses/new',
        loadComponent: () =>
          import('./feature/instructor/course-editor.component').then((m) => m.CourseEditorComponent),
      },
      {
        path: 'courses/:slug/edit',
        loadComponent: () =>
          import('./feature/instructor/course-editor.component').then((m) => m.CourseEditorComponent),
      },
      {
        path: 'courses/:slug/results',
        loadComponent: () =>
          import('./feature/instructor/course-results.component').then((m) => m.CourseResultsComponent),
      },
      {
        path: 'quizzes/:id/edit',
        loadComponent: () =>
          import('./feature/instructor/quiz-editor.component').then((m) => m.QuizEditorComponent),
      },
      {
        path: 'sales',
        loadComponent: () =>
          import('./feature/instructor/instructor-sales.component').then((m) => m.InstructorSalesComponent),
      },
      {
        path: 'reviews',
        loadComponent: () =>
          import('./feature/instructor/instructor-reviews.component').then((m) => m.InstructorReviewsComponent),
      },
      {
        path: 'trash',
        loadComponent: () =>
          import('./feature/instructor/instructor-trash.component').then((m) => m.InstructorTrashComponent),
      },
    ],
  },
  {
    path: 'admin',
    canActivate: [roleGuard('ADMIN')],
    loadComponent: () => import('./feature/admin/admin-layout.component').then((m) => m.AdminLayoutComponent),
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'overview' },
      {
        path: 'overview',
        loadComponent: () => import('./feature/admin/admin-overview.component').then((m) => m.AdminOverviewComponent),
      },
      {
        path: 'users',
        loadComponent: () => import('./feature/admin/admin-users.component').then((m) => m.AdminUsersComponent),
      },
      {
        path: 'course-reviews',
        loadComponent: () =>
          import('./feature/admin/admin-course-reviews.component').then((m) => m.AdminCourseReviewsComponent),
      },
      {
        path: 'instructor-requests',
        loadComponent: () =>
          import('./feature/admin/admin-instructor-requests.component').then((m) => m.AdminInstructorRequestsComponent),
      },
      {
        path: 'testimonials',
        loadComponent: () =>
          import('./feature/admin/admin-testimonials.component').then((m) => m.AdminTestimonialsComponent),
      },
      {
        path: 'courses',
        loadComponent: () => import('./feature/admin/admin-courses.component').then((m) => m.AdminCoursesComponent),
      },
      {
        path: 'schools',
        loadComponent: () => import('./feature/admin/admin-schools.component').then((m) => m.AdminSchoolsComponent),
      },
      {
        path: 'licenses',
        loadComponent: () => import('./feature/admin/admin-licenses.component').then((m) => m.AdminLicensesComponent),
      },
      {
        path: 'schools/:id',
        loadComponent: () =>
          import('./feature/admin/admin-school-detail.component').then((m) => m.AdminSchoolDetailComponent),
      },
      {
        path: 'school-settings',
        loadComponent: () =>
          import('./feature/admin/admin-school-settings.component').then((m) => m.AdminSchoolSettingsComponent),
      },
      {
        path: 'payments',
        loadComponent: () => import('./feature/admin/admin-registries.component').then((m) => m.AdminPaymentsComponent),
      },
      {
        path: 'certificates',
        loadComponent: () =>
          import('./feature/admin/admin-registries.component').then((m) => m.AdminCertificatesComponent),
      },
      {
        path: 'reviews',
        loadComponent: () => import('./feature/admin/admin-registries.component').then((m) => m.AdminReviewsComponent),
      },
      {
        path: 'languages',
        loadComponent: () =>
          import('./feature/admin/admin-registries.component').then((m) => m.AdminLanguagesComponent),
      },
      {
        path: 'trash',
        loadComponent: () => import('./feature/admin/admin-trash.component').then((m) => m.AdminTrashComponent),
      },
    ],
  },
  { path: '**', redirectTo: 'account' },
];
