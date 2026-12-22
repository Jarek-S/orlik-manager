import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import {
  AddToQuickListDocument,
  QuickListDocument,
  RemoveFromQuickListDocument,
  SignUpForQuickListDocument,
  WithdrawFromQuickListDocument,
} from '../../core/graphql/generated';
import { provideFakeTurnstile, TEST_HUMAN_CHECK_TOKEN } from '../../shared/human-check/testing';
import { QuickListPage, REFRESH_EVERY_MS } from './quick-list-page';
import { quickList, signup, teams } from './quick-list.testing';

describe('QuickListPage', () => {
  let apollo: ApolloTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        QuickListPage,
        ApolloTestingModule,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
      providers: [provideRouter([]), provideFakeTurnstile()],
    });
    apollo = TestBed.inject(ApolloTestingController);
  });

  afterEach(() => apollo.verify());

  async function render(list = quickList()) {
    const fixture = TestBed.createComponent(QuickListPage);
    fixture.componentRef.setInput('token', list.token);
    fixture.detectChanges();
    apollo.expectOne(QuickListDocument).flushData({ quickList: list });
    await settle(fixture);
    return fixture;
  }

  async function settle(fixture: ReturnType<typeof TestBed.createComponent<QuickListPage>>) {
    await fixture.whenStable();
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
  }

  it('shows the list, the waiting list and withdraw only at own entries', async () => {
    const fixture = await render(
      quickList({
        match: {
          signups: [
            signup({ name: 'Anna' }),
            signup({ name: 'Jan', mine: true }),
            signup({ name: 'Ola', status: 'WAITLIST', waitlistPosition: 1 }),
          ],
        },
      }),
    );
    const page = fixture.nativeElement as HTMLElement;

    expect(page.querySelector('h1')?.textContent).toContain('Orlik Słoneczna');
    expect(page.querySelector('[data-testid="when"]')?.textContent).toContain('grudnia 2099');
    expect(page.querySelector('[data-testid="places"]')?.textContent).toContain('2 / 2 miejsc');
    expect(page.querySelector('[data-testid="confirmed"]')?.textContent).toMatch(
      /1\.\s*Anna.*2\.\s*Jan/s,
    );
    expect(
      page.querySelector('[data-testid="waitlist-panel"] [data-testid="waitlist"]')?.textContent,
    ).toContain('Ola');
    expect([...page.querySelectorAll('li button')].map((b) => b.textContent?.trim())).toEqual([
      'Wypisz',
    ]);
    // Jan is on the list already: whoever this browser adds now goes on the waiting list, not Jan
    expect(page.textContent).toContain('Lista jest pełna — kolejne osoby trafią na rezerwę');
  });

  it('tells a newcomer to a full list that they go on the waiting list', async () => {
    const fixture = await render(
      quickList({
        match: {
          signupLimit: 1,
          signups: [signup({ name: 'Anna' })],
        },
      }),
    );

    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      'Lista jest pełna — dopiszesz się na rezerwę',
    );
  });

  it('refuses a name already on the list or the waiting list without asking the server', async () => {
    const fixture = await render(
      quickList({
        match: {
          signups: [
            signup({ name: 'Jan Kowalski' }),
            signup({ name: 'Ola', status: 'WAITLIST', waitlistPosition: 1 }),
          ],
        },
      }),
    );
    const page = fixture.nativeElement as HTMLElement;
    const input = page.querySelector<HTMLInputElement>('form input')!;
    const submit = page.querySelector<HTMLButtonElement>('form button[type="submit"]')!;

    for (const name of [' jan   KOWALSKI', 'ola']) {
      input.value = name;
      input.dispatchEvent(new Event('input'));
      submit.click();
      await settle(fixture);
      apollo.expectNone(SignUpForQuickListDocument);
      expect(page.querySelector('[data-testid="name-taken"]')?.textContent).toContain(
        `„${name.trim().replace(/ +/g, ' ')}” już jest na liście`,
      );
    }

    // Typing again hides it
    input.value = 'Ola K.';
    input.dispatchEvent(new Event('input'));
    await settle(fixture);
    expect(page.querySelector('[data-testid="name-taken"]')).toBeNull();
  });

  it("links the list's own manifest while it is open, and the site's again after", async () => {
    const link = document.createElement('link');
    link.rel = 'manifest';
    link.href = 'manifest.webmanifest';
    document.head.append(link);
    try {
      const fixture = await render();

      expect(link.getAttribute('href')).toBe('/m/k7Qx2vLp9aBc/manifest.webmanifest');

      fixture.destroy();
      expect(link.getAttribute('href')).toBe('manifest.webmanifest');
    } finally {
      link.remove();
    }
  });

  it('signs up with the name and the anti-bot token', async () => {
    const fixture = await render();
    const page = fixture.nativeElement as HTMLElement;
    const input = page.querySelector<HTMLInputElement>('form input')!;
    input.value = '  Marek ';
    input.dispatchEvent(new Event('input'));
    page.querySelector<HTMLButtonElement>('form button[type="submit"]')!.click();

    const operation = apollo.expectOne(SignUpForQuickListDocument);
    expect(operation.operation.variables).toEqual({
      input: { token: 'k7Qx2vLp9aBc', name: 'Marek', humanCheck: TEST_HUMAN_CHECK_TOKEN },
    });
    operation.flushData({
      signUpForQuickList: quickList({
        match: { signups: [signup({ name: 'Marek', mine: true })] },
      }),
    });
    await settle(fixture);

    expect(page.querySelector('[data-testid="confirmed"]')?.textContent).toContain('Marek');
    expect(input.value).toBe('');
  });

  it('withdraws an own entry', async () => {
    const mine = signup({ name: 'Jan', mine: true });
    const fixture = await render(quickList({ match: { signups: [mine] } }));
    const page = fixture.nativeElement as HTMLElement;

    page.querySelector<HTMLButtonElement>('li button')!.click();
    const operation = apollo.expectOne(WithdrawFromQuickListDocument);
    expect(operation.operation.variables).toEqual({ token: 'k7Qx2vLp9aBc', signupId: mine.id });
    operation.flushData({ withdrawFromQuickList: quickList() });
    await settle(fixture);

    expect(page.textContent).toContain('Nikt się jeszcze nie dopisał.');
  });

  it('tells why signing up failed', async () => {
    const fixture = await render();
    const page = fixture.nativeElement as HTMLElement;
    const input = page.querySelector<HTMLInputElement>('form input')!;
    input.value = 'Marek';
    input.dispatchEvent(new Event('input'));
    page.querySelector<HTMLButtonElement>('form button[type="submit"]')!.click();

    apollo
      .expectOne(SignUpForQuickListDocument)
      .graphqlErrors([
        { message: 'limit', extensions: { code: 'BROWSER_SIGNUP_LIMIT', parameters: { max: 3 } } },
      ]);
    await settle(fixture);

    expect(page.querySelector('[role="alert"]')?.textContent).toBe(
      'Z jednej przeglądarki można dopisać najwyżej 3 osoby.',
    );
    // A refusal brings the list as it is now
    apollo.expectOne(QuickListDocument).flushData({ quickList: quickList() });
  });

  it('shows the list as it is now when the name was taken meanwhile', async () => {
    const fixture = await render();
    const page = fixture.nativeElement as HTMLElement;
    const input = page.querySelector<HTMLInputElement>('form input')!;
    input.value = 'Marek';
    input.dispatchEvent(new Event('input'));
    page.querySelector<HTMLButtonElement>('form button[type="submit"]')!.click();

    apollo
      .expectOne(SignUpForQuickListDocument)
      .graphqlErrors([
        { message: 'taken', extensions: { code: 'NAME_TAKEN', parameters: { name: 'Marek' } } },
      ]);
    await settle(fixture);
    const refresh = apollo.expectOne(QuickListDocument);
    expect(refresh.operation.variables).toEqual({ token: 'k7Qx2vLp9aBc' });
    refresh.flushData({
      quickList: quickList({ match: { signups: [signup({ name: 'Marek' })] } }),
    });
    await new Promise((resolve) => setTimeout(resolve));
    await settle(fixture);

    expect(page.querySelector('[role="alert"]')?.textContent).toContain(
      '„Marek” już jest na liście',
    );
    expect(page.querySelector('[data-testid="confirmed"]')?.textContent).toContain('Marek');
  });

  it('hides the sign-up form from players when sign-ups are closed', async () => {
    const fixture = await render(quickList({ match: { signupsClosed: true } }));
    const page = fixture.nativeElement as HTMLElement;

    expect(page.querySelector('#ql-name')).toBeNull();
    expect(page.querySelector('[data-testid="closed"]')?.textContent).toContain(
      'Zapisy są zamknięte.',
    );
  });

  it('tells everybody that a list which does not repeat has been played, until it expires', async () => {
    const played = { startsAt: '2020-12-01T20:00:00+01:00', played: true };
    const fixture = await render(quickList({ organizer: true, match: played }));
    const page = fixture.nativeElement as HTMLElement;

    expect(page.querySelector('#ql-name')).toBeNull();
    expect(page.querySelector('[data-testid="closed"]')?.textContent).toContain(
      'Mecz rozegrany — zapisy są zamknięte.',
    );
    expect(page.querySelector('[data-testid="organizer-panel"]')?.textContent).toContain(
      'Mecz rozegrany — listy nie można już zmieniać.',
    );
  });

  it('lets the organizer add people without the anti-bot check, also when sign-ups are closed', async () => {
    const fixture = await render(quickList({ organizer: true, match: { signupsClosed: true } }));
    const page = fixture.nativeElement as HTMLElement;

    expect(page.querySelector('[data-testid="organizer-panel"]')?.textContent).toContain(
      'Otwórz zapisy',
    );
    expect(page.querySelector('[data-testid="closed"]')?.textContent).toContain(
      'zamknięte dla graczy',
    );
    expect(page.querySelector('app-human-check')).toBeNull();
    expect(page.textContent).not.toContain('max 3 osoby');

    const input = page.querySelector<HTMLInputElement>('#ql-name')!;
    input.value = ' Kuba ';
    input.dispatchEvent(new Event('input'));
    page.querySelector<HTMLButtonElement>('form button[type="submit"]')!.click();

    const operation = apollo.expectOne(AddToQuickListDocument);
    expect(operation.operation.variables).toEqual({ token: 'k7Qx2vLp9aBc', name: 'Kuba' });
    operation.flushData({
      addToQuickList: quickList({
        organizer: true,
        match: { signupsClosed: true, signups: [signup({ name: 'Kuba' })] },
      }),
    });
    await settle(fixture);

    expect(page.querySelector('[data-testid="confirmed"]')?.textContent).toContain('Kuba');
    expect(input.value).toBe('');
  });

  it('shows players no panel, no link to copy and no removing', async () => {
    const fixture = await render(quickList({ match: { signups: [signup({ name: 'Anna' })] } }));
    const page = fixture.nativeElement as HTMLElement;

    expect(page.querySelector('[data-testid="organizer-panel"]')).toBeNull();
    expect(page.querySelector('li button')).toBeNull();
    // Nobody waits: no panel for the waiting list
    expect(page.querySelector('[data-testid="waitlist-panel"]')).toBeNull();
    expect(page.querySelector('app-copy-link')).toBeNull();
  });

  it('shows players the teams only once they are published', async () => {
    const hidden = await render(quickList({ match: { signups: [signup({ name: 'Anna' })] } }));
    expect(
      (hidden.nativeElement as HTMLElement).querySelector('[data-testid="lineups"]'),
    ).toBeNull();
    expect((hidden.nativeElement as HTMLElement).querySelector('app-teams-editor')).toBeNull();
    expect((hidden.nativeElement as HTMLElement).querySelector('app-coachpad-export')).toBeNull();
    hidden.destroy();

    const fixture = await render(
      quickList({
        match: {
          lineupsPublished: true,
          teams: teams('Biali'),
          signups: [signup({ name: 'Anna', team: 'AWAY' }), signup({ name: 'Jan', team: 'HOME' })],
        },
      }),
    );
    const members = [
      ...(fixture.nativeElement as HTMLElement).querySelectorAll('[data-testid="lineups"] h3 + ul'),
    ].map((list) => list.textContent?.trim());

    expect(
      (fixture.nativeElement as HTMLElement).querySelector('[data-testid="lineups"]')?.textContent,
    ).toMatch(/Biali.*Drużyna 2/s);
    expect(members).toEqual(['Jan', 'Anna']);
    // …and can go into the CoachPad notebook
    expect(
      (fixture.nativeElement as HTMLElement).querySelector('app-coachpad-export'),
    ).not.toBeNull();
    // The teams take the list's place
    expect(
      (fixture.nativeElement as HTMLElement).querySelector('[data-testid="confirmed"]'),
    ).toBeNull();
  });

  it('gives the organizer the list with the teams once the sign-ups are closed', async () => {
    const open = await render(
      quickList({ organizer: true, match: { signups: [signup({ name: 'Anna' })] } }),
    );
    const before = open.nativeElement as HTMLElement;
    expect(before.querySelector('app-teams-editor')).toBeNull();
    expect(before.querySelector('[data-testid="teams-later"]')?.textContent).toContain(
      'po zamknięciu zapisów',
    );
    open.destroy();

    const fixture = await render(
      quickList({
        organizer: true,
        match: { signupsClosed: true, signups: [signup({ name: 'Anna' })] },
      }),
    );
    const page = fixture.nativeElement as HTMLElement;

    // One list: the team buttons and the remove button in the same row
    expect(page.querySelectorAll('[data-testid="confirmed"]')).toHaveLength(1);
    const row = page.querySelector('app-teams-editor [data-testid="confirmed"] li')!;
    expect(row.querySelector('button[aria-label="Anna: Drużyna 1"]')).not.toBeNull();
    expect(row.querySelector('button[aria-label="Usuń: Anna"]')?.textContent?.trim()).toBe('Usuń');
    expect(page.querySelector('[data-testid="teams-later"]')).toBeNull();
  });

  it('gives the selector the teams but no panel, and tells everybody who picks them', async () => {
    const fixture = await render(
      quickList({
        selector: true,
        match: {
          signupsClosed: true,
          signups: [signup({ name: 'Anna', mine: true, selector: true }), signup({ name: 'Jan' })],
        },
      }),
    );
    const page = fixture.nativeElement as HTMLElement;

    expect(page.querySelector('[data-testid="selector"]')?.textContent).toContain(
      'Wybierasz składy',
    );
    expect(page.querySelector('[data-testid="organizer-panel"]')).toBeNull();
    const rows = page.querySelectorAll('app-teams-editor [data-testid="confirmed"] li');
    expect(rows[1].querySelector('button[aria-label="Jan: Drużyna 2"]')).not.toBeNull();
    // Withdraw at the own entry only; no − / + at the places
    expect(rows[1].textContent).not.toContain('Usuń');
    expect(page.querySelector('button[aria-label="Jedno miejsce więcej"]')).toBeNull();
    fixture.destroy();

    const player = await render(
      quickList({ match: { signups: [signup({ name: 'Anna', selector: true })] } }),
    );
    const seen = player.nativeElement as HTMLElement;
    expect(seen.querySelector('[data-testid="selector"]')?.textContent?.trim()).toBe(
      'Składy wybiera: Anna',
    );
    expect(seen.querySelector('app-teams-editor')).toBeNull();
  });

  it('lets the organizer remove an entry after confirming', async () => {
    const anna = signup({ name: 'Anna' });
    const fixture = await render(quickList({ organizer: true, match: { signups: [anna] } }));
    const page = fixture.nativeElement as HTMLElement;

    page.querySelector<HTMLButtonElement>('li button[aria-label="Usuń: Anna"]')!.click();
    await settle(fixture);
    apollo.expectNone(RemoveFromQuickListDocument);
    page.querySelector<HTMLButtonElement>('li button[aria-label="Tak, usuń: Anna"]')!.click();

    const operation = apollo.expectOne(RemoveFromQuickListDocument);
    expect(operation.operation.variables).toEqual({ token: 'k7Qx2vLp9aBc', signupId: anna.id });
    operation.flushData({ removeFromQuickList: quickList({ organizer: true }) });
    await settle(fixture);

    expect(page.textContent).toContain('Nikt się jeszcze nie dopisał.');
  });

  it('fetches the list again when somebody comes back to the page', async () => {
    const fixture = await render(quickList({ match: { signups: [signup({ name: 'Anna' })] } }));
    const page = fixture.nativeElement as HTMLElement;

    document.dispatchEvent(new Event('visibilitychange'));
    apollo.expectOne(QuickListDocument).flushData({
      quickList: quickList({
        match: { signups: [signup({ name: 'Anna' }), signup({ name: 'Jan' })] },
      }),
    });
    await new Promise((resolve) => setTimeout(resolve));
    await settle(fixture);

    expect(page.querySelector('[data-testid="confirmed"]')?.textContent).toContain('Jan');
  });

  it('fetches the list again every few minutes', async () => {
    vi.useFakeTimers({ toFake: ['setInterval'] });
    try {
      await render(quickList());
      vi.advanceTimersByTime(REFRESH_EVERY_MS);
      apollo.expectOne(QuickListDocument).flushData({ quickList: quickList() });
    } finally {
      vi.useRealTimers();
    }
  });

  it('keeps a change made on the page over an older refresh', async () => {
    const mine = signup({ name: 'Jan', mine: true });
    const fixture = await render(quickList({ match: { signups: [mine] } }));
    const page = fixture.nativeElement as HTMLElement;

    document.dispatchEvent(new Event('visibilitychange'));
    const refresh = apollo.expectOne(QuickListDocument);
    page.querySelector<HTMLButtonElement>('li button')!.click();
    apollo
      .expectOne(WithdrawFromQuickListDocument)
      .flushData({ withdrawFromQuickList: quickList() });
    refresh.flushData({ quickList: quickList({ match: { signups: [mine] } }) });
    await new Promise((resolve) => setTimeout(resolve));
    await settle(fixture);

    expect(page.textContent).toContain('Nikt się jeszcze nie dopisał.');
  });

  it('tells that the list has expired', async () => {
    const fixture = TestBed.createComponent(QuickListPage);
    fixture.componentRef.setInput('token', 'Expired00001');
    fixture.detectChanges();
    apollo
      .expectOne(QuickListDocument)
      .graphqlErrors([{ message: 'expired', extensions: { code: 'QUICK_LIST_EXPIRED' } }]);
    await settle(fixture);

    expect(
      (fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')?.textContent,
    ).toBe('Ta lista wygasła. Możesz utworzyć nową.');
  });
});
