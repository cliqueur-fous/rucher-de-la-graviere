import { test } from 'node:test';
import assert from 'node:assert/strict';
import { formatMarketDate, getNextMarketDate, isMarketSeason } from './market.ts';

const pad = (n: number) => String(n).padStart(2, '0');
const day = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;

// [maintenant, prochain marché attendu, en saison]
const cases: [Date, string, boolean][] = [
  [new Date(2026, 0, 10), '2026-04-12', false], // janvier : reprise en avril
  [new Date(2026, 2, 31, 23, 59), '2026-04-12', false], // veille du 1er avril
  [new Date(2026, 3, 1), '2026-04-12', true], // 1er avril : saison ouverte
  [new Date(2026, 3, 12, 10, 30), '2026-04-12', true], // jour du marché, en matinée
  [new Date(2026, 3, 13), '2026-05-10', true], // lendemain : marché de mai
  [new Date(2026, 5, 15), '2026-07-12', true], // après le marché de juin
  [new Date(2025, 5, 2), '2025-06-08', true], // juin 2025 commence un dimanche
  [new Date(2026, 9, 11, 18), '2026-10-11', true], // dernier marché de la saison
  [new Date(2026, 9, 12), '2027-04-11', false], // lendemain du dernier marché
  [new Date(2026, 9, 25), '2027-04-11', false], // fin octobre
  [new Date(2026, 11, 31), '2027-04-11', false], // 31 décembre
];

for (const [now, expected, inSeason] of cases) {
  test(`le ${day(now)} à ${pad(now.getHours())}h${pad(now.getMinutes())} : prochain marché ${expected}, ${inSeason ? 'en saison' : 'hors saison'}`, () => {
    const next = getNextMarketDate(now);
    assert.equal(day(next), expected);
    assert.equal(next.getDay(), 0, 'le marché tombe un dimanche');
    assert.ok(next.getDate() >= 8 && next.getDate() <= 14, 'c’est le 2e dimanche du mois');
    assert.equal(isMarketSeason(now), inSeason);
  });
}

test('formatMarketDate : année seulement hors saison', () => {
  assert.equal(formatMarketDate(new Date(2027, 3, 11), true), 'dimanche 11 avril 2027');
  assert.equal(formatMarketDate(new Date(2026, 4, 10), false), 'dimanche 10 mai');
});
