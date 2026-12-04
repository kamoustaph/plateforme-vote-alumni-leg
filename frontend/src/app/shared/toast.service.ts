import { ChangeDetectionStrategy, Component, Injectable, inject, signal } from '@angular/core';

export interface Toast {
  id: number;
  kind: 'success' | 'error' | 'info';
  text: string;
}

/** Notifications courtes, en bas de l'écran, qui disparaissent seules. */
@Injectable({ providedIn: 'root' })
export class ToastService {
  readonly toasts = signal<Toast[]>([]);
  private next = 1;

  success(text: string): void { this.show('success', text); }
  error(text: string): void { this.show('error', text, 7000); }
  info(text: string): void { this.show('info', text); }

  show(kind: Toast['kind'], text: string, ms = 4500): void {
    const id = this.next++;
    this.toasts.update(t => [...t.slice(-3), { id, kind, text }]);
    setTimeout(() => this.dismiss(id), ms);
  }

  dismiss(id: number): void {
    this.toasts.update(t => t.filter(x => x.id !== id));
  }
}

@Component({
  selector: 'app-toast-host',
  changeDetection: ChangeDetectionStrategy.OnPush,
  template: `
    <div class="toasts" aria-live="polite" aria-atomic="false">
      @for (t of service.toasts(); track t.id) {
        <div class="toast" [class]="'toast ' + t.kind" role="status" animate.enter="toast-in" animate.leave="toast-out">
          <span class="toast-icon" aria-hidden="true">{{ t.kind === 'success' ? '✓' : t.kind === 'error' ? '!' : 'i' }}</span>
          <span class="grow">{{ t.text }}</span>
          <button type="button" class="toast-close" (click)="service.dismiss(t.id)" aria-label="Fermer">×</button>
        </div>
      }
    </div>
  `,
})
export class ToastHost {
  readonly service = inject(ToastService);
}
