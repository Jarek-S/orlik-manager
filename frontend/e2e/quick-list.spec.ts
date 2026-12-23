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

interface Links {
  readonly playerLink: string;
  readonly organizerLink: string;
}

/** Creates a list a week from now at 20:30 from the home page; the organizer plays when given a name. */
async function createList(
  organizer: Page,
  venue: string,
  limit: number,
  organizerName?: string,
): Promise<Links> {
  await organizer.goto('/');
  await organizer.getByRole('link', { name: 'Utwórz listę graczy' }).click();
  await pickDayInAWeek(organizer);
  await organizer.getByLabel('Godzina', { exact: true }).click();
  await organizer.getByRole('option', { name: '20:30' }).click();
  await organizer.getByLabel('Miejsce', { exact: true }).fill(venue);
  await organizer.getByLabel('Liczba miejsc', { exact: true }).fill(String(limit));
  if (organizerName) {
    await organizer.getByLabel('Twoje imię — jeśli grasz', { exact: true }).fill(organizerName);
  }
  await humanCheckPassed(organizer);
  await organizer.getByRole('button', { name: 'Utwórz listę' }).click();

  await expect(organizer.getByRole('heading', { name: 'Lista gotowa' })).toBeVisible();
  const playerLink = await organizer.getByLabel('Kopiuj link dla graczy').inputValue();
  const organizerLink = await organizer.getByLabel('Kopiuj link organizatora').inputValue();
  expect(playerLink).toMatch(/\/m\/[0-9A-Za-z]{12}$/);
  expect(organizerLink).toMatch(/\/o\/[A-Za-z0-9_-]{43}$/);
  await organizer.getByRole('link', { name: 'Przejdź do listy' }).click();
  await expect(organizer.getByRole('heading', { name: venue })).toBeVisible();
  return { playerLink, organizerLink };
}

test('organizer creates a list, players sign up and wait, a co-organizer joins by link', async ({
  page: organizer,
  browser,
}) => {
  const { playerLink, organizerLink } = await createList(organizer, 'Orlik E2E', 8, 'Marek');
  await expect(organizer.getByTestId('organizer-panel')).toBeVisible();
  await expect(organizer.getByTestId('when')).toContainText('20:30');
  await expect(organizer.getByTestId('confirmed')).toContainText('Marek');
  await expect(organizer.getByRole('button', { name: 'Wypisz' })).toHaveCount(1);

  // Added to a home screen, the icon opens this list: the page links the list's own manifest
  const manifestLink = organizer.locator('link[rel="manifest"]');
  const listPath = new URL(playerLink).pathname;
  await expect(manifestLink).toHaveAttribute('href', `${listPath}/manifest.webmanifest`);
  const manifest = await organizer.request.get(`${listPath}/manifest.webmanifest`);
  expect(await manifest.json()).toMatchObject({ start_url: listPath, short_name: 'Orlik E2E' });

  // Five more from the organizer (no anti-bot check): two places left for the players
  for (const name of ['Ola', 'Piotr', 'Kuba', 'Tomek', 'Ewa']) {
    await organizer.getByLabel('Imię', { exact: true }).fill(name);
    await organizer.getByRole('button', { name: 'Dopisz', exact: true }).click();
    await expect(organizer.getByTestId('confirmed')).toContainText(name);
  }
  // A name already on the list is refused
  await organizer.getByLabel('Imię', { exact: true }).fill('ola');
  await organizer.getByRole('button', { name: 'Dopisz', exact: true }).click();
  await expect(organizer.getByTestId('name-taken')).toContainText('„ola” już jest na liście');
  await organizer.getByLabel('Imię', { exact: true }).fill('');

  const anna = await newPerson(browser);
  await anna.goto(playerLink);
  await expect(anna.getByTestId('organizer-panel')).toBeHidden();
  await signUp(anna, 'Anna');

  const jan = await newPerson(browser);
  await jan.goto(playerLink);
  await signUp(jan, 'Jan');
  await signUp(jan, 'Kolega Jana');

  await expect(jan.getByTestId('confirmed')).toContainText('Anna');
  await expect(jan.getByTestId('confirmed')).toContainText('Jan');
  await expect(jan.getByTestId('waitlist')).toContainText('Kolega Jana');
  await expect(jan.getByTestId('confirmed')).toContainText('Marek');
  await expect(jan.getByTestId('places')).toContainText('8 / 8');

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
  await expect(coOrganizer.getByTestId('organizer-panel')).toBeVisible();
});

