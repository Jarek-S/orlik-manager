import { expect, test, type Page } from '@playwright/test';
import { anna, jan, signIn, verificationLink } from './sign-in';

/** Anna's new group with one player without an account; returns the group's name and the path of that player's link. */
async function invite(page: Page, playerName: string) {
  const name = `Ekipa E2E ${Date.now()}`;
  await signIn(page, anna);
  await page.getByRole('link', { name: 'Załóż grupę' }).click();
  await page.getByLabel('Nazwa grupy').fill(name);
  await page.getByLabel('Twoje imię lub pseudonim w grupie').fill('Ania');
  await page.getByRole('button', { name: 'Załóż grupę' }).click();
  await page.getByRole('button', { name: 'Dodaj zawodnika' }).click();
  await page.getByLabel('Imię lub pseudonim').fill(playerName);
  await page.getByLabel('Numer', { exact: true }).fill('7');
  await page.keyboard.press('Enter');
  await page.getByRole('button', { name: `Zaproś: ${playerName}` }).click();
  const link = page.getByRole('textbox', { name: 'Kopiuj link' });
  await expect(link).toHaveValue(/^http:\/\/localhost:4200\/invite\/[\w-]{43}$/);
  await expect(page.getByRole('button', { name: 'Cofnij zaproszenie' })).toBeInViewport({
    ratio: 1,
  });
  return { name, path: new URL(await link.inputValue()).pathname };
}

