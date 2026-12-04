import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Api } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { ElectionInfo } from '../core/models';
import { formatDate, formatTime } from '../core/time';
import { VoterSession } from '../core/voter-session.service';
import { BrandHeader } from '../shared/brand-header';

/** Page d'accueil : logo du Réseau, consignes de vote, date et heures d'ouverture et de clôture. */
@Component({
  selector: 'app-home',
  imports: [RouterLink, BrandHeader],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-brand-header />
    <main class="container">
      <div class="center">
        <img src="logo.jpg" alt="Logo du Réseau des Alumni du LEG" width="120" height="120" style="border-radius:50%;margin-top:1rem">
        <p class="pole">Pôle candidatures</p>
        <h1>{{ info()?.title ?? 'Élection des membres du Bureau central' }}</h1>
        <hr class="title-rule">
      </div>

      @if (error()) {
        <div class="alert error" role="alert">{{ error() }}</div>
      }

      @if (info(); as i) {
        <section class="card sky" aria-labelledby="dates">
          <h2 id="dates" class="sr-only">Dates du scrutin</h2>
          <p class="center"><span class="badge" [class]="'badge ' + i.status">{{ statusLabel(i.status) }}</span></p>
          @if (i.openingAt && i.closingAt) {
            <p class="center" style="margin-bottom:.25rem"><strong>Ouverture :</strong> {{ date(i.openingAt) }} à {{ time(i.openingAt) }}</p>
            <p class="center" style="margin-bottom:.25rem"><strong>Clôture :</strong> {{ date(i.closingAt) }} à {{ time(i.closingAt) }}</p>
            <p class="center small muted">Heures de Dakar (GMT)</p>
          } @else {
            <p class="center">Les dates et heures du scrutin seront communiquées par le Comité électoral.</p>
          }
        </section>

        <div class="actions" style="justify-content:center;margin:1.25rem 0">
          @if (i.status === 'OUVERT') {
            @if (session.isLoggedIn()) {
              <a class="btn block" routerLink="/bulletin/1">Reprendre mon vote</a>
            } @else {
              <a class="btn block" routerLink="/connexion">Voter</a>
            }
          } @else if (i.status === 'CLOS') {
            <div class="alert info block" style="width:100%">Le scrutin est clos. Les résultats seront proclamés par le Comité électoral.</div>
          } @else {
            <div class="alert info" style="width:100%">Le vote n'est pas encore ouvert. Revenez à l'heure d'ouverture.</div>
          }
        </div>
      } @else if (!error()) {
        <p class="center muted">Chargement…</p>
      }

      <section class="card" aria-labelledby="consignes">
        <h2 id="consignes">Consignes de vote</h2>
        <ol style="padding-left:1.2rem;margin:0">
          <li><strong>Identifiez-vous</strong> avec l'adresse e-mail ou le numéro WhatsApp sous lequel vous êtes inscrit(e) sur la liste électorale.</li>
          <li>Vous recevez un <strong>code personnel à usage unique</strong>, valable 10 minutes. Ne le communiquez à personne.</li>
          <li>Vous votez pour <strong>les 13 postes</strong>, vice-présidences comprises : un bulletin par poste.</li>
          <li>Poste à plusieurs candidat(e)s : choisissez <strong>un(e) seul(e)</strong> candidat(e).</li>
          <li>Poste à candidat(e) unique : choisissez <strong>Pour</strong>, <strong>Contre</strong> ou <strong>Neutre</strong>.</li>
          <li>Un <strong>récapitulatif</strong> vous permet de vérifier et de corriger vos choix avant l'envoi.</li>
          <li>Après la <strong>validation définitive</strong>, votre vote ne peut plus être modifié.</li>
        </ol>
        <p class="mt small muted" style="margin-bottom:0">🔒 Votre vote est secret : personne, y compris les administrateurs, ne peut savoir pour qui vous avez voté.</p>
      </section>
    </main>
    <footer class="footer">Réseau des Alumni du LEG de Diourbel — Comité électoral</footer>
  `,
})
export class HomePage implements OnInit {
  private readonly api = inject(Api);
  readonly session = inject(VoterSession);
  readonly info = signal<ElectionInfo | null>(null);
  readonly error = signal<string | null>(null);
  readonly date = formatDate;
  readonly time = formatTime;

  ngOnInit(): void {
    this.api.election().subscribe({
      next: i => this.info.set(i),
      error: e => this.error.set(errorMessage(e)),
    });
  }

  statusLabel(s: string): string {
    return { PREPARATION: 'En préparation', PROGRAMME: 'Ouverture programmée', OUVERT: 'Vote ouvert', CLOS: 'Scrutin clos' }[s] ?? s;
  }
}