test('organizer adds and removes people, edits the list, closes sign-ups, picks the teams and replaces the link', async ({
  page: organizer,
  browser,
}) => {
  const { playerLink, organizerLink } = await createList(organizer, 'Orlik Panel', 8);
  const panel = organizer.getByTestId('organizer-panel');

  // Someone without a phone, added by the organizer with the same form as players but without the anti-bot check:
  // no "withdraw" for anybody, only "remove" for the organizer
  await organizer.getByLabel('Imię', { exact: true }).fill('Kuba');
  await organizer.getByRole('button', { name: 'Dopisz', exact: true }).click();
  await expect(organizer.getByTestId('confirmed')).toContainText('Kuba');
  await expect(organizer.getByRole('button', { name: 'Wypisz' })).toHaveCount(0);

  const anna = await newPerson(browser);
  await anna.goto(playerLink);
  await expect(anna.getByTestId('organizer-panel')).toBeHidden();
  await signUp(anna, 'Anna');
  await expect(anna.getByRole('button', { name: /^Usuń/ })).toHaveCount(0);

  await organizer.reload();
  await organizer.getByRole('button', { name: 'Usuń: Anna' }).click();
  await organizer.getByRole('button', { name: 'Tak, usuń: Anna' }).click();
  await expect(organizer.getByTestId('confirmed')).not.toContainText('Anna');

  // A new place and a bigger limit are what the players see
  await panel.getByRole('button', { name: 'Edytuj listę' }).click();
  await panel.getByLabel('Miejsce', { exact: true }).fill('Orlik Leśna');
  await panel.getByLabel('Liczba miejsc', { exact: true }).fill('10');
  await panel.getByRole('button', { name: 'Zapisz zmiany' }).click();
  await expect(organizer.getByRole('heading', { name: 'Orlik Leśna' })).toBeVisible();
  await anna.reload();
  await expect(anna.getByRole('heading', { name: 'Orlik Leśna' })).toBeVisible();
  await expect(anna.getByTestId('places')).toContainText('1 / 10');
  // One more place at once, without the edit form
  await organizer.getByRole('button', { name: 'Jedno miejsce więcej' }).click();
  await expect(organizer.getByTestId('places')).toContainText('1 / 11');

  await panel.getByRole('button', { name: 'Zamknij zapisy' }).click();
  await expect(panel.getByRole('button', { name: 'Otwórz zapisy' })).toBeVisible();
  await anna.reload();
  await expect(anna.getByTestId('closed')).toHaveText('Zapisy są zamknięte.');

  // The organizer still adds people while the sign-ups are closed
  await expect(organizer.getByTestId('closed')).toContainText('zamknięte dla graczy');
  await organizer.getByLabel('Imię', { exact: true }).fill('Bartek');
  await organizer.getByRole('button', { name: 'Dopisz', exact: true }).click();
  await expect(organizer.getByTestId('confirmed')).toContainText('Bartek');

  // Teams: the organizer splits the list and names a team; players see the teams only once published
  const teams = organizer.getByTestId('teams-editor');
  await teams.getByLabel('Nazwa drużyny 1', { exact: true }).fill('Biali');
  await teams.getByLabel('Nazwa drużyny 1', { exact: true }).blur();
  await teams.getByRole('button', { name: 'Kuba: Biali' }).click();
  await expect(teams.getByRole('button', { name: 'Kuba: Biali' })).toHaveAttribute(
    'aria-pressed',
    'true',
  );
  await teams.getByRole('button', { name: 'Bartek: Drużyna 2' }).click();
  await expect(teams.getByRole('button', { name: 'Bartek: Drużyna 2' })).toHaveAttribute(
    'aria-pressed',
    'true',
  );
  await anna.reload();
  await expect(anna.getByTestId('confirmed')).toContainText('Bartek');
  await expect(anna.getByTestId('lineups')).toBeHidden();
  await teams.getByRole('button', { name: 'Opublikuj składy' }).click();
  await expect(teams.getByRole('button', { name: 'Ukryj składy' })).toBeVisible();
  await anna.reload();
  await expect(anna.getByTestId('lineups')).toContainText(/Biali.*Kuba.*Drużyna 2.*Bartek/s);
  await expect(anna.getByTestId('confirmed')).toBeHidden();
  // On a computer the published teams go to the CoachPad notebook by a QR code of the players' link
  await anna.getByRole('button', { name: 'Kod QR dla CoachPada' }).click();
  await expect(anna.getByRole('img', { name: /Kod QR z linkiem .*\/m\// })).toBeVisible();
  // The organizer looks at the teams as the players see them
  await teams.getByRole('button', { name: 'Składy', exact: true }).click();
  await expect(teams.getByTestId('lineups')).toContainText(/Biali.*Kuba.*Drużyna 2.*Bartek/s);

  // A co-organizer loses the panel when the organizer replaces the link; the old link stops working
  const coOrganizer = await newPerson(browser);
  await coOrganizer.goto(organizerLink);
  await expect(coOrganizer.getByTestId('organizer-panel')).toBeVisible();

  await panel.getByRole('button', { name: 'Resetuj link organizatora' }).click();
  await panel.getByRole('button', { name: 'Utwórz nowy link' }).click();
  const newOrganizerLink = await panel.getByLabel('Kopiuj link organizatora').inputValue();
  expect(newOrganizerLink).toMatch(/\/o\/[A-Za-z0-9_-]{43}$/);
  expect(newOrganizerLink).not.toBe(organizerLink);

  await coOrganizer.reload();
  await expect(coOrganizer.getByRole('heading', { name: 'Orlik Leśna' })).toBeVisible();
  await expect(coOrganizer.getByTestId('organizer-panel')).toBeHidden();
  await coOrganizer.goto(organizerLink);
  await expect(coOrganizer.getByRole('alert')).toHaveText(
    'Ten link organizatora jest nieprawidłowy albo został zastąpiony nowym.',
  );
  await coOrganizer.goto(newOrganizerLink);
  await expect(coOrganizer.getByTestId('organizer-panel')).toBeVisible();
});

test('a player chosen by the organizer picks and publishes the teams, another one by the selector link', async ({
  page: organizer,
  browser,
}) => {
  const { playerLink } = await createList(organizer, 'Orlik Selektor', 8);
  const panel = organizer.getByTestId('organizer-panel');
  const anna = await newPerson(browser);
  await anna.goto(playerLink);
  await signUp(anna, 'Anna');
  const jan = await newPerson(browser);
  await jan.goto(playerLink);
  await signUp(jan, 'Jan');
  await organizer.getByLabel('Imię', { exact: true }).fill('Kuba');
  await organizer.getByRole('button', { name: 'Dopisz', exact: true }).click();
  await expect(organizer.getByTestId('confirmed')).toContainText('Kuba');

  // Anna picks the teams on the phone she signed up with; everybody sees who picks them
  await panel.getByLabel('Kto wybiera składy', { exact: true }).click();
  await organizer.getByRole('option', { name: 'Anna' }).click();
  await expect(panel.getByTestId('selector-hint')).toContainText('Anna ułoży i opublikuje');
  await anna.reload();
  await expect(anna.getByTestId('selector')).toHaveText('Wybierasz składy na ten mecz.');
  await expect(anna.getByTestId('teams-later')).toBeVisible();
  await jan.reload();
  await expect(jan.getByTestId('selector')).toHaveText('Składy wybiera: Anna');

  await panel.getByRole('button', { name: 'Zamknij zapisy' }).click();
  await anna.reload();
  const teams = anna.getByTestId('teams-editor');
  await teams.getByRole('button', { name: 'Losuj' }).click();
  await expect(teams.getByRole('button', { name: 'Opublikuj składy' })).toBeEnabled();
  await teams.getByRole('button', { name: 'Opublikuj składy' }).click();
  await expect(teams.getByRole('button', { name: 'Ukryj składy' })).toBeVisible();
  await expect(anna.getByTestId('organizer-panel')).toBeHidden();
  await jan.reload();
  await expect(jan.getByTestId('lineups')).toContainText(/Drużyna 1.*Drużyna 2/s);

  // Kuba was added by the organizer: he gets the selector link, Anna no longer picks
  await panel.getByLabel('Kto wybiera składy', { exact: true }).click();
  await organizer.getByRole('option', { name: 'Kuba' }).click();
  await panel.getByRole('button', { name: 'Link dla wybierającego' }).click();
  const selectorLink = await panel.getByLabel('Kopiuj link wybierającego').inputValue();
  expect(selectorLink).toMatch(/\/s\/[A-Za-z0-9_-]{43}$/);
  await anna.reload();
  await expect(anna.getByTestId('teams-editor')).toBeHidden();
  await expect(anna.getByTestId('selector')).toHaveText('Składy wybiera: Kuba');

  const kuba = await newPerson(browser);
  await kuba.goto(selectorLink);
  await expect(kuba).toHaveURL(playerLink);
  await expect(kuba.getByTestId('selector')).toHaveText('Wybierasz składy na ten mecz.');
  await expect(kuba.getByTestId('teams-editor')).toBeVisible();
});

test('a wrong organizer link is explained', async ({ page }) => {
  await page.goto(`/o/${'x'.repeat(43)}`);

  await expect(page.getByRole('alert')).toHaveText(
    'Ten link organizatora jest nieprawidłowy albo został zastąpiony nowym.',
  );
});

test('the form of a new list fits between the header and the footer on a laptop', async ({
  page,
}) => {
  await page.setViewportSize({ width: 1366, height: 768 });
  await page.goto('/new');
  await page.getByRole('button', { name: 'Utwórz listę' }).click();
  await expect(page.getByText('Uzupełnij to pole.')).toHaveCount(2);

  // Also with the messages about missing fields
  const hidden = await page
    .getByRole('main')
    .evaluate((element) => element.scrollHeight - element.clientHeight);
  expect(hidden).toBe(0);
});