test('an invited person signs in, comes back and joins the group', async ({ page, browser }) => {
  const { name, path } = await invite(page, 'Janek');
  const guest = await (await browser.newContext()).newPage();
  await guest.goto(path);
  await expect(guest.getByRole('heading', { name })).toBeVisible();
  await expect(guest.getByRole('main')).not.toContainText('Janek');

  await guest.getByRole('button', { name: 'Zaloguj się lub załóż konto' }).click();
  await guest.locator('#username').fill(jan.email);
  await guest.locator('#password').fill(jan.password);
  await guest.locator('#kc-login').click();
  await expect(guest).toHaveURL(new RegExp(`${path}$`));
  await expect(guest.getByLabel('Twoje imię lub pseudonim w grupie')).toHaveValue('Janek');
  await guest.getByRole('button', { name: 'Dołącz' }).click();

  await expect(guest.getByRole('heading', { level: 1, name })).toBeVisible();
  await expect(guest.getByTestId('my-role')).toContainText('zawodnik');
  await expect(guest.getByTestId('players').getByRole('listitem')).toHaveText([
    /Ania/,
    /7\s*Janek\s*\(Ty\)/,
  ]);

  // Their own profile is theirs to change, nobody else's
  await expect(guest.getByRole('button', { name: 'Edytuj: Ania' })).toHaveCount(0);
  await guest.getByRole('button', { name: 'Edytuj: Janek' }).click();
  await guest.getByLabel('Numer', { exact: true }).fill('10');
  await guest.getByLabel('Rok urodzenia', { exact: true }).fill('1985');
  await guest.getByLabel('Wzrost (cm)').fill('180');
  await expect(guest.getByLabel('Tylko ja, właściciel i admini')).toBeChecked();
  await guest.getByRole('button', { name: 'Zapisz' }).click();
  await expect(guest.getByTestId('players')).toContainText(/10\s*Janek\s*\(Ty\)\s*1985 · 180 cm/);
  await guest.getByRole('button', { name: 'Edytuj: Janek' }).click();
  await guest.getByLabel('Cała grupa').check();
  await guest.getByRole('button', { name: 'Zapisz' }).click();
  await expect(guest.getByRole('button', { name: 'Zapisz' })).toHaveCount(0);
  await guest.reload();
  await guest.getByRole('button', { name: 'Edytuj: Janek' }).click();
  await expect(guest.getByLabel('Cała grupa')).toBeChecked();

  // The link is used up: it leads the same person to the group and nobody else anywhere
  await guest.goto(path);
  await expect(guest).toHaveURL(/\/groups\//);
  const other = await (await browser.newContext()).newPage();
  await other.goto(path);
  await expect(other.getByRole('alert')).toContainText('Poproś o nowy link');

  // The wrong person joined: the owner detaches the account
  await page.reload();
  await page.getByRole('button', { name: 'Edytuj: Janek' }).click();
  await page.getByRole('button', { name: 'Odłącz konto' }).click();
  await page.getByRole('button', { name: 'Tak, odłącz' }).click();
  await expect(page.getByTestId('players')).toContainText('bez konta');
  await expect(page.getByRole('button', { name: 'Zaproś: Janek' })).toBeVisible();
  await guest.reload();
  await expect(guest.getByRole('alert')).toBeVisible();
});

test('a removed person loses the group, returns with a new link and leaves on their own', async ({
  page,
  browser,
}) => {
  const { name, path } = await invite(page, 'Janek');
  const guest = await (await browser.newContext()).newPage();
  await signIn(guest, jan);
  const join = async (link: string) => {
    await guest.goto(link);
    await guest.getByRole('button', { name: 'Dołącz' }).click();
    await expect(guest.getByRole('heading', { level: 1, name })).toBeVisible();
  };
  await join(path);

  await page.reload();
  await page.getByRole('button', { name: 'Edytuj: Janek' }).click();
  await page.getByRole('button', { name: 'Usuń z grupy' }).click();
  await page.getByRole('button', { name: 'Tak, usuń' }).click();
  await expect(page.getByTestId('players').getByRole('listitem')).toHaveCount(1);
  await guest.reload();
  await expect(guest.getByRole('alert')).toBeVisible();
  await guest.goto(path);
  await expect(guest.getByRole('alert')).toContainText('Poproś o nowy link');

  const former = page.getByTestId('former-players');
  await former.getByText('Byli zawodnicy (1)').click();
  await former.getByRole('button', { name: 'Przywróć: Janek' }).click();
  await expect(former).toHaveCount(0);
  await page.getByRole('button', { name: 'Zaproś: Janek' }).click();
  const link = page.getByRole('textbox', { name: 'Kopiuj link' });
  await expect(link).toHaveValue(/invite/);
  await join(new URL(await link.inputValue()).pathname);

  await guest.getByRole('button', { name: 'Opuść grupę' }).click();
  await guest.getByRole('button', { name: 'Tak, opuść' }).click();
  await expect(guest).toHaveURL('http://localhost:4200/');
  await expect(guest.getByRole('link', { name })).toHaveCount(0);
  await page.reload();
  await former.getByText('Byli zawodnicy (1)').click();
  await former.getByRole('button', { name: 'Usuń na stałe: Janek' }).click();
  await former.getByRole('button', { name: 'Tak, usuń na stałe' }).click();
  await expect(former).toHaveCount(0);
});

test('the owner makes a member an admin, hands the group over and leaves', async ({
  page,
  browser,
}) => {
  const { name, path } = await invite(page, 'Janek');
  const guest = await (await browser.newContext()).newPage();
  await signIn(guest, jan);
  await guest.goto(path);
  await guest.getByRole('button', { name: 'Dołącz' }).click();
  await expect(guest.getByRole('heading', { level: 1, name })).toBeVisible();

  await page.reload();
  const edit = page.getByRole('button', { name: 'Edytuj: Janek' });
  await edit.click();
  await page.getByRole('button', { name: 'Mianuj adminem' }).click();
  await page.getByRole('button', { name: 'Tak, mianuj' }).click();
  await edit.click();
  await page.getByRole('button', { name: 'Przekaż grupę' }).click();
  await page.getByRole('button', { name: 'Tak, przekaż' }).click();
  await expect(page.getByTestId('my-role')).toContainText('admin');
  await page.getByRole('button', { name: 'Opuść grupę' }).click();
  await page.getByRole('button', { name: 'Tak, opuść' }).click();
  await expect(page).toHaveURL('http://localhost:4200/');

  await guest.reload();
  await expect(guest.getByTestId('my-role')).toContainText('właściciel');
});

test('an invited person without an account registers and joins, with the e-mail opened in a new tab', async ({
  page,
  browser,
}) => {
  const { name, path } = await invite(page, 'Nowy');
  const email = `e2e-${Date.now()}@example.com`;
  const context = await browser.newContext();
  const guest = await context.newPage();
  await guest.goto(path);
  await guest.getByRole('button', { name: 'Zaloguj się lub załóż konto' }).click();
  await guest.getByRole('link', { name: 'Zarejestruj się' }).click();
  await guest.locator('#email').fill(email);
  await guest.locator('#kc-register-form').getByRole('button').click();

  const tab = await context.newPage();
  await tab.goto(await verificationLink(page, email));
  await tab.locator('#password-new').fill('long-enough-password');
  await tab.locator('#password-confirm').fill('long-enough-password');
  await tab.getByRole('button', { name: 'Zatwierdź' }).click();

  await expect(tab).toHaveURL(new RegExp(`${path}$`));
  await expect(tab.getByRole('heading', { name })).toBeVisible();
  // Signed in to Keycloak already: at most one click, no password
  const join = tab.getByRole('button', { name: 'Dołącz' });
  const signInAgain = tab.getByRole('button', { name: 'Zaloguj się lub załóż konto' });
  await expect(join.or(signInAgain)).toBeVisible();
  if (await signInAgain.isVisible()) {
    await signInAgain.click();
  }
  await join.click();
  await expect(tab.getByTestId('players')).toContainText('Nowy');
});
