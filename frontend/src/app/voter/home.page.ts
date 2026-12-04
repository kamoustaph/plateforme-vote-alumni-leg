import { ChangeDetectionStrategy, Component, OnInit, inject, signal } from '@angular/core';
import { RouterLink } from '@angular/router';

import { Api } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { ElectionInfo } from '../core/models';
import { formatDate, formatTime } from '../core/time';
import { RegistrationMemory } from '../core/registration-memory';
import { VoterSession } from '../core/voter-session.service';
import { BrandHeader } from '../shared/brand-header';
import { Countdown } from '../shared/countdown';

/**
 * Page d'accueil : logo du Réseau, dates du scrutin, boutons « S'inscrire » et « Voter ».
 * L'inscription en ligne est obligatoire avant de voter.
 */
@Component({
  selector: 'app-home',
  imports: [RouterLink, BrandHeader, Countdown],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-brand-header />
    <main class="container">
      <div class="center">
        <img src="logo.jpg" alt="Logo du Réseau des Alumni du LEG" width="120" height="120" style="border-radius:50%;margin-top:1rem" class="anim-up">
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
            <p class="center small muted" style="margin-bottom:0">Heures de Dakar (GMT)</p>
            @if (i.status === 'PROGRAMME') {
              <p class="center small" style="margin:.75rem 0 0"><strong>Ouverture du vote dans</strong></p>
              <app-countdown [target]="i.openingAt" [serverTime]="i.serverTime" (reached)="load()" />
            }
          } @else {
            <p class="center" style="margin-bottom:0">Les dates et heures du scrutin seront communiquées par le Comité électoral.</p>
          }
        </section>

        <div class="hero-actions">
          @if (registered(); as r) {
            <div class="alert success" role="status" style="margin:0">
              ✓ <strong>{{ r.firstName }}, vous êtes inscrit(e).</strong>
              @if (i.status === 'OUVERT') { Le vote est ouvert : cliquez sur « Voter ». }
              @else if (i.status !== 'CLOS') { Revenez à l'ouverture et cliquez sur « Voter ». }
            </div>
          }
          @if (registered() && i.status !== 'CLOS') {
            @if (i.status === 'OUVERT') {
              @if (session.isLoggedIn()) {
                <a class="btn block pulse" routerLink="/bulletin/1">Reprendre mon vote</a>
              } @else {
                <a class="btn block pulse" routerLink="/connexion" [queryParams]="{ id: registered()!.email }">Voter</a>
              }
            } @else {
              <button class="btn block" type="button" disabled>Voter — disponible à l'ouverture</button>
            }
            <p class="center small muted" style="margin:0">
              Pas vous ? <button class="btn link small" type="button" (click)="memory.forget()">Inscrire une autre personne</button>
            </p>
          } @else if (i.status === 'OUVERT') {
            @if (session.isLoggedIn()) {
              <a class="btn block pulse" routerLink="/bulletin/1">Reprendre mon vote</a>
            } @else {
              <a class="btn block pulse" routerLink="/connexion">Voter</a>
            }
            @if (i.registrationOpen) {
              <a class="btn secondary block" routerLink="/inscription">Pas encore inscrit(e) ? S'inscrire</a>
            } @else {
              <p class="center small muted">Les inscriptions sont closes : seuls les membres déjà inscrits peuvent voter.</p>
            }
          } @else if (i.status === 'CLOS') {
            <div class="alert info" style="width:100%">Le scrutin est clos. Les résultats seront proclamés par le Comité électoral.</div>
          } @else {
            @if (i.registrationOpen) {
              <a class="btn block pulse" routerLink="/inscription">S'inscrire pour voter</a>
            } @else {
              <div class="alert warning">Les inscriptions sont actuellement fermées. Renseignez-vous auprès du Comité électoral.</div>
            }
            <button class="btn secondary block" type="button" disabled>Voter — disponible à l'ouverture</button>
            <p class="center small muted" style="margin:0">Déjà inscrit(e) ? Revenez à l'ouverture et cliquez sur « Voter ».</p>
          }
        </div>
      } @else if (!error()) {
        <div class="skeleton lg" aria-hidden="true"></div>
        <div class="skeleton" style="height:56px" aria-hidden="true"></div>
        <p class="sr-only">Chargement…</p>
      }

      <section class="card" aria-labelledby="consignes">
        <h2 id="consignes">Comment voter</h2>
        <ol style="padding-left:1.2rem;margin:0">
          <li><strong>Inscrivez-vous</strong> (une seule fois) : prénom(s), nom, numéro WhatsApp et adresse e-mail.
            Confirmez avec le <strong>code reçu par e-mail</strong>. Sans confirmation, l'inscription n'est pas valable.</li>
          <li>À l'ouverture du scrutin, cliquez sur <strong>Voter</strong> et identifiez-vous avec l'adresse e-mail de votre inscription.</li>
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
  readonly memory = inject(RegistrationMemory);
  readonly registered = this.memory.current;
  readonly info = signal<ElectionInfo | null>(null);
  readonly error = signal<string | null>(null);
  readonly date = formatDate;
  readonly time = formatTime;

  ngOnInit(): void {
    this.load();
  }

  /** (Re)charge l'état du scrutin ; appelé aussi à la fin du compte à rebours pour activer « Voter ». */
  load(): void {
    this.api.election().subscribe({
      next: i => this.info.set(i),
      error: e => this.error.set(errorMessage(e)),
    });
  }

  statusLabel(s: string): string {
    return { PREPARATION: 'En préparation', PROGRAMME: 'Ouverture programmée', OUVERT: 'Vote ouvert', CLOS: 'Scrutin clos' }[s] ?? s;
  }
}
