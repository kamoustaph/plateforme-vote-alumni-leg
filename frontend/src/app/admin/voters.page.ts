import { ChangeDetectionStrategy, Component, OnInit, computed, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';

import { Api, saveBlob } from '../core/api.service';
import { errorMessage } from '../core/errors';
import { Page, Participation, VoterSort, VoterStatusFilter, VoterView } from '../core/models';
import { formatDateTime } from '../core/time';
import { DialogService } from '../shared/dialog.service';
import { Pager } from '../shared/pager';
import { ToastService } from '../shared/toast.service';

const FILTERS: { value: VoterStatusFilter; label: string }[] = [
  { value: 'TOUS', label: 'Tous' },
  { value: 'CONFIRMES', label: 'Confirmés' },
  { value: 'EN_ATTENTE', label: 'En attente' },
  { value: 'VOTANTS', label: 'Ont voté' },
  { value: 'NON_VOTANTS', label: 'N\'ont pas encore voté' },
];

/**
 * Base des inscrits : chaque membre s'inscrit lui-même en ligne (plus d'import de liste).
 * Les inscrits sont conservés et forment la base de référence des membres du Réseau.
 * Contacts visibles des seuls administrateurs.
 */
@Component({
  selector: 'app-voters',
  imports: [FormsModule, Pager],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="toolbar">
      <h1 style="margin:0">Inscrits</h1>
      <button class="btn secondary small" type="button" (click)="exportXlsx()" [disabled]="exporting()">
        {{ exporting() ? 'Préparation…' : '⬇ Exporter la base (.xlsx)' }}
      </button>
    </div>
    <p class="muted">Chaque membre s'inscrit lui-même ; l'inscription est valable après confirmation par le code reçu par e-mail.
      Seuls les inscrits confirmés peuvent voter. Cette base est conservée comme base de référence des membres.</p>
    @if (error()) { <div class="alert error" role="alert">{{ error() }}</div> }

    @if (stats(); as s) {
      <section class="stats" aria-label="Inscriptions">
        <div class="stat accent"><div class="value">{{ s.registered }}</div><div class="label">inscrits confirmés</div></div>
        <div class="stat"><div class="value">{{ s.pending }}</div><div class="label">en attente de confirmation</div></div>
        <div class="stat"><div class="value">{{ s.voted }}</div><div class="label">ont voté</div></div>
      </section>
    }

    <section class="card">
      <h2>Lien d'inscription à communiquer aux membres</h2>
      <div class="share">
        <code>{{ link }}</code>
        <button class="btn small" type="button" (click)="copy()">{{ copied() ? '✓ Copié' : 'Copier' }}</button>
      </div>
      <p class="small muted" style="margin:.5rem 0 0">À partager sur les groupes WhatsApp du Réseau. Les inscriptions restent possibles
        pendant le vote, sauf si vous les fermez depuis le tableau de bord.</p>
    </section>

    <section class="card">
      <div class="toolbar">
        <div class="chips" role="group" aria-label="Filtrer">
          @for (f of filters; track f.value) {
            <button type="button" class="chip" [class.active]="status() === f.value" [attr.aria-pressed]="status() === f.value"
                    (click)="setStatus(f.value)">{{ f.label }}</button>
          }
        </div>
      </div>
      <div class="toolbar mt">
        <input class="grow" type="search" [(ngModel)]="q" (ngModelChange)="search()" placeholder="Rechercher (nom, e-mail, numéro)" aria-label="Rechercher">
        <select [(ngModel)]="sort" (ngModelChange)="goto(0)" aria-label="Trier" style="width:auto">
          <option value="RECENTS">Plus récents d'abord</option>
          <option value="NOM">Ordre alphabétique</option>
        </select>
        <select [(ngModel)]="size" (ngModelChange)="goto(0)" aria-label="Lignes par page" style="width:auto">
          <option [ngValue]="25">25 par page</option>
          <option [ngValue]="50">50 par page</option>
          <option [ngValue]="100">100 par page</option>
        </select>
      </div>
      <div class="table-wrap mt">
        <table>
          <thead><tr><th>Prénom(s)</th><th>Nom</th><th>WhatsApp</th><th>E-mail</th><th>Inscrit(e) le</th><th>Inscription</th><th>A voté</th><th></th></tr></thead>
          <tbody>
            @for (v of page()?.items ?? []; track v.id) {
              <tr>
                <td>{{ v.firstName }}</td><td>{{ v.lastName }}</td>
                <td class="nowrap">{{ v.whatsapp ?? '—' }}</td><td>{{ v.email ?? '—' }}</td>
                <td class="nowrap small">{{ dt(v.registeredAt) }}</td>
                <td>@if (v.confirmed) { <span class="badge green">Confirmée</span> } @else { <span class="badge amber">En attente</span> }</td>
                <td>@if (v.hasVoted) { <span class="badge green">Oui</span> } @else { <span class="muted">Non</span> }</td>
                <td class="nowrap">
                  <button class="btn link small" type="button" (click)="edit(v)">Corriger</button>
                  @if (!v.hasVoted) {
                    <button class="btn link small" style="color:var(--red)" type="button" (click)="remove(v)">Supprimer</button>
                  }
                </td>
              </tr>
            } @empty {
              <tr><td colspan="8" class="muted center">{{ loading() ? 'Chargement…' : 'Aucun inscrit pour ce filtre.' }}</td></tr>
            }
          </tbody>
        </table>
      </div>
      @if (page(); as p) {
        <app-pager [page]="p.page" [size]="p.size" [total]="p.total" (pageChange)="goto($event)" />
      }
    </section>
  `,
})
export class VotersPage implements OnInit {
  private readonly api = inject(Api);
  private readonly dialog = inject(DialogService);
  private readonly toast = inject(ToastService);
  readonly filters = FILTERS;
  readonly page = signal<Page<VoterView> | null>(null);
  readonly stats = signal<Participation | null>(null);
  readonly status = signal<VoterStatusFilter>('TOUS');
  readonly error = signal<string | null>(null);
  readonly loading = signal(false);
  readonly exporting = signal(false);
  readonly copied = signal(false);
  readonly dt = formatDateTime;
  readonly link = `${location.origin}/inscription`;
  q = '';
  sort: VoterSort = 'RECENTS';
  size = 25;
  private searchTimer?: ReturnType<typeof setTimeout>;
  readonly currentPage = computed(() => this.page()?.page ?? 0);

  ngOnInit(): void {
    this.goto(0);
  }

  goto(n: number): void {
    this.loading.set(true);
    this.api.voters(this.q, this.status(), this.sort, n, this.size).subscribe({
      next: p => { this.loading.set(false); this.page.set(p); },
      error: e => { this.loading.set(false); this.error.set(errorMessage(e)); },
    });
    this.api.participation().subscribe({ next: s => this.stats.set(s) });
  }

  setStatus(s: VoterStatusFilter): void {
    this.status.set(s);
    this.goto(0);
  }

  search(): void {
    clearTimeout(this.searchTimer);
    this.searchTimer = setTimeout(() => this.goto(0), 250);
  }

  async copy(): Promise<void> {
    try {
      await navigator.clipboard.writeText(this.link);
      this.copied.set(true);
      setTimeout(() => this.copied.set(false), 2000);
    } catch {
      this.toast.info('Copie impossible : sélectionnez le lien et copiez-le manuellement.');
    }
  }

  exportXlsx(): void {
    this.exporting.set(true);
    this.api.download('/api/admin/voters/export.xlsx').subscribe({
      next: b => { this.exporting.set(false); saveBlob(b, 'base-des-inscrits.xlsx'); this.toast.success('Base des inscrits exportée.'); },
      error: e => { this.exporting.set(false); this.toast.error(errorMessage(e)); },
    });
  }

  async edit(v: VoterView): Promise<void> {
    const r = await this.dialog.open({
      title: 'Corriger une inscription',
      message: 'À utiliser pour une faute de frappe signalée par le membre. '
        + 'Si l\'adresse e-mail change, le membre devra confirmer à nouveau son inscription.',
      icon: '✎',
      confirmLabel: 'Enregistrer',
      fields: [
        { key: 'firstName', label: 'Prénom(s)', value: v.firstName, required: true },
        { key: 'lastName', label: 'Nom', value: v.lastName, required: true },
        { key: 'whatsapp', label: 'Numéro WhatsApp', type: 'tel', value: v.whatsapp ?? '', required: true },
        { key: 'email', label: 'Adresse e-mail', type: 'email', value: v.email ?? '', required: true },
      ],
    });
    if (!r) return;
    this.api.updateVoter(v.id, r.values as Partial<VoterView>).subscribe({
      next: u => {
        this.toast.success(u.confirmed ? 'Inscription corrigée.' : 'Inscription corrigée : nouvelle confirmation nécessaire.');
        this.goto(this.currentPage());
      },
      error: e => this.toast.error(errorMessage(e)),
    });
  }

  async remove(v: VoterView): Promise<void> {
    const ok = await this.dialog.confirm({
      title: 'Supprimer cette inscription ?',
      message: 'À réserver aux doublons ou aux personnes qui ne sont pas membres du Réseau. Cette action est journalisée.',
      details: [
        { label: 'Nom', value: `${v.firstName} ${v.lastName}` },
        { label: 'E-mail', value: v.email ?? '—' },
        { label: 'WhatsApp', value: v.whatsapp ?? '—' },
      ],
      tone: 'danger',
      confirmLabel: 'Supprimer',
    });
    if (!ok) return;
    this.api.deleteVoter(v.id).subscribe({
      next: () => { this.toast.success('Inscription supprimée.'); this.goto(this.currentPage()); },
      error: e => this.toast.error(errorMessage(e)),
    });
  }
}
