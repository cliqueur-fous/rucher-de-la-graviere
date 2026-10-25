// Marché de Condé-en-Brie : 2e dimanche du mois, d'avril à octobre.
const FIRST_MONTH = 3; // avril
const LAST_MONTH = 9; // octobre

function secondSunday(year: number, month: number): Date {
  const firstDay = new Date(year, month, 1).getDay(); // 0 = dimanche
  return new Date(year, month, 1 + ((7 - firstDay) % 7) + 7);
}

/** Date du prochain marché, le jour même compris. */
export function getNextMarketDate(now: Date = new Date()): Date {
  const today = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  for (let month = Math.max(today.getMonth(), FIRST_MONTH); month <= LAST_MONTH; month++) {
    const date = secondSunday(today.getFullYear(), month);
    if (date >= today) return date;
  }
  return secondSunday(today.getFullYear() + 1, FIRST_MONTH);
}

/** Vrai du 1er avril jusqu'au marché d'octobre inclus. */
export function isMarketSeason(now: Date = new Date()): boolean {
  return now.getMonth() >= FIRST_MONTH && getNextMarketDate(now).getFullYear() === now.getFullYear();
}

/** « dimanche 11 avril », ou « dimanche 11 avril 2027 » avec l'année. */
export function formatMarketDate(date: Date, withYear: boolean): string {
  const options: Intl.DateTimeFormatOptions = { weekday: 'long', day: 'numeric', month: 'long' };
  if (withYear) options.year = 'numeric';
  return date.toLocaleDateString('fr-FR', options);
}
