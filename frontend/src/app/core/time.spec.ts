import { dakarLocalToIso, formatDateTime, formatPercent, formatTime, isoToDakarLocal } from './time';

describe('Heures du scrutin (Dakar)', () => {
  it('convertit un champ datetime-local (heure de Dakar) en ISO UTC et inversement', () => {
    const iso = dakarLocalToIso('2026-12-20T08:00');
    expect(iso).toBe('2026-12-20T08:00:00.000Z'); // Dakar = GMT toute l'année
    expect(isoToDakarLocal(iso)).toBe('2026-12-20T08:00');
    expect(dakarLocalToIso('')).toBeNull();
    expect(isoToDakarLocal(null)).toBe('');
  });

  it("affiche l'heure de Dakar quel que soit le fuseau du téléphone", () => {
    expect(formatTime('2026-12-20T18:30:00Z')).toBe('18\u00a0h\u00a030');
    expect(formatDateTime('2026-12-20T08:05:00Z')).toBe('20/12/2026 à 08:05');
  });

  it('formate les pourcentages à la française', () => {
    expect(formatPercent(83.333)).toMatch(/^83,33\s%$/);
    expect(formatPercent(null)).toMatch(/^0,00\s%$/);
  });
});
