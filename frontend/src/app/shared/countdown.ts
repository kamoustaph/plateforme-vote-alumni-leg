import { ChangeDetectionStrategy, Component, DestroyRef, computed, effect, inject, input, output, signal } from '@angular/core';

/**
 * Compte à rebours jusqu'à une date (ouverture du vote), calé sur l'heure du serveur
 * pour ne pas dépendre de l'horloge du téléphone.
 */
@Component({
  selector: 'app-countdown',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    @if (remaining() > 0) {
      <div class="countdown" role="timer" aria-live="off">
        @for (u of units(); track u.label) {
          <div class="cd-unit"><span class="cd-value">{{ u.value }}</span><span class="cd-label">{{ u.label }}</span></div>
        }
      </div>
    }
  `,
})
export class Countdown {
  /** Date cible (ISO). */
  readonly target = input.required<string>();
  /** Heure du serveur au moment du chargement (ISO). */
  readonly serverTime = input<string | null>(null);

  /** Émis une fois quand l'heure cible est atteinte (ex. ouverture du vote). */
  readonly reached = output<void>();

  private readonly now = signal(Date.now());
  private fired = false;
  private readonly loadedAt = Date.now();

  readonly remaining = computed(() => {
    const skew = this.serverTime() ? new Date(this.serverTime()!).getTime() - this.loadedAt : 0;
    return Math.max(0, new Date(this.target()).getTime() - (this.now() + skew));
  });

  readonly units = computed(() => {
    const s = Math.floor(this.remaining() / 1000);
    const d = Math.floor(s / 86400);
    const h = Math.floor((s % 86400) / 3600);
    const m = Math.floor((s % 3600) / 60);
    const sec = s % 60;
    const two = (n: number) => String(n).padStart(2, '0');
    return [
      ...(d > 0 ? [{ value: String(d), label: d > 1 ? 'jours' : 'jour' }] : []),
      { value: two(h), label: 'h' },
      { value: two(m), label: 'min' },
      { value: two(sec), label: 's' },
    ];
  });

  constructor() {
    const timer = setInterval(() => this.now.set(Date.now()), 1000);
    inject(DestroyRef).onDestroy(() => clearInterval(timer));
    effect(() => {
      if (this.remaining() === 0 && !this.fired) {
        this.fired = true;
        // Petite marge pour que le serveur ait bien basculé à « Vote ouvert »
        setTimeout(() => this.reached.emit(), 2000);
      }
    });
  }
}
