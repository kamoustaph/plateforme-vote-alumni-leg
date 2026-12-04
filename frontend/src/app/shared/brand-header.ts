import { ChangeDetectionStrategy, Component } from '@angular/core';
import { RouterLink } from '@angular/router';

/** En-tête reprenant l'identité du cahier des charges : logo, Réseau, lycée, Comité électoral. */
@Component({
  selector: 'app-brand-header',
  imports: [RouterLink],
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <header class="brand-header">
      <div class="inner">
        <a routerLink="/" aria-label="Accueil"><img src="logo.jpg" alt="Logo du Lycée d'Enseignement Général de Diourbel" width="48" height="48"></a>
        <div>
          <div class="network">Réseau des Alumni du LEG</div>
          <div class="school">Lycée d'Enseignement Général de Diourbel</div>
          <div class="committee">Comité électoral</div>
        </div>
        <span class="spacer"></span>
        <ng-content />
      </div>
    </header>
  `,
})
export class BrandHeader {}
