import { type Browser, expect, type Page, test } from '@playwright/test';

/**
 * The quick list without accounts: every browser is a separate person, recognized only by its cookie. The
 * Turnstile widget is the real one with Cloudflare's test keys (it passes by itself), so this needs the internet.
 */

/** Waits until Turnstile has put its token into the form (the widget's hidden field). */
async function humanCheckPassed(page: Page): Promise<void> {
  await expect(page.locator('input[name="cf-turnstile-response"]')).not.toHaveValue('', {
    timeout: 20_000,
  });
}

async function newPerson(browser: Browser): Promise<Page> {
  const context = await browser.newContext({ locale: 'pl-PL' });
  return context.newPage();
}

async function signUp(page: Page, name: string): Promise<void> {
  await page.getByLabel('Imię', { exact: true }).fill(name);
  await humanCheckPassed(page);
  await page.getByRole('button', { name: 'Dopisz' }).click();
  await expect(page.getByLabel('Imię', { exact: true })).toHaveValue('');
}

/** Picks the day a week from now in the date picker's calendar (moving to the next month when needed). */
async function pickDayInAWeek(page: Page): Promise<void> {
  const day = new Date(Date.now() + 7 * 24 * 3600 * 1000);
  await page.locator('#ql-date').click();
  if (day.getMonth() !== new Date().getMonth()) {
    await page.getByRole('button', { name: 'Następny miesiąc' }).click();
  }
  await page
    .locator('button[role="gridcell"]:not([data-outside="true"])')
    .getByText(String(day.getDate()), { exact: true })
    .click();
  await expect(page.locator('#ql-date')).not.toContainText('Wybierz dzień');
}

test('organizer creates a list, players sign up and wait, a co-organizer joins by link', async ({
  page: organizer,
  browser,
}) => {
  await organizer.goto('/');
  await organizer.getByRole('link', { name: 'Utwórz szybką listę' }).click();
  await pickDayInAWeek(organizer);
  await organizer.getByLabel('Godzina', { exact: true }).click();
  await organizer.getByRole('option', { name: '20:30' }).click();
  await organizer.getByLabel('Miejsce', { exact: true }).fill('Orlik E2E');
  await organizer.getByLabel('Liczba miejsc', { exact: true }).fill('3');
  await organizer.getByLabel('Twoje imię — jeśli grasz', { exact: true }).fill('Marek');
  await humanCheckPassed(organizer);
  await organizer.getByRole('button', { name: 'Utwórz listę' }).click();

  await expect(organizer.getByRole('heading', { name: 'Lista gotowa' })).toBeVisible();
  const playerLink = await organizer.getByLabel('Kopiuj link dla graczy').inputValue();
  const organizerLink = await organizer.getByLabel('Kopiuj link organizatora').inputValue();
  expect(playerLink).toMatch(/\/m\/[0-9A-Za-z]{12}$/);
  expect(organizerLink).toMatch(/\/o\/[A-Za-z0-9_-]{43}$/);

  await organizer.getByRole('link', { name: 'Przejdź do listy' }).click();
  await expect(organizer.getByRole('heading', { name: 'Orlik E2E' })).toBeVisible();
  await expect(organizer.getByTestId('organizer')).toBeVisible();
  await expect(organizer.getByTestId('when')).toContainText('20:30');
  await expect(organizer.getByTestId('confirmed')).toContainText('Marek');
  await expect(organizer.getByRole('button', { name: 'Wypisz' })).toHaveCount(1);

  const anna = await newPerson(browser);
  await anna.goto(playerLink);
  await expect(anna.getByTestId('organizer')).toBeHidden();
  await signUp(anna, 'Anna');

  const jan = await newPerson(browser);
  await jan.goto(playerLink);
  await signUp(jan, 'Jan');
  await signUp(jan, 'Kolega Jana');

  await expect(jan.getByTestId('confirmed')).toContainText('Anna');
  await expect(jan.getByTestId('confirmed')).toContainText('Jan');
  await expect(jan.getByTestId('waitlist')).toContainText('Kolega Jana');
  await expect(jan.getByTestId('confirmed')).toContainText('Marek');
  await expect(jan.getByTestId('places')).toContainText('3 / 3');

  // Anna sees "withdraw" only at her own entry, and her place goes to the first on the waiting list
  await anna.reload();
  await expect(anna.getByRole('button', { name: 'Wypisz' })).toHaveCount(1);
  await anna.getByRole('button', { name: 'Wypisz' }).click();
  await expect(anna.getByTestId('confirmed')).not.toContainText('Anna');
  await expect(anna.getByTestId('confirmed')).toContainText('Kolega Jana');
  await expect(anna.getByTestId('waitlist')).toBeHidden();

  // The organizer link makes another browser an organizer and leaves the address without the secret token
  const coOrganizer = await newPerson(browser);
  await coOrganizer.goto(organizerLink);
  await expect(coOrganizer).toHaveURL(playerLink);
  await expect(coOrganizer.getByTestId('organizer')).toBeVisible();
});

test('a wrong organizer link is explained', async ({ page }) => {
  await page.goto(`/o/${'x'.repeat(43)}`);

  await expect(page.getByRole('alert')).toHaveText(
    'Ten link organizatora jest nieprawidłowy albo został zastąpiony nowym.',
  );
});
