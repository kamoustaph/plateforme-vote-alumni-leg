import { readFileSync, statSync } from 'node:fs';
import { join } from 'node:path';

import { Browser, Page, expect, test } from '@playwright/test';

/**
 * Vote d'essai avec de faux électeurs (cahier des charges §8), dans un navigateur mobile :
 * inscription en ligne obligatoire (avant et pendant le vote), préparation par les
 * administrateurs, vote, refus du double vote, suivi sans résultat intermédiaire, clôture
 * (boîte de dialogue), dépouillement, exports, journal paginé, remise à zéro.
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
  await page.getByRole('link', { name: 'Voter', exact: true }).click();
  await page.getByLabel('Adresse e-mail ou numéro WhatsApp').fill(identifier);
  const before = codeCount();
  await page.getByRole('button', { name: 'Recevoir mon code' }).click();
  await expect(page.getByText('Si ce contact correspond à une inscription')).toBeVisible();
  await page.getByLabel('Code personnel reçu').fill(await nextCode(before));
  await page.getByRole('button', { name: 'Accéder à mes bulletins' }).click();
}

/** Inscription en ligne : formulaire, code reçu par e-mail (ici dans les journaux), confirmation. */
async function register(page: Page, first: string, last: string, phone: string, email: string): Promise<void> {
  await page.goto('/inscription');
  await page.getByLabel('Prénom(s)').fill(first);
  await page.getByLabel('Nom', { exact: true }).fill(last);
  await page.getByLabel('Numéro WhatsApp').fill(phone);
  await page.getByLabel('Adresse e-mail').fill(email);
  await page.getByLabel('Je certifie être membre').check();
  const before = codeCount();
  await page.getByRole('button', { name: 'Recevoir mon code de confirmation' }).click();
  await expect(page.getByText('Un code de confirmation vient d\'être envoyé')).toBeVisible();
  await page.getByLabel('Code de confirmation').fill(await nextCode(before));
  await page.getByRole('button', { name: 'Confirmer mon inscription' }).click();
}

async function voteAll(page: Page, pick: (i: number) => 'Pour' | 'Contre' | 'first'): Promise<void> {
  for (let i = 1; i <= 13; i++) {
    await expect(page.getByText(`Bulletin ${i} sur 13`)).toBeVisible();
    const yesNo = page.locator('.yesno');
    if (await yesNo.count()) {
      const p = pick(i);
      await yesNo.getByText(p === 'first' ? 'Pour' : p, { exact: true }).click();
    } else {
      await page.locator('.options .option').first().click();
    }
    if (i === 1) await page.screenshot({ path: join(SHOTS, '02-bulletin-candidat-unique.png'), fullPage: true });
    if (i === 7) await page.screenshot({ path: join(SHOTS, '03-bulletin-plusieurs-candidats.png'), fullPage: true });
    await page.getByRole('button', { name: i < 13 ? 'Suivant →' : 'Récapitulatif →' }).click();
  }
}

let admin: Page;

test.beforeAll(async ({ browser }: { browser: Browser }) => {
  admin = await (await browser.newContext({ viewport: { width: 1280, height: 900 }, locale: 'fr-FR', reducedMotion: 'reduce' })).newPage();
});

test('1. Préparation : photo, contrôles (aucun inscrit requis), lien d\'inscription', async () => {
  await adminLogin(admin);
  await expect(admin.getByText('Paramétrage complet')).toBeVisible();
  await expect(admin.getByText("Aucun inscrit confirmé pour l'instant")).toBeVisible();

  await admin.getByRole('link', { name: 'Candidat(e)s' }).click();
  await expect(admin.locator('section.card h2')).toHaveCount(13);
  const president = admin.locator('section.card')
    .filter({ has: admin.getByRole('heading', { name: '1. Président(e)', exact: true }) });
  await president.locator('input[type=file]').setInputFiles(join(DIR, 'fixtures/portrait.jpg'));
  await expect(admin.locator('.toast', { hasText: 'Photo de Mamadou DIOUF enregistrée' })).toBeVisible();
  await expect(president.locator('img.avatar')).toBeVisible();

  // Plus d'import : la page « Inscrits » donne le lien à communiquer
  await admin.getByRole('link', { name: 'Inscrits' }).click();
  await expect(admin.getByText(/\/inscription$/)).toBeVisible();
  await expect(admin.locator('input[type=file]')).toHaveCount(0);
});

