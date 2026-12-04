import { Injectable, computed, signal } from '@angular/core';

import { safeStorage } from './storage';

const KEY = 'vote.admin.session';

interface AdminSessionData { token: string; username: string; fullName: string; }

@Injectable({ providedIn: 'root' })
export class AdminSession {
  readonly data = signal<AdminSessionData | null>(this.load());
  readonly token = computed(() => this.data()?.token ?? null);
  readonly isLoggedIn = computed(() => !!this.data());

  login(d: AdminSessionData): void {
    this.data.set(d);
    safeStorage.set(KEY, JSON.stringify(d));
  }

  logout(): void {
    this.data.set(null);
    safeStorage.remove(KEY);
  }

  private load(): AdminSessionData | null {
    try {
      const raw = safeStorage.get(KEY);
      return raw ? JSON.parse(raw) : null;
    } catch {
      return null;
    }
  }
}
