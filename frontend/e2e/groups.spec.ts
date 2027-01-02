import { expect, test, type Page } from '@playwright/test';
import { pickDayInAWeek } from './pick-day';
import { anna, signIn } from './sign-in';

test('creates a group as its owner and finds it among their groups', async ({ page }) => {
  await signIn(page, anna);
  // The local database keeps groups of earlier runs
  const name = `Ekipa E2E ${Date.now()}`;

  await page.getByRole('link', { name: 'Załóż grupę' }).click();
  await expect(page.getByLabel('Twoje imię lub pseudonim w grupie')).toHaveValue('');
  await page.getByLabel('Nazwa grupy').fill(name);
  await page.getByLabel('Twoje imię lub pseudonim w grupie').fill('Ania');
  await page.getByRole('button', { name: 'Załóż grupę' }).click();

  await expect(page.getByRole('heading', { level: 1, name })).toBeVisible();
  await expect(page.getByTestId('my-role')).toContainText('właściciel');
  await expect(page.getByTestId('players').getByRole('listitem')).toHaveText(/Ania\s*\(Ty\)/);

  // The session survives a reload of the group's page
  await page.reload();
  await expect(page.getByRole('heading', { level: 1, name })).toBeVisible();

  // People without accounts: added one after another, corrected and removed
  const players = page.getByTestId('players').getByRole('listitem');
  await page.getByRole('button', { name: 'Dodaj zawodnika' }).click();
  const playerName = page.getByLabel('Imię lub pseudonim');
  await expect(playerName).toBeFocused();
  await page.keyboard.type('Wojtek');
  await page.keyboard.press('Enter');
  await expect(players).toHaveText([/Ania/, /Wojtek\s*bez konta/]);
  await expect(playerName).toBeFocused();
  await page.keyboard.type('Marek');
  await page.keyboard.press('Enter');
  await expect(players).toHaveCount(3);
  await page.getByRole('button', { name: 'Zamknij', exact: true }).click();

  await page.getByRole('button', { name: 'Edytuj: Wojtek' }).click();
  await playerName.fill('Wojtas');
  await page.getByRole('button', { name: 'Zapisz' }).click();
  await page.getByRole('button', { name: 'Edytuj: Marek' }).click();
  await page.getByRole('button', { name: 'Usuń z grupy' }).click();
  await page.getByRole('button', { name: 'Tak, usuń' }).click();
  await expect(players).toHaveText([/Ania/, /Wojtas\s*bez konta/]);
  await page.reload();
  await expect(players).toHaveText([/Ania/, /Wojtas\s*bez konta/]);

  // Pitches to choose from for matches
  const pitches = page.getByTestId('pitches');
  await pitches.getByText('Boiska').click();
  await pitches.getByRole('button', { name: 'Dodaj boisko' }).click();
  await pitches.getByLabel('Nazwa').fill('Orlik Północ');
  await pitches.getByLabel('Adres').fill('ul. Sportowa 1');
  await pitches.getByRole('button', { name: 'Dodaj', exact: true }).click();
  await expect(pitches.getByRole('listitem')).toHaveText(
    /Orlik Północ\s*Sztuczna trawa · ul\. Sportowa 1/,
  );
  await pitches.getByRole('button', { name: 'Edytuj: Orlik Północ' }).click();
  await pitches.getByLabel('Nawierzchnia').selectOption('Piasek');
  await pitches.getByRole('button', { name: 'Zapisz' }).click();
  await page.reload();
  await pitches.getByText('Boiska').click();
  await expect(pitches.getByRole('listitem')).toHaveText(/Orlik Północ\s*Piasek/);

  // Nobody has played yet
  await page.getByRole('link', { name: 'Strzelcy' }).click();
  await expect(page.getByText('Tabela pojawi się po pierwszym meczu.')).toBeVisible();
  await page.getByRole('link', { name }).click();

  // A match on that pitch, then moved somewhere else
  await page.getByRole('link', { name: 'Mecze' }).click();
  await page.getByRole('button', { name: 'Dodaj mecz' }).click();
  await pickDayInAWeek(page, 'match-date');
  await page.getByLabel('Wielkość drużyny').selectOption('6 na 6');
  await page.getByLabel('Zapisy do').selectOption('24 godz. przed meczem');
  await page.getByRole('button', { name: 'Dodaj', exact: true }).click();
  const matches = page.getByTestId('upcoming').locator('> li');
  await expect(matches).toHaveText(/20:00\s*Orlik Północ.*6 na 6\s*Zapisy do:.*Zapisani: 0 z 12/s);
  await page.getByRole('button', { name: /Edytuj mecz/ }).click();
  await page.getByLabel('Miejsce', { exact: true }).selectOption('Inne miejsce…');
  await page.getByLabel('Gdzie gracie').fill('Plaża miejska');
  await page.getByRole('button', { name: 'Zapisz' }).click();
  await expect(matches).toContainText('Plaża miejska');
  await page.reload();
  await expect(matches).toContainText('Plaża miejska');

  // Ania signs up herself and Wojtas, who has no account; then she cannot come
  const signedUp = page.getByTestId('confirmed').getByRole('listitem');
  await page.getByRole('button', { name: 'Zapisz się' }).click();
  await expect(signedUp).toHaveText(/1\.\s*Ania\s*\(Ty\)/);
  await page.getByLabel('Dopisz do meczu').selectOption('Wojtas');
  await page.getByRole('button', { name: 'Zapisz', exact: true }).click();
  await expect(signedUp).toHaveText([/Ania/, /2\.\s*Wojtas/]);
  await page.getByRole('button', { name: 'Wypisz się' }).click();
  await expect(signedUp).toHaveText([/1\.\s*Wojtas/]);
  await page.reload();
  await expect(signedUp).toHaveText([/1\.\s*Wojtas/]);

  // Ania picks the teams though she does not play; Wojtas could not, he has no account
  await page.getByRole('button', { name: 'Wskaż, kto wybierze składy' }).click();
  const selector = page.getByLabel('Składy wybiera');
  await expect(selector.getByRole('option')).toHaveText(['Właściciel i admini', 'Ania']);
  await selector.selectOption('Ania');
  await page.getByRole('button', { name: 'Zapisz', exact: true }).first().click();
  await expect(page.getByTestId('selector')).toHaveText('Wybierasz składy na ten mecz.');
  await page.reload();
  await expect(page.getByTestId('selector')).toHaveText('Wybierasz składy na ten mecz.');

  // Both play again, each in one team, for everybody to see
  await page.getByRole('button', { name: 'Zapisz się' }).click();
  await page.getByRole('button', { name: 'Ułóż składy' }).click();
  const picker = page.getByTestId('teams-editor');
  await picker.getByLabel('Nazwa drużyny 1').fill('Biali');
  await picker.getByLabel('Nazwa drużyny 1').blur();
  await picker.getByRole('button', { name: 'Ania: Biali' }).click();
  await expect(picker.getByRole('button', { name: 'Ania: Biali' })).toHaveAttribute(
    'aria-pressed',
    'true',
  );
  await picker.getByRole('button', { name: 'Wojtas: Drużyna 2' }).click();
  await picker.getByRole('button', { name: 'Opublikuj składy' }).click();
  await expect(picker.getByRole('button', { name: 'Ukryj składy' })).toBeVisible();
  await page.reload();
  await expect(page.getByTestId('lineups')).toContainText(/Biali.*Ania.*Drużyna 2.*Wojtas/s);

  // Called off, with the reason; still there after a reload
  await page.getByRole('button', { name: /Edytuj mecz/ }).click();
  await page.getByRole('button', { name: 'Odwołaj mecz' }).click();
  await page.getByLabel('Powód').fill('Boisko zalane');
  await page.getByRole('button', { name: 'Tak, odwołaj' }).click();
  await expect(matches).toContainText('Mecz odwołany');
  await page.reload();
  await expect(matches).toContainText('Boisko zalane');
  await expect(matches).toContainText(/Byli zapisani:\s*Wojtas,\s*Ania/);
  await expect(page.getByRole('button', { name: 'Zapisz się' })).toBeHidden();
  await page.getByRole('link', { name }).click();

  await page.getByRole('link', { name: 'Twoje grupy' }).click();
  await expect(
    page.getByRole('region', { name: 'Twoje grupy' }).getByRole('link', { name }),
  ).toBeVisible();

  // Called off, and Ania was signed up for it: the start page says so
  await expect(page.getByRole('region', { name: 'Najbliższy mecz' })).toContainText(
    'Mecz odwołany',
  );

  // Closed: only to look at, until opened again or deleted for good
  await page.getByRole('region', { name: 'Twoje grupy' }).getByRole('link', { name }).click();
  await page.getByRole('button', { name: 'Zamknij grupę' }).click();
  await page.getByRole('button', { name: 'Tak, zamknij grupę' }).click();
  await expect(page.getByTestId('closed')).toContainText('Grupa zamknięta');
  await expect(page.getByRole('button', { name: 'Dodaj zawodnika' })).toBeHidden();
  await page.reload();
  await page.getByRole('button', { name: 'Otwórz ponownie' }).click();
  await expect(page.getByRole('button', { name: 'Dodaj zawodnika' })).toBeVisible();
  await page.getByRole('button', { name: 'Zamknij grupę' }).click();
  await page.getByRole('button', { name: 'Tak, zamknij grupę' }).click();
  await page.getByRole('button', { name: 'Usuń grupę na stałe' }).click();
  await expect(page.getByRole('button', { name: 'Usuń na stałe' })).toBeDisabled();
  await page.getByLabel('wpisz nazwę grupy').fill(name);
  await page.getByRole('button', { name: 'Usuń na stałe' }).click();
  await expect(page.getByRole('region', { name: 'Twoje grupy' })).toBeVisible();
  await expect(page.getByRole('link', { name })).toBeHidden();
});

