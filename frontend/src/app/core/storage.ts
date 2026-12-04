/** Accès protégé au sessionStorage (navigation privée, stockage désactivé...). */
export const safeStorage = {
  get(key: string): string | null {
    try { return sessionStorage.getItem(key); } catch { return null; }
  },
  set(key: string, value: string): void {
    try { sessionStorage.setItem(key, value); } catch { /* ignoré */ }
  },
  remove(key: string): void {
    try { sessionStorage.removeItem(key); } catch { /* ignoré */ }
  },
};
