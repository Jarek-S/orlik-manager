import { expect, test } from '@playwright/test';
import { pickDayInAWeek } from './pick-day';
import { anna, signIn, verificationLink } from './sign-in';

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

test('a new user owning a group cannot delete the account until the group is gone', async ({
  page,
}) => {
  const email = `e2e-${Date.now()}@example.com`;
  const password = 'long-enough-password';
  await page.goto('/');
  await page.getByTestId('auth').click();
  await page.getByRole('link', { name: 'Zarejestruj się' }).click();
  await page.locator('#email').fill(email);
  await page.locator('#kc-register-form').getByRole('button').click();
  // Wait for "verify your e-mail": leaving earlier would cancel sending it
  await expect(page.locator('#kc-register-form')).toHaveCount(0);
  await page.goto(await verificationLink(page, email));
  await page.locator('#password-new').fill(password);
  await page.locator('#password-confirm').fill(password);
  await page.getByRole('button', { name: 'Zatwierdź' }).click();
  await expect(page).toHaveURL('http://localhost:4200/');

  const name = `Ekipa E2E ${Date.now()}`;
  await page.getByRole('link', { name: 'Załóż grupę' }).click();
  await page.getByLabel('Nazwa grupy').fill(name);
  await page.getByLabel('Twoje imię lub pseudonim w grupie').fill('Ela');
  await page.getByRole('button', { name: 'Załóż grupę' }).click();
  await expect(page.getByRole('heading', { level: 1, name })).toBeVisible();

  // Their only match is the nearest one: signed up for from the start page
  const menu = page.getByRole('navigation', { name: 'Menu' });
  const nearest = page.getByRole('region', { name: 'Najbliższy mecz' });
  await page.getByRole('link', { name: 'Mecze' }).click();
  await page.getByRole('button', { name: 'Dodaj mecz' }).click();
  await pickDayInAWeek(page, 'match-date');
  await page.getByRole('textbox', { name: 'Miejsce' }).fill('Plaża miejska');
  await page.getByRole('button', { name: 'Dodaj', exact: true }).click();
  await expect(page.getByTestId('upcoming')).toContainText('Plaża miejska');
  await menu.getByRole('link', { name: 'Grupy', exact: true }).click();
  await expect(nearest).toContainText('Plaża miejska');
  await nearest.getByRole('button', { name: 'Zapisz się' }).click();
  await expect(nearest).toContainText('Jesteś na liście');
  await page.reload();
  await expect(nearest).toContainText('Jesteś na liście');
  await nearest.getByRole('link', { name }).click();
  await expect(page.getByRole('heading', { level: 1, name: 'Mecze' })).toBeVisible();

  await menu.getByRole('link', { name: 'Konto' }).click();
  await page.getByRole('button', { name: 'Usuń konto' }).click();
  await page.getByTestId('owned-groups').getByRole('link', { name }).click();
  await page.getByRole('button', { name: 'Zamknij grupę' }).click();
  await page.getByRole('button', { name: 'Tak, zamknij grupę' }).click();
  await page.getByRole('button', { name: 'Usuń grupę na stałe' }).click();
  await page.getByLabel(/wpisz nazwę grupy/).fill(name);
  await page.getByRole('button', { name: 'Usuń na stałe' }).click();
  await expect(page).toHaveURL('http://localhost:4200/');

  await menu.getByRole('link', { name: 'Konto' }).click();
  await page.getByRole('button', { name: 'Usuń konto' }).click();
  await page.getByLabel(/wpisz swój adres e-mail/).fill(email);
  await page.getByRole('button', { name: 'Usuń konto na stałe' }).click();
  await expect(page.getByRole('heading', { name: 'Konto usunięte' })).toBeVisible();
  await expect(page.getByTestId('auth')).toHaveText('Zaloguj się');

  // Keycloak does not know them either, and has no session left
  await page.getByTestId('auth').click();
  await page.locator('#username').fill(email);
  await page.locator('#password').fill(password);
  await page.locator('#kc-login').click();
  await expect(page.locator('#input-error, [id^="input-error"]').first()).toBeVisible();
});
