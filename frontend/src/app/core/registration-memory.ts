import { Injectable, signal } from '@angular/core';

const KEY = 'vote.inscription';

export interface RememberedRegistration { firstName: string; email: string; }

/**
 * Mémorise sur l'appareil qu'une inscription a été confirmée, pour que l'accueil
 * propose directement « Voter » (et plus « S'inscrire »), même plusieurs jours après.
 * Rien d'autre n'est conservé (ni code, ni numéro).
 */
@Injectable({ providedIn: 'root' })
export class RegistrationMemory {
  readonly current = signal<RememberedRegistration | null>(this.read());

  remember(firstName: string, email: string): void {
    const r = { firstName, email };
    try { localStorage.setItem(KEY, JSON.stringify(r)); } catch { /* stockage indisponible */ }
    this.current.set(r);
  }

  forget(): void {
    try { localStorage.removeItem(KEY); } catch { /* ignoré */ }
    this.current.set(null);
  }

  private read(): RememberedRegistration | null {
    try {
      const r = JSON.parse(localStorage.getItem(KEY) ?? 'null');
      return r && typeof r.email === 'string' ? r : null;
    } catch {
      return null;
    }
  }
}
