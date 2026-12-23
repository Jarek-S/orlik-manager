import { expect, test, type Page } from '@playwright/test';
import { anna, jan, signIn } from './sign-in';

/** Calls the API as the signed-in user of the page. */
async function api(page: Page, query: string, variables: object) {
  const token = await page.evaluate(() => {
    for (const value of Object.values(sessionStorage)) {
      const found = /"access_token":"([^"]+)"/.exec(String(value));
      if (found) {
        return found[1];
      }
    }
    return '';
  });
  const response = await page.request.post('/graphql', {
    headers: { Authorization: `Bearer ${token}` },
    data: { query, variables },
  });
  const { data, errors } = await response.json();
  expect(errors).toBeUndefined();
  return data;
}

/** Anna's new group with one player without an account; returns the group's name and the link for that player. */
async function invite(page: Page, playerName: string) {
  const name = `Ekipa E2E ${Date.now()}`;
  await signIn(page, anna);
  await expect(page.getByRole('heading', { name: 'Twoje grupy' })).toBeVisible();
  const { createGroup } = await api(
    page,
    'mutation($input: CreateGroupInput!) { createGroup(input: $input) { id } }',
    { input: { name, ownerName: 'Ania' } },
  );
  const { addPlayer } = await api(
    page,
    'mutation($id: UUID!, $input: PlayerInput!) { addPlayer(groupId: $id, input: $input) { players { id } } }',
    { id: createGroup.id, input: { displayName: playerName, shirtNumber: 7 } },
  );
  const { invitePlayer } = await api(
    page,
    'mutation($id: UUID!) { invitePlayer(playerId: $id) { token } }',
    { id: addPlayer.players[1].id },
  );
  return { name, path: `/invite/${invitePlayer.token}` };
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

  // The link is used up: it leads the same person to the group and nobody else anywhere
  await guest.goto(path);
  await expect(guest).toHaveURL(/\/groups\//);
  const other = await (await browser.newContext()).newPage();
  await other.goto(path);
  await expect(other.getByRole('alert')).toContainText('Poproś o nowy link');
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

/** From the verification e-mail caught by Mailpit. */
async function verificationLink(page: Page, email: string): Promise<string> {
  const mailpit = 'http://localhost:8025/api/v1';
  let link = '';
  await expect(async () => {
    const found = await page.request.get(`${mailpit}/search`, {
      params: { query: `to:"${email}"` },
    });
    const { messages } = await found.json();
    const message = await page.request.get(`${mailpit}/message/${messages[0].ID}`);
    link = /https?:\/\/\S+\/login-actions\/action-token\?\S+/.exec((await message.json()).Text)![0];
  }).toPass({ timeout: 10_000 });
  return link;
}
