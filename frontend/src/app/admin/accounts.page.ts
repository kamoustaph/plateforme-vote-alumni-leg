import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { AdminSession } from '../core/admin-session.service';
import { Api } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { AdminAccount } from '../core/models';
import { DialogService } from '../shared/dialog.service';
import { ToastService } from '../shared/toast.service';

/** Comptes des membres du Pôle candidatures : un mot de passe propre à chacun. */
@Component({
  selector: 'app-accounts',
  imports: [FormsModule],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <h1>Comptes administrateurs</h1>
    @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }

    <section class="card">
      <h2>Membres du Pôle candidatures</h2>
      <div class="table-wrap">
        <table>
          <thead><tr><th>Identifiant</th><th>Nom</th><th>État</th><th></th></tr></thead>
          <tbody>
            @for (a of accounts(); track a.id) {
              <tr>
                <td>{{ a.username }}</td><td>{{ a.fullName }}</td>
                <td>
                  @if (!a.active) { <span class="badge red">Désactivé</span> }
                  @else if (a.locked) { <span class="badge PROGRAMME">Verrouillé (15 min)</span> }
                  @else { <span class="badge green">Actif</span> }
                </td>
                <td class="nowrap">
                  @if (a.username !== me()) {
                    <button class="btn link small" type="button" (click)="toggle(a)">{{ a.active ? 'Désactiver' : 'Activer' }}</button>
                    <button class="btn link small" type="button" (click)="resetPwd(a)">Nouveau mot de passe</button>
                  } @else { <span class="small muted">vous</span> }
                </td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    </section>

    <div class="grid-2">
      <section class="card">
        <h2>Ajouter un membre</h2>
        <form (ngSubmit)="create()">
          <div class="field"><label for="nu">Identifiant</label><input id="nu" name="nu" type="text" [(ngModel)]="nu" autocomplete="off" placeholder="ex. fatou.sarr"></div>
          <div class="field"><label for="nf">Nom complet</label><input id="nf" name="nf" type="text" [(ngModel)]="nf"></div>
          <div class="field"><label for="np">Mot de passe initial</label><input id="np" name="np" type="password" [(ngModel)]="np" autocomplete="new-password">
            <p class="hint">10 caractères minimum, lettres et chiffres. À transmettre en privé ; le membre pourra le changer.</p></div>
          <button class="btn" type="submit" [disabled]="busy() || !nu || !nf || !np">Créer le compte</button>
        </form>
      </section>
      <section class="card">
        <h2>Changer mon mot de passe</h2>
        <form (ngSubmit)="changeMine()">
          <div class="field"><label for="cp">Mot de passe actuel</label><input id="cp" name="cp" type="password" [(ngModel)]="cp" autocomplete="current-password"></div>
          <div class="field"><label for="pp">Nouveau mot de passe</label><input id="pp" name="pp" type="password" [(ngModel)]="pp" autocomplete="new-password"></div>
          <button class="btn" type="submit" [disabled]="busy() || !cp || !pp">Modifier</button>
        </form>
      </section>
    </div>
  `,
})
export class AccountsPage implements OnInit {
  private readonly api = inject(Api);
  private readonly session = inject(AdminSession);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  readonly accounts = signal<AdminAccount[]>([]);
  readonly error = signal<string | null>(null);
  readonly busy = signal(false);
  nu = ''; nf = ''; np = ''; cp = ''; pp = '';

  me(): string | undefined {
    return this.session.data()?.username;
  }

  ngOnInit(): void {
    this.load();
  }

  load(): void {
    this.api.accounts().subscribe({ next: a => this.accounts.set(a), error: e => this.error.set(errorMessage(e)) });
  }

  private handle(obs: import('rxjs').Observable<unknown>, msg: string, after?: () => void): void {
    this.busy.set(true);
    this.error.set(null);
    obs.subscribe({
      next: () => { this.busy.set(false); this.toast.success(msg); after?.(); this.load(); },
      error: e => { this.busy.set(false); this.error.set(errorMessage(e)); },
    });
  }

  create(): void {
    this.handle(this.api.createAccount(this.nu, this.nf, this.np), 'Compte créé.', () => { this.nu = this.nf = this.np = ''; });
  }

  async toggle(a: AdminAccount): Promise<void> {
    const ok = await this.dialog.confirm(a.active ? {
      title: 'Désactiver ce compte ?',
      message: 'Le membre perd immédiatement l\'accès à l\'espace d\'administration. Vous pourrez le réactiver.',
      details: [{ label: 'Membre', value: `${a.fullName} (${a.username})` }],
      tone: 'danger',
      confirmLabel: 'Désactiver',
    } : {
      title: 'Réactiver ce compte ?',
      details: [{ label: 'Membre', value: `${a.fullName} (${a.username})` }],
      confirmLabel: 'Réactiver',
    });
    if (ok) this.handle(this.api.setAccountActive(a.id, !a.active), a.active ? 'Compte désactivé.' : 'Compte activé.');
  }

  async resetPwd(a: AdminAccount): Promise<void> {
    const r = await this.dialog.open({
      title: 'Nouveau mot de passe',
      message: `Pour ${a.fullName}. À lui transmettre en privé ; il pourra le changer ensuite.`,
      icon: '🔑',
      confirmLabel: 'Enregistrer',
      fields: [{ key: 'pwd', label: 'Nouveau mot de passe', type: 'password', required: true, autocomplete: 'new-password',
        hint: '10 caractères minimum, lettres et chiffres.' }],
    });
    if (r) this.handle(this.api.resetAccountPassword(a.id, r.values['pwd']), 'Mot de passe réinitialisé.');
  }

  changeMine(): void {
    this.handle(this.api.changeOwnPassword(this.cp, this.pp), 'Mot de passe modifié.', () => { this.cp = this.pp = ''; });
  }
}
