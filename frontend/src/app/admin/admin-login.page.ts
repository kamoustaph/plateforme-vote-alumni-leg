import { ChangeDetectionStrategy, Component, inject, input, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';

import { AdminSession } from '../core/admin-session.service';
import { Api } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { BrandHeader } from '../shared/brand-header';

@Component({
  selector: 'app-admin-login',
  imports: [FormsModule, BrandHeader],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-brand-header />
    <main class="container" style="max-width:460px">
      <p class="pole">Pôle candidatures</p>
      <h1 class="center">Espace administrateurs</h1>
      <hr class="title-rule">
      @if (expire()) { <div class="alert info">Session expirée : reconnectez-vous.</div> }
      @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }
      <form class="card" (ngSubmit)="submit()">
        <div class="field">
          <label for="u">Identifiant</label>
          <input id="u" name="u" type="text" [(ngModel)]="username" autocomplete="username" autocapitalize="off" required>
        </div>
        <div class="field">
          <label for="p">Mot de passe</label>
          <input id="p" name="p" type="password" [(ngModel)]="password" autocomplete="current-password" required>
        </div>
        <button class="btn block" type="submit" [disabled]="busy() || !username || !password">
          {{ busy() ? 'Connexion…' : 'Se connecter' }}
        </button>
      </form>
      <p class="small muted center">Accès réservé aux membres du Pôle candidatures. Chaque connexion est journalisée.</p>
    </main>
  `,
})
export class AdminLoginPage {
  private readonly api = inject(Api);
  private readonly session = inject(AdminSession);
  private readonly router = inject(Router);
  readonly expire = input<string | undefined>();
  readonly busy = signal(false);
  readonly error = signal<string | null>(null);
  username = '';
  password = '';

  submit(): void {
    this.busy.set(true);
    this.error.set(null);
    this.api.login(this.username.trim(), this.password).subscribe({
      next: r => {
        this.session.login({ token: r.token, username: r.username, fullName: r.fullName });
        this.router.navigate(['/admin/tableau-de-bord']);
      },
      error: e => {
        this.busy.set(false);
        this.password = '';
        this.error.set(errorMessage(e));
      },
    });
  }
}
