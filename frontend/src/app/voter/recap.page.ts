import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';

import { Api } from '../core/api.service';
import { errorCode, errorMessage } from '../core/errors';
import { BallotCandidate, BallotContest } from '../core/models';
import { VoterSession } from '../core/voter-session.service';
import { Avatar } from '../shared/avatar';
import { BrandHeader } from '../shared/brand-header';
import { DialogService } from '../shared/dialog.service';

/**
 * Récapitulatif : résume tous les choix et permet de les corriger avant l'envoi.
 * Après validation définitive, plus aucune modification n'est possible.
 */
@Component({
  selector: 'app-recap',
  imports: [RouterLink, BrandHeader, Avatar],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-brand-header />
    <main class="container">
      <h1>Récapitulatif de mon vote</h1>
      <p class="muted">Vérifiez vos choix. Vous pouvez encore les corriger avec « Modifier ».</p>
      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }
      <section class="card">
        <ul class="recap">
          @for (c of session.contests(); track c.id; let i = $index) {
            <li>
              @if (candidateOf(c); as k) {
                <app-avatar [src]="k.photoUrl" [firstName]="k.firstName" [lastName]="k.lastName" size="sm" />
              } @else {
                <span class="avatar sm" aria-hidden="true">{{ i + 1 }}</span>
              }
              <div class="grow">
                <div class="post">{{ c.title }}</div>
                @if (session.choices()[c.id]; as ch) {
                  <div class="value">
                    @if (c.type === 'SINGLE_CANDIDATE') {
                      {{ c.candidates[0].firstName }} {{ c.candidates[0].lastName }} :
                      <span class="badge" [class.green]="ch.answer === 'POUR'" [class.red]="ch.answer === 'CONTRE'">{{ answerLabel(ch.answer) }}</span>
                    } @else {
                      {{ candidateOf(c)?.firstName }} {{ candidateOf(c)?.lastName }}
                    }
                  </div>
                } @else {
                  <div class="value" style="color:var(--red)">Aucun choix</div>
                }
              </div>
              <a class="btn secondary small" [routerLink]="['/bulletin', i + 1]" [attr.aria-label]="'Modifier ' + c.title">Modifier</a>
            </li>
          }
        </ul>
      </section>

      @if (!session.complete()) {
        <div class="alert warning">Faites un choix pour chacun des {{ session.contests().length }} postes avant de valider.</div>
      } @else {
        <div class="sticky-actions">
          <button class="btn success block" type="button" (click)="validate()" [disabled]="busy()">
            {{ busy() ? 'Envoi en cours…' : 'Valider définitivement mon vote' }}
          </button>
        </div>
      }
    </main>
  `,
})
export class RecapPage implements OnInit {
  private readonly api = inject(Api);
  private readonly router = inject(Router);
  readonly session = inject(VoterSession);
  private readonly dialog = inject(DialogService);
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);

  ngOnInit(): void {
    if (this.session.contests().length === 0) {
      this.api.ballot().subscribe({
        next: cs => this.session.contests.set(cs),
        error: e => this.error.set(errorMessage(e)),
      });
    }
  }

  candidateOf(c: BallotContest): BallotCandidate | undefined {
    const ch = this.session.choices()[c.id];
    if (c.type === 'SINGLE_CANDIDATE') return c.candidates[0];
    return c.candidates.find(k => k.id === ch?.candidateId);
  }

  answerLabel(a?: string): string {
    return a === 'POUR' ? 'Pour' : a === 'CONTRE' ? 'Contre' : a === 'NEUTRE' ? 'Neutre' : '';
  }

  /** Boîte de dialogue de confirmation avant l'envoi définitif. */
  async validate(): Promise<void> {
    const ok = await this.dialog.confirm({
      title: 'Confirmer l\'envoi de votre vote ?',
      message: `Vous avez fait un choix pour les ${this.session.contests().length} postes.\n`
        + 'Après validation, plus aucune modification ne sera possible.',
      tone: 'success',
      icon: '🗳',
      confirmLabel: 'Oui, envoyer mon vote',
      cancelLabel: 'Revenir',
    });
    if (ok) this.submit();
  }

  submit(): void {
    this.busy.set(true);
    this.error.set(null);
    this.api.vote(this.session.orderedChoices()).subscribe({
      next: () => {
        this.session.clear();
        this.router.navigate(['/confirmation'], { replaceUrl: true });
      },
      error: e => {
        this.busy.set(false);
        if (errorCode(e) === 'ALREADY_VOTED') {
          this.session.clear();
          this.router.navigate(['/confirmation'], { queryParams: { deja: 1 }, replaceUrl: true });
          return;
        }
        this.error.set(errorMessage(e));
      },
    });
  }
}
