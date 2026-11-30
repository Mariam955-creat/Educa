import { ComponentFixture, TestBed, fakeAsync, tick } from '@angular/core/testing';
import { Router, provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { of, throwError } from 'rxjs';

import { CourseApiService } from '../courses/course-api.service';
import { LanguageService } from '../i18n/language.service';
import { CourseSearchComponent } from './course-search.component';

describe('CourseSearchComponent', () => {
  let fixture: ComponentFixture<CourseSearchComponent>;
  let catalog: jasmine.Spy;
  let navigate: jasmine.Spy;

  const courses = [
    { id: 1, slug: 'introduction-a-python', title: 'Introduction à Python', instructorName: 'Karim', price: 29.99 },
    { id: 2, slug: 'python-avance', title: 'Python avancé', instructorName: 'Claire', price: 0 },
  ];

  beforeEach(async () => {
    catalog = jasmine.createSpy('catalog').and.returnValue(of({ content: courses, totalElements: 2 }));
    await TestBed.configureTestingModule({
      imports: [CourseSearchComponent],
      providers: [
        provideRouter([]),
        provideTranslateService({}),
        { provide: CourseApiService, useValue: { catalog, coverSrc: () => null } },
        { provide: LanguageService, useValue: { current: () => 'fr' } },
      ],
    }).compileComponents();
    navigate = spyOn(TestBed.inject(Router), 'navigate').and.resolveTo(true);
    fixture = TestBed.createComponent(CourseSearchComponent);
    fixture.detectChanges();
  });

  const input = () => fixture.nativeElement.querySelector('input') as HTMLInputElement;
  const items = () => fixture.nativeElement.querySelectorAll('.item') as NodeListOf<HTMLElement>;

  function type(value: string): void {
    input().value = value;
    input().dispatchEvent(new Event('input'));
    tick(250);
    fixture.detectChanges();
  }

  function press(key: string): void {
    input().dispatchEvent(new KeyboardEvent('keydown', { key }));
    fixture.detectChanges();
  }

  it('propose les cours après la saisie et met le texte cherché en évidence', fakeAsync(() => {
    type('p');
    expect(catalog).not.toHaveBeenCalled();
    type('python');
    expect(catalog).toHaveBeenCalledTimes(1);
    expect(items().length).toBe(2);
    expect(items()[0].querySelector('mark')?.textContent).toBe('Python');
  }));

  it('ouvre le catalogue filtré avec Entrée, ou la suggestion choisie au clavier', fakeAsync(() => {
    type('python');
    fixture.componentInstance.submit();
    expect(navigate).toHaveBeenCalledWith(['/catalog'], { queryParams: { q: 'python' } });

    type('python');
    press('ArrowDown');
    press('ArrowDown');
    fixture.componentInstance.submit();
    expect(navigate).toHaveBeenCalledWith(['/courses', 'python-avance']);
  }));

  it('reste utilisable si l’API échoue, puis à la recherche suivante', fakeAsync(() => {
    catalog.and.returnValue(throwError(() => new Error('API')));
    type('python');
    expect(items().length).toBe(0);
    catalog.and.returnValue(of({ content: courses, totalElements: 2 }));
    type('pytho');
    expect(items().length).toBe(2);
  }));
});
