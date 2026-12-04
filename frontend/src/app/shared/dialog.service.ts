import { Injectable, signal } from '@angular/core';

export type DialogTone = 'primary' | 'danger' | 'success';

export interface DialogField {
  key: string;
  label: string;
  type?: 'text' | 'email' | 'tel' | 'password';
  value?: string;
  placeholder?: string;
  hint?: string;
  required?: boolean;
  autocomplete?: string;
}

export interface DialogOptions {
  title: string;
  /** Texte principal ; les retours à la ligne sont conservés. */
  message?: string;
  /** Lignes mises en avant (ex. dates programmées, nom de la personne). */
  details?: { label: string; value: string }[];
  tone?: DialogTone;
  icon?: string;
  confirmLabel?: string;
  /** null : pas de bouton d'annulation (simple information). */
  cancelLabel?: string | null;
  fields?: DialogField[];
  /** Texte à recopier exactement pour activer le bouton de confirmation (actions irréversibles). */
  requireText?: string;
  checkbox?: { label: string; checked?: boolean };
}

export interface DialogResult {
  values: Record<string, string>;
  checked: boolean;
}

interface OpenDialog extends DialogOptions {
  resolve: (r: DialogResult | null) => void;
}

/**
 * Boîtes de dialogue de la plateforme (remplacent confirm() et prompt() du navigateur) :
 * confirmation, saisie, action irréversible à recopier. Une seule boîte à la fois.
 */
@Injectable({ providedIn: 'root' })
export class DialogService {
  readonly current = signal<OpenDialog | null>(null);

  open(options: DialogOptions): Promise<DialogResult | null> {
    this.current()?.resolve(null);
    return new Promise(resolve => this.current.set({ ...options, resolve }));
  }

  /** Confirmation simple : vrai si l'utilisateur confirme. */
  async confirm(options: DialogOptions): Promise<boolean> {
    return (await this.open(options)) !== null;
  }

  /** Information : un seul bouton « Compris ». */
  async inform(options: Omit<DialogOptions, 'cancelLabel'>): Promise<void> {
    await this.open({ confirmLabel: 'Compris', ...options, cancelLabel: null });
  }

  close(result: DialogResult | null): void {
    const d = this.current();
    if (!d) return;
    this.current.set(null);
    d.resolve(result);
  }
}