test('2. Inscription avant l\'ouverture : confirmée, bouton « Voter » disponible à l\'ouverture', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { name: 'Élection des membres du Bureau central' })).toBeVisible();
  await expect(page.getByRole('heading', { name: 'Comment voter' })).toBeVisible();
  await expect(page.getByRole('button', { name: 'Voter — disponible à l\'ouverture' })).toBeDisabled();
  await page.screenshot({ path: join(SHOTS, '00-accueil-avant-ouverture.png'), fullPage: true });
  await page.getByRole('link', { name: 'S\'inscrire pour voter' }).click();
  await expect(page.getByRole('heading', { name: 'Inscription' })).toBeVisible();
  await page.screenshot({ path: join(SHOTS, '09-inscription-formulaire.png'), fullPage: true });

  await register(page, 'Awa', 'ESSAI', '77 100 00 01', 'awa.essai@exemple.sn');
  // Retour à l'accueil : plus de « S'inscrire », seulement « Voter » (actif à l'ouverture)
  await expect(page).toHaveURL(/\/$/);
  await expect(page.getByText('Awa, vous êtes inscrit(e).')).toBeVisible();
  await expect(page.getByRole('link', { name: /S'inscrire/ })).toHaveCount(0);
  await expect(page.getByRole('button', { name: 'Voter — disponible à l\'ouverture' })).toBeDisabled();
  await page.screenshot({ path: join(SHOTS, '10-inscription-confirmee.png'), fullPage: true });

  // Déjà inscrite : refus clair
  await page.goto('/inscription');
  await page.getByLabel('Prénom(s)').fill('Awa');
  await page.getByLabel('Nom', { exact: true }).fill('ESSAI');
  await page.getByLabel('Numéro WhatsApp').fill('77 999 99 99');
  await page.getByLabel('Adresse e-mail').fill('awa.essai@exemple.sn');
  await page.getByLabel('Je certifie être membre').check();
  await page.getByRole('button', { name: 'Recevoir mon code de confirmation' }).click();
  await expect(page.getByText('Vous êtes déjà inscrit(e)')).toBeVisible();
});

test('3. Deuxième inscrit (diaspora) ; base des inscrits côté administrateurs ; programmation', async ({ page }) => {
  await register(page, 'Moussa', 'ESSAI', '+33 6 10 00 00 02', 'moussa.essai@exemple.fr');
  await expect(page.getByText('Moussa, vous êtes inscrit(e).')).toBeVisible();

  await admin.getByRole('link', { name: 'Inscrits' }).click();
  await admin.reload();
  await expect(admin.locator('.stat', { hasText: 'inscrits confirmés' })).toContainText('2');
  await expect(admin.getByRole('cell', { name: '+33610000002' })).toBeVisible();
  await admin.getByRole('button', { name: 'Confirmés' }).click();
  await expect(admin.getByText('1–2 sur 2')).toBeVisible();
  await admin.screenshot({ path: join(SHOTS, '11-admin-inscrits.png'), fullPage: true });
  const [x] = await Promise.all([admin.waitForEvent('download'), admin.getByRole('button', { name: /Exporter la base/ }).click()]);
  expect(x.suggestedFilename()).toBe('base-des-inscrits.xlsx');

  // Programmation via boîte de dialogue : ouverture immédiate, clôture dans 2 heures
  await admin.getByRole('link', { name: 'Tableau de bord' }).click();
  await admin.getByLabel('Ouverture').fill(dakarLocal(-1));
  await admin.getByLabel('Clôture').fill(dakarLocal(120));
  await admin.getByRole('button', { name: 'Programmer le scrutin' }).click();
  const dlg = admin.getByRole('dialog');
  await expect(dlg.getByRole('heading', { name: 'Programmer le scrutin ?' })).toBeVisible();
  await admin.screenshot({ path: join(SHOTS, '12-dialogue-programmation.png') });
  await dlg.getByRole('button', { name: 'Programmer' }).click();
  await expect(admin.locator('.badge.OUVERT')).toHaveText('Vote ouvert');
  await admin.screenshot({ path: join(SHOTS, '05-admin-tableau-de-bord.png'), fullPage: true });
});

test('4. Inscrite 1 : bouton Voter, 13 bulletins, récapitulatif, correction, validation', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByText(/Ouverture :/)).toBeVisible();
  await page.screenshot({ path: join(SHOTS, '01-accueil-mobile.png'), fullPage: true });
  await voterSignIn(page, 'awa.essai@exemple.sn');
  await voteAll(page, i => (i === 1 ? 'Contre' : 'Pour'));

  await expect(page.getByRole('heading', { name: 'Récapitulatif de mon vote' })).toBeVisible();
  await page.getByRole('link', { name: 'Modifier Secrétaire général(e)', exact: true }).click();
  await expect(page.getByText('Bulletin 7 sur 13')).toBeVisible();
  await page.locator('.options .option', { hasText: 'Elhadji Diarga DIOP' }).click();
  await page.getByRole('link', { name: 'Aller directement au récapitulatif' }).click();
  await expect(page.locator('.recap li', { hasText: 'Secrétaire général(e)' }).first()).toContainText('Elhadji Diarga DIOP');
  await page.screenshot({ path: join(SHOTS, '04-recapitulatif.png'), fullPage: true });

  await page.getByRole('button', { name: 'Valider définitivement mon vote' }).click();
  const dlg = page.getByRole('dialog');
  await expect(dlg).toContainText('plus aucune modification ne sera possible');
  await page.screenshot({ path: join(SHOTS, '13-dialogue-validation.png') });
  await dlg.getByRole('button', { name: 'Oui, envoyer mon vote' }).click();
  await expect(page.getByRole('heading', { name: 'Votre vote a bien été enregistré' })).toBeVisible();
  await expect(page.locator('main')).not.toContainText('DIOP');
  await expect(page.locator('main')).not.toContainText('Contre');
  await page.screenshot({ path: join(SHOTS, '06-confirmation.png'), fullPage: true });
});

