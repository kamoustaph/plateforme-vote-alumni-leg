import { ChangeDetectionStrategy, Component, OnDestroy, OnInit, computed, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';

import { Api } from '../core/api.service';
import { errorCode, errorMessage } from '../core/errors';
import { RegistrationMemory } from '../core/registration-memory';
import { VoterSession } from '../core/voter-session.service';
import { BrandHeader } from '../shared/brand-header';

/**
 * Accès au vote : l'inscrit s'identifie, la plateforme vérifie son inscription
 * et lui envoie un code personnel à usage unique.
 */
@Component({
  selector: 'app-login',
  imports: [FormsModule, RouterLink, BrandHeader],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-brand-header />
    <main class="container">
      <h1>Identification</h1>
      @if (expire()) {
        <div class="alert info">Votre session a expiré (30 minutes). Identifiez-vous à nouveau : votre vote n'avait pas été envoyé.</div>
      }
      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }
      @if (alreadyVoted()) {
        <div class="alert success" role="status">
          <strong>Vous avez déjà voté.</strong> Votre vote a bien été enregistré et ne peut plus être modifié. Merci !
        </div>
        <a class="btn secondary" routerLink="/">Retour à l'accueil</a>
      } @else if (step() === 'identifier') {
        <form class="card" (ngSubmit)="sendCode()">
          <div class="field">
            <label for="identifier">{{ identifierLabel() }}</label>
            <input id="identifier" name="identifier" type="text" [(ngModel)]="identifier" required
                   autocomplete="username" inputmode="email" autocapitalize="off" spellcheck="false"
                   [placeholder]="placeholder()">
            <p class="hint">Utilisez le contact donné lors de votre inscription. Numéro WhatsApp : indiquez l'indicatif si vous êtes hors du Sénégal (ex. +33…).</p>
          </div>
          <button class="btn block" type="submit" [disabled]="busy() || !identifier.trim()">
            {{ busy() ? 'Envoi en cours…' : 'Recevoir mon code' }}
          </button>
        </form>
      } @else {
        <form class="card" (ngSubmit)="verify()">
          @if (info()) { <div class="alert info" role="status">{{ info() }}</div> }
          <div class="field">
            <label for="code">Code personnel reçu</label>
            <input id="code" name="code" class="code" type="text" [(ngModel)]="code" required maxlength="6"
                   inputmode="numeric" autocomplete="one-time-code" pattern="[0-9]*" placeholder="••••••">
          </div>
          <button class="btn block" type="submit" [disabled]="busy() || code.trim().length < 6">
            {{ busy() ? 'Vérification…' : 'Accéder à mes bulletins' }}
          </button>
          <div class="actions split mt">
            <button type="button" class="btn link" (click)="back()">Changer de contact</button>
            <button type="button" class="btn link" (click)="sendCode()" [disabled]="cooldown() > 0 || busy()">
              {{ cooldown() > 0 ? 'Renvoyer le code (' + cooldown() + ' s)' : 'Renvoyer le code' }}
            </button>
          </div>
        </form>
      }
      @if (!alreadyVoted()) {
        <p class="center small">Pas encore inscrit(e) ? <a routerLink="/inscription">S'inscrire</a> — l'inscription est obligatoire pour voter.</p>
      }
      <p class="center"><a routerLink="/">Retour aux consignes</a></p>
    </main>
  `,
})
export class LoginPage implements OnInit, OnDestroy {
  private readonly api = inject(Api);
  private readonly session = inject(VoterSession);
  private readonly router = inject(Router);
  private readonly memory = inject(RegistrationMemory);

  readonly expire = input<string | undefined>();
  /** Contact prérempli (ex. après « déjà inscrit(e) » sur la page d'inscription). */
  readonly id = input<string | undefined>();
  readonly step = signal<'identifier' | 'code'>('identifier');
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  readonly info = signal<string | null>(null);
  readonly alreadyVoted = signal(false);
  readonly cooldown = signal(0);
  readonly methods = signal<string[]>(['email']);
  identifier = '';
  code = '';
  private timer?: ReturnType<typeof setInterval>;

  readonly identifierLabel = computed(() => {
    const m = this.methods();
    if (m.includes('email') && m.includes('whatsapp')) return 'Adresse e-mail ou numéro WhatsApp';
    return m.includes('whatsapp') ? 'Numéro WhatsApp' : 'Adresse e-mail';
  });
  readonly placeholder = computed(() =>
    this.methods().includes('email') ? 'prenom.nom@exemple.com' : '+221 77 123 45 67');

  ngOnInit(): void {
    this.identifier = this.id() ?? this.memory.current()?.email ?? '';
    this.api.election().subscribe({
      next: i => {
        this.methods.set(i.loginMethods);
        if (i.status !== 'OUVERT') {
          this.error.set(i.status === 'CLOS' ? 'Le scrutin est clos.' : "Le vote n'est pas encore ouvert.");
        }
      },
    });
  }

  ngOnDestroy(): void {
    clearInterval(this.timer);
  }

  sendCode(): void {
    if (!this.identifier.trim()) return;
    this.busy.set(true);
    this.error.set(null);
    this.api.requestCode(this.identifier.trim()).subscribe({
      next: r => {
        this.busy.set(false);
        this.info.set(r.message + (r.channel === 'whatsapp' ? ' (message WhatsApp)' : r.channel === 'email' ? ' (vérifiez aussi vos courriers indésirables)' : ''));
        this.step.set('code');
        this.startCooldown();
      },
      error: e => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
        if (errorCode(e) === 'TOO_MANY_REQUESTS' && this.step() === 'identifier') this.step.set('code');
      },
    });
  }

  verify(): void {
    this.busy.set(true);
    this.error.set(null);
    this.api.verifyCode(this.identifier.trim(), this.code.trim()).subscribe({
      next: r => {
        this.busy.set(false);
        if (r.alreadyVoted || !r.token) {
          this.session.clear();
          this.alreadyVoted.set(true);
          return;
        }
        this.session.login(r.token, r.firstName);
        this.router.navigate(['/bulletin', 1]);
      },
      error: e => {
        this.busy.set(false);
        this.error.set(errorMessage(e));
      },
    });
  }

  back(): void {
    this.step.set('identifier');
    this.code = '';
    this.info.set(null);
    this.error.set(null);
  }

  private startCooldown(): void {
    this.cooldown.set(60);
    clearInterval(this.timer);
    this.timer = setInterval(() => {
      this.cooldown.update(v => Math.max(v - 1, 0));
      if (this.cooldown() === 0) clearInterval(this.timer);
    }, 1000);
  }
}