test("sends a visitor from a group's page to the start page and, once signed in, back", async ({
  page,
}) => {
  const group = '/groups/0193a0b4-7c3e-7d2a-9f1e-3b5c6d7e8f90';
  await page.goto(group);

  await expect(page).toHaveURL('http://localhost:4200/');
  await expect(page.getByTestId('auth')).toHaveText('Zaloguj się');
  await page.getByTestId('auth').click();
  await page.locator('#username').fill(anna.email);
  await page.locator('#password').fill(anna.password);
  await page.locator('#kc-login').click();
  await expect(page).toHaveURL(`http://localhost:4200${group}`);
});

/** The panel ends above the footer, the page does not scroll and the last item is reached inside the list. */
async function expectListToScrollInsidePanel(page: Page, list: string): Promise<void> {
  const items = page.getByTestId(list).getByRole('listitem');
  await expect(items).toHaveCount(40);
  const main = page.getByRole('main');
  expect(await main.evaluate((element) => element.scrollHeight - element.clientHeight)).toBe(0);
  await expect(main.getByRole('region')).toBeInViewport({ ratio: 1 });
  const panel = (await main.getByRole('region').boundingBox())!;
  const footer = (await page.getByRole('contentinfo').boundingBox())!;
  expect(panel.y + panel.height).toBeLessThan(footer.y);

  await expect(items.last()).not.toBeInViewport();
  await items.last().scrollIntoViewIfNeeded();
  await expect(items.last()).toBeInViewport();
  await expect(main.getByRole('heading', { level: 1 })).toBeInViewport();
}