test('5. Inscrit 2 (numéro WhatsApp de la diaspora) vote', async ({ page }) => {
  await voterSignIn(page, '+33 6 10 00 00 02');
  await voteAll(page, () => 'Pour');
  await page.getByRole('button', { name: 'Valider définitivement mon vote' }).click();
  await page.getByRole('dialog').getByRole('button', { name: 'Oui, envoyer mon vote' }).click();
  await expect(page.getByRole('heading', { name: 'Votre vote a bien été enregistré' })).toBeVisible();
});

test('6. Inscription pendant le vote : redirection directe vers les bulletins', async ({ page }) => {
  await page.goto('/');
  await page.getByRole('link', { name: 'Pas encore inscrit(e) ? S\'inscrire' }).click();
  await register(page, 'Khady', 'ESSAI', '76 100 00 03', 'khady.essai@exemple.sn');
  await expect(page.getByRole('heading', { name: /Inscription confirmée/ })).toBeVisible();
  await expect(page.getByRole('link', { name: 'Voter maintenant' })).toBeVisible();
  await page.screenshot({ path: join(SHOTS, '14-inscription-pendant-le-vote.png'), fullPage: true });
  await expect(page.getByText('Bulletin 1 sur 13')).toBeVisible({ timeout: 10_000 }); // redirection automatique
});

