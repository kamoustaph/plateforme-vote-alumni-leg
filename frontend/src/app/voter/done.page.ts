import { ChangeDetectionStrategy, Component, OnInit, inject, input } from '@angular/core';
import { RouterLink } from '@angular/router';

import { VoterSession } from '../core/voter-session.service';
import { BrandHeader } from '../shared/brand-header';

/** Confirmation : le vote est enregistré, sans en révéler le contenu. */
@Component({
  selector: 'app-done',
  imports: [RouterLink, BrandHeader],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <app-brand-header />
    <main class="container center">
      <div class="card" style="margin-top:2rem;border-top:5px solid var(--green)">
        <svg class="check-anim" viewBox="0 0 84 84" aria-hidden="true"><circle cx="42" cy="42" r="39"/><path d="M25 43 l12 12 l22 -24"/></svg>
        @if (deja()) {
          <h1>Vous avez déjà voté</h1>
          <p>Votre vote avait déjà été enregistré. Il ne peut plus être modifié.</p>
        } @else {
          <h1>Votre vote a bien été enregistré</h1>
          <p>Merci pour votre participation à l'élection des membres du Bureau central.</p>
        }
        <p class="small muted">Votre vote est secret : son contenu n'est ni affiché ni conservé avec votre identité.
          Vous pouvez fermer cette page.</p>
        <a class="btn secondary" routerLink="/">Retour à l'accueil</a>
      </div>
    </main>
  `,
})
export class DonePage implements OnInit {
  readonly deja = input<string | undefined>();
  private readonly session = inject(VoterSession);

  ngOnInit(): void {
    this.session.clear();
  }
}