for (const viewport of [
  { width: 1366, height: 768 },
  { width: 390, height: 844 },
]) {
  test(`long lists scroll inside their panel at ${viewport.width} px`, async ({ page }) => {
    const ids = [...Array(40).keys()];
    await page.route('**/graphql', (route) => {
      const operation = route.request().postDataJSON().operationName;
      if (operation === 'MyGroups') {
        const myGroups = ids.map((id) => ({
          __typename: 'Group',
          id: `g${id}`,
          name: `Grupa ${id}`,
          myRole: 'OWNER',
          closedAt: null,
        }));
        return route.fulfill({ json: { data: { myGroups } } });
      }
      // Other tests' groups are Ania's too
      if (operation === 'NearestMatches') {
        return route.fulfill({ json: { data: { nearestMatches: [] } } });
      }
      if (operation === 'Group') {
        const players = ids.map((id) => ({
          __typename: 'GroupPlayer',
          id: `p${id}`,
          displayName: `Zawodnik ${id}`,
          role: id ? 'PLAYER' : 'OWNER',
          me: !id,
          hasAccount: !id,
          details: null,
        }));
        const group = {
          __typename: 'Group',
          id: 'g0',
          name: 'Grupa 0',
          myRole: 'OWNER',
          closedAt: null,
          players,
          formerPlayers: [],
        };
        return route.fulfill({ json: { data: { group } } });
      }
      return route.continue();
    });
    await page.setViewportSize(viewport);
    await signIn(page, anna);
    await expectListToScrollInsidePanel(page, 'groups');

    await page.getByRole('link', { name: 'Grupa 0' }).click();
    await expectListToScrollInsidePanel(page, 'players');
  });
}
