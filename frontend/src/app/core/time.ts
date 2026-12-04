/**
 * Dates et heures affichées à l'heure de Dakar (fuseau du scrutin), quel que soit le
 * fuseau du téléphone de l'électeur (membres de la diaspora compris).
 */
export const ELECTION_TZ = 'Africa/Dakar';

const dateFmt = new Intl.DateTimeFormat('fr-FR', {
  timeZone: ELECTION_TZ, weekday: 'long', day: 'numeric', month: 'long', year: 'numeric',
});
const timeFmt = new Intl.DateTimeFormat('fr-FR', { timeZone: ELECTION_TZ, hour: '2-digit', minute: '2-digit' });
const shortFmt = new Intl.DateTimeFormat('fr-FR', {
  timeZone: ELECTION_TZ, day: '2-digit', month: '2-digit', year: 'numeric', hour: '2-digit', minute: '2-digit',
});
const secondsFmt = new Intl.DateTimeFormat('fr-FR', {
  timeZone: ELECTION_TZ, day: '2-digit', month: '2-digit', year: 'numeric',
  hour: '2-digit', minute: '2-digit', second: '2-digit',
});

export function formatDate(iso: string | null | undefined): string {
  return iso ? dateFmt.format(new Date(iso)) : '—';
}

export function formatTime(iso: string | null | undefined): string {
  return iso ? timeFmt.format(new Date(iso)).replace(':', '\u00a0h\u00a0') : '—';
}

export function formatDateTime(iso: string | null | undefined): string {
  return iso ? shortFmt.format(new Date(iso)).replace(' ', ' à ') : '—';
}

export function formatDateTimeSeconds(iso: string | null | undefined): string {
  return iso ? secondsFmt.format(new Date(iso)) : '—';
}

/** Décalage (minutes) du fuseau du scrutin par rapport à UTC à un instant donné. */
function tzOffsetMinutes(date: Date, timeZone = ELECTION_TZ): number {
  const parts = new Intl.DateTimeFormat('en-US', {
    timeZone, hourCycle: 'h23', year: 'numeric', month: '2-digit', day: '2-digit',
    hour: '2-digit', minute: '2-digit', second: '2-digit',
  }).formatToParts(date);
  const get = (t: string) => Number(parts.find(p => p.type === t)?.value);
  const asUtc = Date.UTC(get('year'), get('month') - 1, get('day'), get('hour'), get('minute'), get('second'));
  return Math.round((asUtc - date.getTime()) / 60000);
}

/** Valeur d'un champ datetime-local (heure de Dakar) -> ISO UTC. */
export function dakarLocalToIso(local: string): string | null {
  if (!local) return null;
  const [d, t] = local.split('T');
  const [y, m, day] = d.split('-').map(Number);
  const [h, min] = t.split(':').map(Number);
  const guess = Date.UTC(y, m - 1, day, h, min);
  const offset = tzOffsetMinutes(new Date(guess));
  return new Date(guess - offset * 60000).toISOString();
}

/** ISO UTC -> valeur d'un champ datetime-local (heure de Dakar). */
export function isoToDakarLocal(iso: string | null): string {
  if (!iso) return '';
  const date = new Date(iso);
  const shifted = new Date(date.getTime() + tzOffsetMinutes(date) * 60000);
  return shifted.toISOString().slice(0, 16);
}

export function formatPercent(p: number | null | undefined): string {
  return (p ?? 0).toLocaleString('fr-FR', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) + ' %';
}
