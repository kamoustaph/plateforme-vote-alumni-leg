import { readFileSync, statSync } from 'node:fs';
import { join } from 'node:path';

import { Browser, Page, expect, test } from '@playwright/test';

/**
 * Vote d'essai avec de faux électeurs (cahier des charges §8), dans un navigateur mobile :
 * préparation par les administrateurs, vote de deux électeurs, refus du double vote,
 * suivi sans résultat intermédiaire, clôture, dépouillement, exports, journal, remise à zéro.
 */
test.describe.configure({ mode: 'serial' });

const DIR = __dirname;
const SHOTS = join(DIR, 'screenshots');
const LOG = join(DIR, 'backend.log');

/** Le canal « log » écrit le code dans les journaux du serveur : on lit le plus récent. */
async function nextCode(previousCount: number): Promise<string> {
  for (let i = 0; i < 50; i++) {
    const codes = [...readFileSync(LOG, 'utf8').matchAll(/Code de vote pour l'électeur n°\d+ : (\d{6})/g)];
    if (codes.length > previousCount) return codes[codes.length - 1][1];
    await new Promise(r => setTimeout(r, 200));
  }
  throw new Error('Code non reçu');
}

function codeCount(): number {
  return [...readFileSync(LOG, 'utf8').matchAll(/Code de vote pour l'électeur/g)].length;
}

/** Heure de Dakar (GMT) au format d'un champ datetime-local. */
function dakarLocal(offsetMinutes: number): string {
  return new Date(Date.now() + offsetMinutes * 60_000).toISOString().slice(0, 16);
}

async function adminLogin(page: Page): Promise<void> {
  await page.goto('/admin/connexion');
  await page.getByLabel('Identifiant').fill('admin');
  await page.getByLabel('Mot de passe').fill('EssaiE2E2026');
  await page.getByRole('button', { name: 'Se connecter' }).click();
  await expect(page.getByRole('heading', { name: 'Tableau de bord' })).toBeVisible();
}

async function voterSignIn(page: Page, identifier: string): Promise<void> {
  await page.goto('/');
  await page.getByRole('link', { name: 'Voter' }).click();
  await page.getByLabel('Adresse e-mail ou numéro WhatsApp').fill(identifier);
  const before = codeCount();
  await page.getByRole('button', { name: 'Recevoir mon code' }).click();
  await expect(page.getByText('Si ce contact figure sur la liste électorale')).toBeVisible();
  await page.getByLabel('Code personnel reçu').fill(await nextCode(before));
  await page.getByRole('button', { name: 'Accéder à mes bulletins' }).click();
}

let admin: Page;

test.beforeAll(async ({ browser }: { browser: Browser }) => {
  admin = await (await browser.newContext({ viewport: { width: 1280, height: 900 }, locale: 'fr-FR' })).newPage();
});

test('1. Préparation : photo, liste électorale, programmation', async () => {
  await adminLogin(admin);
  await expect(admin.getByText('La liste électorale est vide.')).toBeVisible();

  // 13 scrutins de l'annexe, photo carrée
  await admin.getByRole('link', { name: 'Candidat(e)s' }).click();
  await expect(admin.locator('section.card h2')).toHaveCount(13);
  const president = admin.locator('section.card')
    .filter({ has: admin.getByRole('heading', { name: '1. Président(e)', exact: true }) });
  await president.locator('input[type=file]').setInputFiles(join(DIR, 'fixtures/portrait.jpg'));
  await expect(admin.getByText('Photo de Mamadou DIOUF enregistrée')).toBeVisible();
  await expect(president.locator('img.avatar')).toBeVisible();

  // Import de la liste électorale depuis un tableur
  await admin.getByRole('link', { name: 'Liste électorale' }).click();
  await admin.locator('input[type=file]').setInputFiles(join(DIR, 'fixtures/faux-electeurs.csv'));
  await expect(admin.getByText('3 électeur(s) importé(s)')).toBeVisible();
  await expect(admin.getByRole('cell', { name: '+33610000002' })).toBeVisible();

  // Programmation : ouverture immédiate, clôture dans 2 heures
  await admin.getByRole('link', { name: 'Tableau de bord' }).click();
  await expect(admin.getByText('Paramétrage complet')).toBeVisible();
  await admin.getByLabel('Ouverture').fill(dakarLocal(-1));
  await admin.getByLabel('Clôture').fill(dakarLocal(120));
  await admin.getByRole('button', { name: 'Programmer le scrutin' }).click();
  await expect(admin.locator('.badge.OUVERT')).toHaveText('Vote ouvert');
  await admin.screenshot({ path: join(SHOTS, '05-admin-tableau-de-bord.png'), fullPage: true });
});

test('2. Électeur 1 (e-mail) : 13 bulletins, récapitulatif, correction, validation', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Élection des membres du Bureau central' })).toBeVisible();
  await expect(page.getByText('Consignes de vote')).toBeVisible();
  await expect(page.getByText(/Ouverture :/)).toBeVisible();
  await page.screenshot({ path: join(SHOTS, '01-accueil-mobile.png'), fullPage: true });

  await voterSignIn(page, 'awa.essai@exemple.sn');
  for (let i = 1; i <= 13; i++) {
    await expect(page.getByText(`Bulletin ${i} sur 13`)).toBeVisible();
    const yesNo = page.locator('.yesno');
    if (await yesNo.count()) {
      await yesNo.getByText(i === 1 ? 'Contre' : 'Pour', { exact: true }).click();
    } else {
      await page.locator('.options .option').first().click();
    }
    if (i === 1) await page.screenshot({ path: join(SHOTS, '02-bulletin-candidat-unique.png'), fullPage: true });
    if (i === 7) await page.screenshot({ path: join(SHOTS, '03-bulletin-plusieurs-candidats.png'), fullPage: true });
    await page.getByRole('button', { name: i < 13 ? 'Suivant →' : 'Récapitulatif →' }).click();
  }

  // Récapitulatif : correction du choix pour le Secrétaire général
  await expect(page.getByRole('heading', { name: 'Récapitulatif de mon vote' })).toBeVisible();
  await page.getByRole('link', { name: 'Modifier Secrétaire général(e)', exact: true }).click();
  await expect(page.getByText('Bulletin 7 sur 13')).toBeVisible();
  await page.locator('.options .option', { hasText: 'Elhadji Diarga DIOP' }).click();
  await page.getByRole('link', { name: 'Aller directement au récapitulatif' }).click();
  await expect(page.locator('.recap li', { hasText: 'Secrétaire général(e)' }).first()).toContainText('Elhadji Diarga DIOP');
  await page.screenshot({ path: join(SHOTS, '04-recapitulatif.png'), fullPage: true });

  await page.getByRole('button', { name: 'Valider définitivement mon vote' }).click();
  await expect(page.getByText('plus aucune modification ne sera possible')).toBeVisible();
  await page.getByRole('button', { name: 'Oui, envoyer mon vote' }).click();
  await expect(page.getByRole('heading', { name: 'Votre vote a bien été enregistré' })).toBeVisible();
  // La confirmation ne révèle pas le contenu du vote
  await expect(page.locator('main')).not.toContainText('DIOP');
  await expect(page.locator('main')).not.toContainText('Contre');
  await page.screenshot({ path: join(SHOTS, '06-confirmation.png'), fullPage: true });
});

test('3. Électeur 2 (numéro WhatsApp de la diaspora) vote', async ({ page }) => {
  await voterSignIn(page, '+33 6 10 00 00 02');
  for (let i = 1; i <= 13; i++) {
    await expect(page.getByText(`Bulletin ${i} sur 13`)).toBeVisible();
    const yesNo = page.locator('.yesno');
    if (await yesNo.count()) await yesNo.getByText('Pour', { exact: true }).click();
    else await page.locator('.options .option').first().click();
    await page.getByRole('button', { name: i < 13 ? 'Suivant →' : 'Récapitulatif →' }).click();
  }
  await page.getByRole('button', { name: 'Valider définitivement mon vote' }).click();
  await page.getByRole('button', { name: 'Oui, envoyer mon vote' }).click();
  await expect(page.getByRole('heading', { name: 'Votre vote a bien été enregistré' })).toBeVisible();
});

test('4. Un électeur, un vote : reconnexion refusée', async ({ page }) => {
  await page.waitForTimeout(61_000); // délai minimal entre deux codes pour le même électeur
  await voterSignIn(page, 'AWA.ESSAI@exemple.sn');
  await expect(page.getByText('Vous avez déjà voté.')).toBeVisible();
});

test('5. Suivi en temps réel sans résultat intermédiaire, puis clôture manuelle', async () => {
  await admin.getByRole('link', { name: 'Tableau de bord' }).click();
  await admin.reload();
  await expect(admin.locator('.stat', { hasText: 'votants' }).first()).toContainText('2');
  await expect(admin.locator('.stat', { hasText: 'taux de participation' })).toContainText('66,67');

  await admin.getByRole('link', { name: 'Résultats' }).click();
  await expect(admin.getByText("Les résultats ne sont disponibles qu'après la clôture du scrutin")).toBeVisible();

  await admin.getByRole('link', { name: 'Tableau de bord' }).click();
  await admin.getByRole('button', { name: 'Clôturer maintenant…' }).click();
  await admin.getByRole('button', { name: 'Confirmer la clôture' }).click();
  await expect(admin.locator('.badge.CLOS')).toHaveText('Scrutin clos');
});

test('6. Dépouillement, règles de décompte et exports PDF / tableur', async () => {
  await admin.getByRole('link', { name: 'Résultats' }).click();
  await expect(admin.getByRole('heading', { name: 'Liste récapitulative des élu(e)s' })).toBeVisible();
  const elus = admin.locator('section.card', { hasText: 'Liste récapitulative des élu(e)s' });
  // Président(e) : 1 Pour, 1 Contre -> non élu (Pour doit être strictement supérieur)
  await expect(elus.locator('tr', { hasText: 'Président(e)' }).first()).toContainText('Non élu(e)');
  // Secrétaire général(e) : 1 voix chacun pour NDOUR et DIOP -> égalité signalée
  await expect(elus.locator('tr', { hasText: 'Secrétaire général(e)' }).first()).toContainText('Égalité');
  await expect(admin.getByText('Égalité signalée')).toBeVisible();
  // Vice-président(e) – UGB : 2 Pour -> élue avec 100 %
  await expect(elus.locator('tr', { hasText: 'UGB' })).toContainText('Awa DIOUF');
  await expect(elus.locator('tr', { hasText: 'UGB' })).toContainText('100,00 %');
  await expect(admin.getByText('Conforme')).toBeVisible();
  await admin.screenshot({ path: join(SHOTS, '07-admin-resultats.png'), fullPage: true });

  const [pdf] = await Promise.all([admin.waitForEvent('download'), admin.getByRole('button', { name: 'Télécharger le PDF' }).click()]);
  expect(pdf.suggestedFilename()).toBe('resultats-election-bureau-central.pdf');
  const pdfPath = join(SHOTS, 'resultats-essai.pdf');
  await pdf.saveAs(pdfPath);
  expect(readFileSync(pdfPath).subarray(0, 5).toString()).toBe('%PDF-');

  const [xlsx] = await Promise.all([admin.waitForEvent('download'), admin.getByRole('button', { name: 'Télécharger le tableur' }).click()]);
  expect(xlsx.suggestedFilename()).toBe('resultats-election-bureau-central.xlsx');
  const xlsxPath = join(SHOTS, 'resultats-essai.xlsx');
  await xlsx.saveAs(xlsxPath);
  expect(statSync(xlsxPath).size).toBeGreaterThan(4000);
});

test('7. Journal des actions puis remise à zéro', async () => {
  await admin.getByRole('link', { name: 'Journal' }).click();
  for (const label of ['Connexion', 'Photo modifiée', 'Liste électorale importée', 'Programmation du scrutin',
    'Clôture manuelle', 'Urne scellée', 'Export PDF', 'Export tableur']) {
    await expect(admin.getByText(label, { exact: true }).first()).toBeVisible();
  }
  await admin.screenshot({ path: join(SHOTS, '08-admin-journal.png'), fullPage: true });

  await admin.getByRole('link', { name: 'Tableau de bord' }).click();
  await admin.getByLabel("Supprimer aussi la liste électorale (faux électeurs de l'essai)").check();
  await admin.getByLabel('Pour confirmer, saisissez').fill('REMISE A ZERO');
  await admin.getByRole('button', { name: 'Remettre la plateforme à zéro' }).click();
  await expect(admin.getByText('La plateforme a été remise à zéro.')).toBeVisible();
  await expect(admin.locator('.badge.PREPARATION')).toHaveText('En préparation');
  await expect(admin.locator('.stat', { hasText: 'électeurs inscrits' })).toContainText('0');
});
