import { ChangeDetectionStrategy, Component, OnInit, computed, effect, inject, input, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { Api } from '../core/api.service';
import { errorCode, errorMessage } from '../core/errors';
import { Answer, BallotContest } from '../core/models';
import { VoterSession } from '../core/voter-session.service';
import { Avatar } from '../shared/avatar';
import { BrandHeader } from '../shared/brand-header';

/**
 * Un bulletin par poste (13 scrutins). Chaque candidat(e) apparaît avec sa photo,
 * son prénom, son nom et le poste visé.
 */
@Component({
  selector: 'app-ballot',
  imports: [RouterLink, BrandHeader, Avatar],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-brand-header />
    <main class="container">
      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
        <a class="btn secondary" routerLink="/">Retour à l'accueil</a>
      } @else if (contest(); as c) {
        <p class="small muted" style="margin:0">
          Bulletin {{ position() }} sur {{ total() }}
          @if (session.firstName()) { · {{ session.firstName() }} }
        </p>
        <div class="progress" role="progressbar" [attr.aria-valuenow]="position()" aria-valuemin="1" [attr.aria-valuemax]="total()">
          <span [style.width.%]="(position() / total()) * 100"></span>
        </div>

        <fieldset class="card" style="border:1px solid var(--line)">
          <legend class="sr-only">{{ c.title }}</legend>
          <h1 style="margin-bottom:.25rem">{{ c.title }}</h1>
          @if (c.sector) { <p><span class="badge">Bureau sectoriel : {{ c.sector }}</span></p> }

          @if (c.type === 'SINGLE_CANDIDATE') {
            @let k = c.candidates[0];
            <div class="single-candidate">
              <app-avatar [src]="k.photoUrl" [firstName]="k.firstName" [lastName]="k.lastName" size="lg" />
              <div class="name" style="font-weight:700;font-size:1.2rem;color:var(--navy)">{{ k.firstName }} {{ k.lastName }}</div>
              <div class="muted small">Candidat(e) unique au poste de {{ c.title }}</div>
            </div>
            <p class="center small muted">Choisissez une réponse :</p>
            <div class="yesno" role="radiogroup" [attr.aria-label]="'Vote pour ' + k.firstName + ' ' + k.lastName">
              @for (a of answers; track a.value) {
                <label class="option" [class]="'option ' + a.value" [class.selected]="selectedAnswer() === a.value">
                  <input type="radio" [name]="'c' + c.id" [value]="a.value" [checked]="selectedAnswer() === a.value"
                         (change)="chooseAnswer(c.id, a.value)">
                  <span class="check" aria-hidden="true">✓</span>
                  <span class="label">{{ a.label }}</span>
                </label>
              }
            </div>
          } @else {
            <p class="small muted">Choisissez <strong>un(e) seul(e)</strong> candidat(e) :</p>
            <div class="options" role="radiogroup" [attr.aria-label]="c.title">
              @for (k of c.candidates; track k.id) {
                <label class="option" [class.selected]="selectedCandidate() === k.id">
                  <input type="radio" [name]="'c' + c.id" [value]="k.id" [checked]="selectedCandidate() === k.id"
                         (change)="chooseCandidate(c.id, k.id)">
                  <app-avatar [src]="k.photoUrl" [firstName]="k.firstName" [lastName]="k.lastName" />
                  <span>
                    <span class="name">{{ k.firstName }} {{ k.lastName }}</span><br>
                    <span class="post">{{ c.title }}</span>
                  </span>
                  <span class="check" aria-hidden="true">✓</span>
                </label>
              }
            </div>
          }
        </fieldset>

        <div class="sticky-actions">
          <div class="actions split">
            @if (position() > 1) {
              <button class="btn secondary" type="button" (click)="go(position() - 1)">← Précédent</button>
            } @else {
              <a class="btn secondary" routerLink="/">Consignes</a>
            }
            @if (position() < total()) {
              <button class="btn" type="button" [disabled]="!hasChoice()" (click)="go(position() + 1)">Suivant →</button>
            } @else {
              <button class="btn" type="button" [disabled]="!hasChoice()" (click)="recap()">Récapitulatif →</button>
            }
          </div>
          @if (session.complete() && position() < total()) {
            <p class="center small" style="margin:.5rem 0 0"><a routerLink="/recapitulatif">Aller directement au récapitulatif</a></p>
          }
        </div>
      } @else {
        <p class="center muted">Chargement des bulletins…</p>
      }
    </main>
  `,
})
export class BallotPage implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly session = inject(VoterSession);

  /** Paramètre de route : numéro du bulletin (1 à 13). */
  readonly index = input<string>('1');
  readonly error = signal<string | null>(null);
  readonly answers: { value: Answer; label: string }[] = [
    { value: 'POUR', label: 'Pour' },
    { value: 'CONTRE', label: 'Contre' },
    { value: 'NEUTRE', label: 'Neutre' },
  ];

  readonly total = computed(() => this.session.contests().length);
  readonly position = computed(() => {
    const n = Number(this.index()) || 1;
    return Math.min(Math.max(n, 1), Math.max(this.total(), 1));
  });
  readonly contest = computed<BallotContest | undefined>(() => this.session.contests()[this.position() - 1]);
  readonly choice = computed(() => {
    const c = this.contest();
    return c ? this.session.choices()[c.id] : undefined;
  });
  readonly selectedAnswer = computed(() => this.choice()?.answer ?? null);
  readonly selectedCandidate = computed(() => this.choice()?.candidateId ?? null);
  readonly hasChoice = computed(() => !!this.choice());

  constructor() {
    effect(() => {
      // Accessibilité : le titre de la page suit le bulletin affiché
      const c = this.contest();
      if (c) document.title = `${c.title} — Bulletin ${this.position()}/${this.total()}`;
    });
  }

  ngOnInit(): void {
    if (this.session.contests().length === 0) {
      this.api.ballot().subscribe({
        next: cs => this.session.contests.set(cs),
        error: e => {
          if (errorCode(e) === 'ALREADY_VOTED') {
            this.session.clear();
            this.router.navigate(['/confirmation'], { queryParams: { deja: 1 } });
            return;
          }
          this.error.set(errorMessage(e));
        },
      });
    }
  }

  chooseAnswer(contestId: number, answer: Answer): void {
    this.session.choose(contestId, { answer });
  }

  chooseCandidate(contestId: number, candidateId: number): void {
    this.session.choose(contestId, { candidateId });
  }

  go(n: number): void {
    this.router.navigate(['/bulletin', n]);
  }

  recap(): void {
    this.router.navigate(['/recapitulatif']);
  }
}
