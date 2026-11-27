import { expect, type Page, test } from '@playwright/test';

/** A dev user from docker/keycloak/import/orlik-users-0.json (imported on dev only). */
const anna = { username: 'anna', password: 'anna-orlik-dev', email: 'anna@example.com' };

async function signIn(page: Page, user: typeof anna): Promise<void> {
  await page.goto('/');
  await page.getByTestId('auth').click();
  await expect(page).toHaveURL(/localhost:8080\/realms\/orlik\//);
  await page.locator('#username').fill(user.username);
  await page.locator('#password').fill(user.password);
  await page.locator('#kc-login').click();
  await expect(page).toHaveURL('http://localhost:4200/');
}

test('signs in through Keycloak, shows the account from the API and signs out', async ({
  page,
}) => {
  await signIn(page, anna);

  const account = page.getByRole('region', { name: 'Twoje konto' });
  await expect(account.getByTestId('email')).toContainText(anna.email);
  await expect(account).toContainText('(potwierdzony)');
  await expect(page.getByRole('banner')).toContainText('Zalogowano jako Anna');

  await page.getByTestId('auth').click();
  await expect(page.getByTestId('auth')).toHaveText('Zaloguj się');
  await expect(account).toBeHidden();
});

test('keeps the language picked in the switcher, also on the sign-in page', async ({ page }) => {
  await page.goto('/');
  await page.getByRole('button', { name: 'EN' }).click();
  await expect(page.getByTestId('auth')).toHaveText('Sign in');

  await page.reload();
  await expect(page.getByTestId('auth')).toHaveText('Sign in');

  await page.getByTestId('auth').click();
  await expect(page).toHaveURL(/localhost:8080\/realms\/orlik\/.*ui_locales=en/);
  await expect(page.locator('html')).toHaveAttribute('lang', 'en');
  await expect(page.locator('#kc-login')).toHaveText(/sign in/i);
});
