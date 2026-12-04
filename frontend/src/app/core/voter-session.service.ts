import { Injectable, computed, signal } from '@angular/core';

import { Answer, BallotContest, Choice } from './models';
import { safeStorage } from './storage';

const TOKEN_KEY = 'vote.voter.token';
const NAME_KEY = 'vote.voter.name';
const CHOICES_KEY = 'vote.voter.choices';

/**
 * Session de l'électeur : jeton, bulletins reçus et choix en cours (avant validation).
 * Les choix sont gardés dans l'onglet (sessionStorage) pour survivre à un rechargement,
 * et effacés dès la validation définitive ou la déconnexion.
 */
@Injectable({ providedIn: 'root' })
export class VoterSession {
  readonly token = signal<string | null>(safeStorage.get(TOKEN_KEY));
  readonly firstName = signal<string>(safeStorage.get(NAME_KEY) ?? '');
  readonly contests = signal<BallotContest[]>([]);
  readonly choices = signal<Record<number, Choice>>(this.loadChoices());

  readonly isLoggedIn = computed(() => !!this.token());
  readonly answeredCount = computed(() =>
    this.contests().filter(c => !!this.choices()[c.id]).length);
  readonly complete = computed(() =>
    this.contests().length > 0 && this.answeredCount() === this.contests().length);

  login(token: string, firstName: string): void {
    this.clear();
    this.token.set(token);
    this.firstName.set(firstName);
    safeStorage.set(TOKEN_KEY, token);
    safeStorage.set(NAME_KEY, firstName);
  }

  choose(contestId: number, value: { candidateId?: number; answer?: Answer }): void {
    const next = { ...this.choices(), [contestId]: { contestId, ...value } };
    this.choices.set(next);
    safeStorage.set(CHOICES_KEY, JSON.stringify(next));
  }

  choiceFor(contestId: number): Choice | undefined {
    return this.choices()[contestId];
  }

  /** Liste ordonnée des choix, telle qu'envoyée au serveur. */
  orderedChoices(): Choice[] {
    return this.contests().map(c => this.choices()[c.id]).filter((c): c is Choice => !!c);
  }

  clear(): void {
    this.token.set(null);
    this.firstName.set('');
    this.contests.set([]);
    this.choices.set({});
    safeStorage.remove(TOKEN_KEY);
    safeStorage.remove(NAME_KEY);
    safeStorage.remove(CHOICES_KEY);
  }

  private loadChoices(): Record<number, Choice> {
    try {
      return JSON.parse(safeStorage.get(CHOICES_KEY) ?? '{}');
    } catch {
      return {};
    }
  }
}
