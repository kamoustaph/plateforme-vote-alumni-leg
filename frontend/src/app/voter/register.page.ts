import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { Api } from '../core/api.service';
import { errorCode, errorMessage } from '../core/errors';
import { ElectionInfo } from '../core/models';
import { formatDate, formatTime } from '../core/time';
import { RegistrationMemory } from '../core/registration-memory';
import { VoterSession } from '../core/voter-session.service';
import { BrandHeader } from '../shared/brand-header';
import { Countdown } from '../shared/countdown';
import { ToastService } from '../shared/toast.service';

type Step = 'form' | 'code' | 'done';

/** Contrôle simple d'une adresse e-mail (le serveur fait la vérification complète). */
export function looksLikeEmail(value: string): boolean {
  const v = value.trim();
  const at = v.indexOf('@');
  if (at < 1 || at !== v.lastIndexOf('@') || v.split('').some(c => c.trim() === '')) return false;
  const domain = v.slice(at + 1);
  const dot = domain.lastIndexOf('.');
  return dot > 0 && dot < domain.length - 1;
}

/**
 * Inscription obligatoire avant de voter : 1. informations, 2. code reçu par e-mail,
 * 3. inscription confirmée, puis accès direct au vote (s'il est ouvert).
 */
@Component({
  selector: 'app-register',
  imports: [FormsModule, RouterLink, BrandHeader, Countdown],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-brand-header />
    <main class="container">
      <h1>Inscription</h1>
      <ol class="steps" aria-label="Étapes de l'inscription">
        <li [class.current]="step() === 'form'" [class.done]="step() !== 'form'"><span class="dot">{{ step() === 'form' ? 1 : '✓' }}</span>Mes informations</li>
        <li [class.current]="step() === 'code'" [class.done]="step() === 'done'"><span class="dot">{{ step() === 'done' ? '✓' : 2 }}</span>Code reçu</li>
        <li [class.current]="step() === 'done'"><span class="dot">3</span>Voter</li>
      </ol>

      @if (error()) {
        <div class="alert error" role="alert">
          {{ error() }}
          @if (already()) {
            <div class="mt">
              @if (info()?.status === 'OUVERT') {
                <a class="btn small" routerLink="/connexion" [queryParams]="{ id: form.email }">Voter maintenant</a>
              } @else {
                <a class="btn small secondary" routerLink="/">Retour à l'accueil</a>
              }
            </div>
          }
        </div>
      }

      @switch (step()) {
        @case ('form') {
          @if (info() && !info()!.registrationOpen) {
            <div class="alert warning">Les inscriptions sont fermées. Renseignez-vous auprès du Comité électoral.</div>
          }
          <form class="card" (ngSubmit)="submit()">
            <p class="small muted">Inscrivez-vous une seule fois. Ces informations ne servent qu'à l'organisation du vote
              et ne sont visibles que du Comité électoral.</p>
            <div class="inline-fields">
              <div class="field">
                <label for="rf">Prénom(s)</label>
                <input id="rf" name="rf" type="text" [(ngModel)]="form.firstName" required autocomplete="given-name" maxlength="120">
              </div>
              <div class="field">
                <label for="rl">Nom</label>
                <input id="rl" name="rl" type="text" [(ngModel)]="form.lastName" required autocomplete="family-name" maxlength="120">
              </div>
            </div>
            <div class="field">
              <label for="rw">Numéro WhatsApp</label>
              <input id="rw" name="rw" type="tel" [(ngModel)]="form.whatsapp" required autocomplete="tel" inputmode="tel"
                     placeholder="+221 77 123 45 67">
              <p class="hint">Hors du Sénégal, commencez par + et l'indicatif du pays (ex. +33 6 12 34 56 78).</p>
            </div>
            <div class="field">
              <label for="re">Adresse e-mail</label>
              <input id="re" name="re" type="email" [(ngModel)]="form.email" required autocomplete="email" inputmode="email"
                     autocapitalize="off" spellcheck="false" placeholder="prenom.nom@exemple.com">
              <p class="hint">Un code de confirmation y sera envoyé. Utilisez une adresse que vous consultez.</p>
            </div>
            <label class="checkbox"><input type="checkbox" name="member" [(ngModel)]="member" required>
              Je certifie être membre du Réseau des Alumni du LEG de Diourbel.</label>
            <button class="btn block mt" type="submit" [disabled]="busy() || !valid()">
              {{ busy() ? 'Envoi du code…' : 'Recevoir mon code de confirmation' }}
            </button>
          </form>
        }
        @case ('code') {
          <form class="card" (ngSubmit)="confirm()">
            @if (sent()) { <div class="alert info" role="status">{{ sent() }} Vérifiez aussi vos courriers indésirables.</div> }
            <div class="field">
              <label for="rc">Code de confirmation</label>
              <input id="rc" name="rc" class="code" type="text" [(ngModel)]="code" required maxlength="6"
                     inputmode="numeric" autocomplete="one-time-code" pattern="[0-9]*" placeholder="••••••">
            </div>
            <button class="btn block" type="submit" [disabled]="busy() || code.trim().length < 6">
              {{ busy() ? 'Vérification…' : 'Confirmer mon inscription' }}
            </button>
            <div class="actions split mt">
              <button type="button" class="btn link" (click)="back()">Modifier mes informations</button>
              <button type="button" class="btn link" (click)="submit()" [disabled]="cooldown() > 0 || busy()">
                {{ cooldown() > 0 ? 'Renvoyer le code (' + cooldown() + ' s)' : 'Renvoyer le code' }}
              </button>
            </div>
          </form>
        }
        @case ('done') {
          <section class="card center" style="border-top:5px solid var(--green)">
            <svg class="check-anim" viewBox="0 0 84 84" aria-hidden="true"><circle cx="42" cy="42" r="39"/><path d="M25 43 l12 12 l22 -24"/></svg>
            <h2>Inscription confirmée{{ firstName() ? ', ' + firstName() : '' }} !</h2>
            @if (open()) {
              <p>Le vote est ouvert. Vous êtes identifié(e) : vous pouvez voter dès maintenant.</p>
              <a class="btn block pulse" routerLink="/bulletin/1">Voter maintenant</a>
              <p class="small muted mt" style="margin-bottom:0">Redirection automatique vers vos bulletins dans {{ redirectIn() }} s…</p>
            } @else {
              <p>Vous êtes bien inscrit(e) sur la liste des électeurs.</p>
              @if (info()?.openingAt; as o) {
                <p style="margin-bottom:.25rem">Le vote ouvrira le <strong>{{ date(o) }} à {{ time(o) }}</strong> (heure de Dakar).</p>
                <app-countdown [target]="o" [serverTime]="info()!.serverTime" (reached)="openNow()" />
              } @else {
                <p>Les dates du vote seront communiquées par le Comité électoral.</p>
              }
              @if (info()?.status === 'OUVERT') {
                <a class="btn block pulse" routerLink="/connexion" [queryParams]="{ id: registeredEmail }">Voter</a>
              } @else {
                <button class="btn block" type="button" disabled>Voter — disponible à l'ouverture</button>
              }
              <p class="small muted mt" style="margin-bottom:0">À l'ouverture, revenez sur cette plateforme et cliquez sur « Voter ».</p>
            }
          </section>
        }
      }
      <p class="center"><a routerLink="/">Retour à l'accueil</a></p>
    </main>
  `,
})
export class RegisterPage implements OnInit, OnDestroy {
  private readonly api = inject(Api);
  private readonly session = inject(VoterSession);
  private readonly router = inject(Router);
  private readonly memory = inject(RegistrationMemory);
  private readonly toast = inject(ToastService);

  readonly step = signal<Step>('form');
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly already = signal(false);
  readonly sent = signal<string | null>(null);
  readonly cooldown = signal(0);
  readonly info = signal<ElectionInfo | null>(null);
  readonly open = signal(false);
  readonly firstName = signal('');
  readonly redirectIn = signal(4);
  readonly date = formatDate;
  readonly time = formatTime;
  form = { firstName: '', lastName: '', whatsapp: '', email: '' };
  member = false;
  code = '';
  registeredEmail = '';
  private timer?: ReturnType<typeof setInterval>;
  private redirectTimer?: ReturnType<typeof setInterval>;

  ngOnInit(): void {
    this.api.election().subscribe({ next: i => this.info.set(i) });
  }

  ngOnDestroy(): void {
    clearInterval(this.timer);
    clearInterval(this.redirectTimer);
  }

  /** Fin du compte à rebours : le bouton « Voter » s'active sans recharger la page. */
  openNow(): void {
    this.api.election().subscribe({ next: i => this.info.set(i) });
  }

  valid(): boolean {
    const f = this.form;
    return !!(f.firstName.trim() && f.lastName.trim() && f.whatsapp.trim() && looksLikeEmail(f.email) && this.member);
  }

  submit(): void {
    if (!this.valid()) return;
    this.busy.set(true);
    this.error.set(null);
    this.already.set(false);
    this.api.register({ ...this.form, email: this.form.email.trim() }).subscribe({
      next: r => {
        this.busy.set(false);
        this.registeredEmail = r.email;
        this.sent.set(r.message);
        this.code = '';
        this.step.set('code');
        this.startCooldown();
      },
      error: e => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
        this.already.set(errorCode(e) === 'ALREADY_REGISTERED');
      },
    });
  }

  confirm(): void {
    this.busy.set(true);
    this.error.set(null);
    this.api.verifyCode(this.registeredEmail, this.code.trim()).subscribe({
      next: r => {
        this.busy.set(false);
        this.firstName.set(r.firstName);
        if (r.alreadyVoted) {
          this.router.navigate(['/confirmation'], { queryParams: { deja: 1 } });
          return;
        }
        this.memory.remember(r.firstName, this.registeredEmail);
        this.open.set(r.electionOpen && !!r.token);
        if (r.token) {
          // Vote ouvert : directement vers les bulletins
          this.session.login(r.token, r.firstName);
          this.step.set('done');
          this.startRedirect();
          return;
        }
        // Vote pas encore ouvert : retour à l'accueil, qui ne montre plus que le bouton « Voter »
        this.toast.success(`Inscription confirmée, ${r.firstName} ! Revenez à l'ouverture et cliquez sur « Voter ».`);
        this.router.navigate(['/'], { replaceUrl: true });
      },
      error: e => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }

  back(): void {
    this.step.set('form');
    this.error.set(null);
    this.sent.set(null);
  }

  private startCooldown(): void {
    this.cooldown.set(60);
    clearInterval(this.timer);
    this.timer = setInterval(() => {
      this.cooldown.update(v => Math.max(v - 1, 0));
      if (this.cooldown() === 0) clearInterval(this.timer);
    }, 1000);
  }

  /** Inscription confirmée pendant le vote : direction les bulletins. */
  private startRedirect(): void {
    this.redirectTimer = setInterval(() => {
      this.redirectIn.update(v => v - 1);
      if (this.redirectIn() <= 0) {
        clearInterval(this.redirectTimer);
        this.router.navigate(['/bulletin', 1]);
      }
    }, 1000);
  }
}
