import { expect, test } from '@playwright/test';
import { anna, signIn } from './sign-in';

test('creates a group as its owner and finds it among their groups', async ({ page }) => {
  await signIn(page, anna);
  // The local database keeps groups of earlier runs
  const name = `Ekipa E2E ${Date.now()}`;

  await page.getByRole('link', { name: 'Załóż grupę' }).click();
  await expect(page.getByLabel('Twoje imię lub pseudonim w grupie')).toHaveValue('Anna');
  await page.getByLabel('Nazwa grupy').fill(name);
  await page.getByLabel('Twoje imię lub pseudonim w grupie').fill('Ania');
  await page.getByRole('button', { name: 'Załóż grupę' }).click();

  await expect(page.getByRole('heading', { level: 1, name })).toBeVisible();
  await expect(page.getByTestId('my-role')).toContainText('właściciel');
  await expect(page.getByTestId('players').getByRole('listitem')).toHaveText(/Ania\s*\(Ty\)/);

  // The session survives a reload of the group's page
  await page.reload();
  await expect(page.getByRole('heading', { level: 1, name })).toBeVisible();

  await page.getByRole('banner').getByRole('link').click();
  await expect(
    page.getByRole('region', { name: 'Twoje grupy' }).getByRole('link', { name }),
  ).toBeVisible();
});

test("sends a visitor from a group's page to the start page", async ({ page }) => {
  await page.goto('/groups/0193a0b4-7c3e-7d2a-9f1e-3b5c6d7e8f90');

  await expect(page).toHaveURL('http://localhost:4200/');
  await expect(page.getByTestId('auth')).toHaveText('Zaloguj się');
});