test('7. Un électeur, un vote : reconnexion refusée', async ({ page }) => {
  await page.waitForTimeout(61_000); // délai minimal entre deux codes pour le même électeur
  await voterSignIn(page, 'AWA.ESSAI@exemple.sn');
  await expect(page.getByText('Vous avez déjà voté.')).toBeVisible();
});

test('8. Suivi en temps réel sans résultat intermédiaire, puis clôture (boîte de dialogue)', async () => {
  await admin.getByRole('link', { name: 'Tableau de bord' }).click();
  await admin.reload();
  await expect(admin.locator('.stat', { hasText: 'votants' }).first()).toContainText('2');
  await expect(admin.locator('.stat', { hasText: 'inscrits confirmés' })).toContainText('3');
  await expect(admin.locator('.stat', { hasText: 'taux de participation' })).toContainText('66,67');

  await admin.getByRole('link', { name: 'Résultats' }).click();
  await expect(admin.getByText("Les résultats ne sont disponibles qu'après la clôture du scrutin")).toBeVisible();

  await admin.getByRole('link', { name: 'Tableau de bord' }).click();
  await admin.getByRole('button', { name: 'Clôturer maintenant…' }).click();
  const dlg = admin.getByRole('dialog');
  const go = dlg.getByRole('button', { name: 'Clôturer définitivement' });
  await expect(go).toBeDisabled();
  await dlg.getByLabel('Pour confirmer, saisissez').fill('CLOTURER');
  await admin.screenshot({ path: join(SHOTS, '15-dialogue-cloture.png') });
  await go.click();
  await expect(admin.locator('.badge.CLOS').first()).toHaveText('Scrutin clos');
});

test('9. Dépouillement, règles de décompte et exports PDF / tableur', async () => {
  await admin.getByRole('link', { name: 'Résultats' }).click();
  await expect(admin.getByRole('heading', { name: 'Liste récapitulative des élu(e)s' })).toBeVisible();
  const elus = admin.locator('section.card', { hasText: 'Liste récapitulative des élu(e)s' });
  await expect(elus.locator('tr', { hasText: 'Président(e)' }).first()).toContainText('Non élu(e)');
  await expect(elus.locator('tr', { hasText: 'Secrétaire général(e)' }).first()).toContainText('Égalité');
  await expect(admin.getByText('Égalité signalée')).toBeVisible();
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

test('10. Journal paginé et filtré, puis remise à zéro (boîte de dialogue)', async () => {
  await admin.getByRole('link', { name: 'Journal' }).click();
  for (const label of ['Connexion', 'Photo modifiée', 'Inscription confirmée', 'Programmation du scrutin',
    'Clôture manuelle', 'Urne scellée', 'Export PDF', 'Export tableur']) {
    await expect(admin.locator('tbody').getByText(label, { exact: true }).first()).toBeVisible();
  }
  await expect(admin.getByText(/^1–\d+ sur \d+$/)).toBeVisible();
  await admin.getByLabel('Type d\'action').selectOption({ label: 'Inscription confirmée' });
  await expect(admin.getByText('1–3 sur 3')).toBeVisible();
  await admin.screenshot({ path: join(SHOTS, '08-admin-journal.png'), fullPage: true });
  await admin.getByRole('button', { name: 'Tout afficher' }).click();

  await admin.getByRole('link', { name: 'Tableau de bord' }).click();
  await admin.getByRole('button', { name: 'Remettre la plateforme à zéro…' }).click();
  const dlg = admin.getByRole('dialog');
  await dlg.getByLabel('Supprimer aussi tous les inscrits').check();
  await dlg.getByLabel('Pour confirmer, saisissez').fill('REMISE A ZERO');
  await dlg.getByRole('button', { name: 'Remettre à zéro' }).click();
  await expect(admin.locator('.toast', { hasText: 'La plateforme a été remise à zéro.' })).toBeVisible();
  await expect(admin.locator('.badge.PREPARATION').first()).toHaveText('En préparation');
  await expect(admin.locator('.stat', { hasText: 'inscrits confirmés' })).toContainText('0');
});
