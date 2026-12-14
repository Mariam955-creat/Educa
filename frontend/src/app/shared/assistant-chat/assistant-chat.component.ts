import { Component, ElementRef, OnInit, computed, inject, input, signal, viewChild } from '@angular/core';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslatePipe, TranslateService } from '@ngx-translate/core';

import { AiApiService, ChatTurn } from '../../core/ai/ai-api.service';
import { renderMarkdown } from './markdown';

/** Questions toutes prêtes, traduites dans la langue de l'interface (`chat.prompts.*`). */
const COURSE_PROMPTS = ['explain', 'summary', 'quizMe', 'plan'] as const;
const GENERAL_PROMPTS = ['choose', 'next', 'method', 'platform'] as const;

/**
 * Conversation avec l'assistant pédagogique, d'un cours ou générale (`courseId` nul). Elle est enregistrée côté
 * serveur et retrouvée à chaque visite. Pour changer de conversation, recréer le composant.
 */
@Component({
  selector: 'app-assistant-chat',
  imports: [ReactiveFormsModule, TranslatePipe],
  templateUrl: './assistant-chat.component.html',
  styleUrl: './assistant-chat.component.scss',
})
export class AssistantChatComponent implements OnInit {
  readonly courseId = input.required<number | null>();
  /** Titre affiché ; par défaut « Assistant du cours ». */
  readonly heading = input<string | null>(null);
  /** Grande hauteur, pour la page dédiée. */
  readonly tall = input(false);

  private readonly api = inject(AiApiService);
  private readonly translate = inject(TranslateService);
  private readonly router = inject(Router);
  private readonly messagesBox = viewChild<ElementRef<HTMLElement>>('messages');

  readonly turns = signal<ChatTurn[]>([]);
  readonly pending = signal(false);
  readonly loadingHistory = signal(true);
  readonly confirmingClear = signal(false);
  readonly input = new FormControl('', { nonNullable: true });

  readonly canSend = computed(() => !this.pending());
  readonly prompts = computed<readonly string[]>(() => (this.courseId() === null ? GENERAL_PROMPTS : COURSE_PROMPTS));
  readonly html = renderMarkdown;

  ngOnInit(): void {
    // L'historique est un confort : s'il ne se charge pas, le chat reste utilisable
    this.api.history(this.courseId()).subscribe({
      next: (messages) => {
        this.turns.set(messages.map(({ role, content, degraded }) => ({ role, content, degraded })));
        this.loadingHistory.set(false);
        this.scrollToBottom();
      },
      error: () => this.loadingHistory.set(false),
    });
  }

  onSubmit(event: Event): void {
    // `(ngSubmit)` needs the `NgForm` directive (from `FormsModule`), qui n'est pas
    // importé ici (on utilise juste `[formControl]`, sans `FormGroup`) : sans ce
    // `preventDefault()`, le clic déclenche une vraie soumission HTML native, qui
    // recharge la page (retour au début du cours).
    event.preventDefault();
    this.send();
  }

  /** Entrée envoie, Maj+Entrée va à la ligne. */
  onEnter(event: Event): void {
    if ((event as KeyboardEvent).shiftKey || (event as KeyboardEvent).isComposing) return;
    event.preventDefault();
    this.send();
  }

  usePrompt(prompt: string): void {
    this.input.setValue(this.translate.instant('chat.prompts.' + prompt));
    this.send();
  }

  /** Lien interne dans une réponse : navigation Angular, sans recharger la page. */
  onMessageClick(event: MouseEvent): void {
    const href = (event.target as HTMLElement).closest('a')?.getAttribute('href');
    if (!href || event.ctrlKey || event.metaKey || event.shiftKey) return;
    event.preventDefault();
    void this.router.navigateByUrl(href);
  }

  send(): void {
    const message = this.input.value.trim();
    if (!message || this.pending()) return;

    this.turns.update((t) => [...t, { role: 'user', content: message }]);
    this.input.setValue('');
    this.pending.set(true);
    this.scrollToBottom();

    this.api.chat(this.courseId(), message).subscribe({
      next: (res) => {
        this.turns.update((t) => [...t, { role: 'assistant', content: res.reply, degraded: res.degraded }]);
        this.pending.set(false);
        this.scrollToBottom();
      },
      error: () => {
        this.turns.update((t) => [
          ...t,
          { role: 'assistant', content: '', degraded: true },
        ]);
        this.pending.set(false);
        this.scrollToBottom();
      },
    });
  }

  clear(): void {
    this.api.clearHistory(this.courseId()).subscribe({
      next: () => {
        this.turns.set([]);
        this.confirmingClear.set(false);
      },
      error: () => this.confirmingClear.set(false),
    });
  }

  private scrollToBottom(): void {
    setTimeout(() => {
      const box = this.messagesBox()?.nativeElement;
      if (box) box.scrollTop = box.scrollHeight;
    });
  }
}
