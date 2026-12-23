import { expect, test } from '@playwright/test';
import { anna, signIn } from './sign-in';

test('signs in through Keycloak, shows the account from the API and signs out', async ({
  page,
}) => {
  await signIn(page, anna);

  await expect(page.getByRole('banner')).toContainText(anna.email);
  await page.getByRole('navigation', { name: 'Menu' }).getByRole('link', { name: 'Konto' }).click();
  const account = page.getByRole('region', { name: 'Twoje konto' });
  await expect(account.getByTestId('email')).toContainText(anna.email);
  await expect(account).toContainText('(potwierdzony)');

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

  // Keycloak's page in the application's look (docker/keycloak/themes/orlik): its languages and the way back
  await page
    .getByRole('navigation', { name: 'Language' })
    .getByRole('link', { name: 'DE' })
    .click();
  await expect(page.locator('#kc-login')).toHaveText('Anmelden');
  await expect(page.getByRole('link', { name: 'Datenschutz' })).toHaveAttribute(
    'href',
    'http://localhost:4200/privacy',
  );
  await page.getByRole('link', { name: 'Orlik Manager' }).click();
  await expect(page).toHaveURL('http://localhost:4200/');
});

test('asks a new user only for an e-mail address', async ({ page }) => {
  await page.goto('/');
  await page.getByTestId('auth').click();
  await page.getByRole('link', { name: 'Zarejestruj się' }).click();

  const form = page.locator('#kc-register-form');
  await expect(form.getByRole('textbox')).toHaveCount(1);
  await expect(form.getByRole('textbox', { name: /e-mail/i })).toBeVisible();
});
