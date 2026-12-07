import { TestBed } from '@angular/core/testing';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import {
  AssignQuickListTeamDocument,
  ClearQuickListTeamsDocument,
  DrawQuickListTeamsDocument,
  PublishQuickListLineupsDocument,
  type QuickListFieldsFragment,
  RenameQuickListTeamDocument,
} from '../../core/graphql/generated';
import { quickList, signup, teams } from './quick-list.testing';
import { TeamsEditor } from './teams-editor';

describe('TeamsEditor', () => {
  let apollo: ApolloTestingController;
  const anna = signup({ name: 'Anna', team: 'HOME' });
  const jan = signup({ name: 'Jan' });
  const ola = signup({ name: 'Ola', status: 'WAITLIST', waitlistPosition: 1 });

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        TeamsEditor,
        ApolloTestingModule,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
    });
    apollo = TestBed.inject(ApolloTestingController);
  });

  afterEach(() => apollo.verify());

  async function render(
    list = quickList({
      organizer: true,
      match: {
        teams: teams('Biali'),
        signups: [anna, jan, ola],
      },
    }),
  ) {
    const fixture = TestBed.createComponent(TeamsEditor);
    fixture.componentRef.setInput('list', list);
    const changes: QuickListFieldsFragment[] = [];
    fixture.componentInstance.changed.subscribe((changed) => changes.push(changed));
    await settle(fixture);
    return { fixture, page: fixture.nativeElement as HTMLElement, changes };
  }

  async function settle(fixture: ReturnType<typeof TestBed.createComponent<TeamsEditor>>) {
    fixture.detectChanges();
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
    fixture.detectChanges();
  }

  function button(page: HTMLElement, label: string): HTMLButtonElement {
    const found = [...page.querySelectorAll('button')].find(
      (b) => (b.getAttribute('aria-label') ?? b.textContent?.trim()) === label,
    );
    expect(found, label).toBeDefined();
    return found!;
  }

  it('shows the people on the list with their teams, not the waiting list', async () => {
    const { page } = await render();

    expect(
      [...page.querySelectorAll('[data-testid="confirmed"] > li > div > span:first-child')].map(
        (s) => s.textContent?.trim(),
      ),
    ).toEqual(['1.Anna', '2.Jan']);
    expect(page.querySelector('[data-testid="places"]')?.textContent).toContain('2 / 2');
    expect(button(page, 'Anna: Biali').getAttribute('aria-pressed')).toBe('true');
    expect(button(page, 'Anna: Drużyna 2').getAttribute('aria-pressed')).toBe('false');
    // Jan is in no team yet: nothing to publish
    expect(button(page, 'Opublikuj składy').disabled).toBe(true);
    expect(page.querySelector('[data-testid="lineups-state"]')?.textContent).toContain(
      'po ich skompletowaniu',
    );
  });

  it('puts a person into a team, and takes them out with a tap on their team', async () => {
    const { fixture, page, changes } = await render();

    button(page, 'Jan: Drużyna 2').click();
    const put = apollo.expectOne(AssignQuickListTeamDocument);
    expect(put.operation.variables).toEqual({
      token: 'k7Qx2vLp9aBc',
      signupId: jan.id,
      side: 'AWAY',
    });
    const updated = quickList({ organizer: true });
    put.flushData({ assignQuickListTeam: updated });
    await settle(fixture);
    expect(changes).toEqual([updated]);

    button(page, 'Anna: Biali').click();
    const out = apollo.expectOne(AssignQuickListTeamDocument);
    expect(out.operation.variables).toEqual({
      token: 'k7Qx2vLp9aBc',
      signupId: anna.id,
      side: null,
    });
    out.flushData({ assignQuickListTeam: updated });
  });

  it('names a team, draws the teams and publishes them', async () => {
    const { page } = await render(
      quickList({
        organizer: true,
        match: { teams: teams('Biali'), signups: [anna, signup({ name: 'Jan', team: 'AWAY' })] },
      }),
    );
    expect(page.querySelector('[data-testid="lineups-state"]')?.textContent).toContain(
      'jeśli gracze mają je zobaczyć',
    );

    const name = page.querySelector<HTMLInputElement>('input[aria-label="Nazwa drużyny 2"]')!;
    name.value = ' Znaczniki ';
    name.dispatchEvent(new Event('change'));
    const renamed = apollo.expectOne(RenameQuickListTeamDocument);
    expect(renamed.operation.variables).toEqual({
      token: 'k7Qx2vLp9aBc',
      side: 'AWAY',
      name: 'Znaczniki',
    });
    renamed.flushData({ renameQuickListTeam: quickList({ organizer: true }) });
    await new Promise((resolve) => setTimeout(resolve));

    button(page, 'Losuj').click();
    apollo
      .expectOne(DrawQuickListTeamsDocument)
      .flushData({ drawQuickListTeams: quickList({ organizer: true }) });
    await new Promise((resolve) => setTimeout(resolve));

    button(page, 'Opublikuj składy').click();
    const published = apollo.expectOne(PublishQuickListLineupsDocument);
    expect(published.operation.variables).toEqual({ token: 'k7Qx2vLp9aBc', published: true });
    published.flushData({ publishQuickListLineups: quickList({ organizer: true }) });
  });

  it('clears the teams only after confirming', async () => {
    const { fixture, page } = await render();

    button(page, 'Wyczyść').click();
    await settle(fixture);
    apollo.expectNone(ClearQuickListTeamsDocument);
    expect(page.textContent).toContain('Wyczyścić składy?');
    button(page, 'Tak, wyczyść').click();

    apollo
      .expectOne(ClearQuickListTeamsDocument)
      .flushData({ clearQuickListTeams: quickList({ organizer: true }) });
    await settle(fixture);
    expect(page.textContent).not.toContain('Wyczyścić składy?');
  });

  it('switches to the teams in two columns and back', async () => {
    const { fixture, page } = await render();

    button(page, 'Składy').click();
    await settle(fixture);
    expect(page.querySelector('[data-testid="confirmed"]')).toBeNull();
    expect(
      [...page.querySelectorAll('[data-testid="lineups"] h3')].map((h) =>
        h.textContent?.replace(/\s+/g, ' ').trim(),
      ),
    ).toEqual(['Biali (1)', 'Drużyna 2 (0)', 'Bez drużyny (1)']);
    expect(button(page, 'Składy').getAttribute('aria-pressed')).toBe('true');

    button(page, 'Lista').click();
    await settle(fixture);
    expect(page.querySelector('[data-testid="confirmed"]')).not.toBeNull();
  });
  it('publishes only when everybody is in a team and the teams are even', async () => {
    const people = (...sides: ('HOME' | 'AWAY' | null)[]) =>
      quickList({
        organizer: true,
        match: { signups: sides.map((team, i) => signup({ name: `Gracz ${i}`, team })) },
      });
    const cases: [QuickListFieldsFragment, boolean][] = [
      [people('HOME', 'AWAY', 'HOME', 'AWAY'), true],
      [people('HOME', 'AWAY', 'HOME'), true],
      [people('HOME', 'HOME', 'HOME', 'AWAY'), false],
      [people('HOME', 'AWAY', 'HOME', null), false],
      [people(), false],
    ];
    for (const [list, enabled] of cases) {
      const { fixture, page } = await render(list);
      expect(button(page, 'Opublikuj składy').disabled, JSON.stringify(list.match.signups)).toBe(
        !enabled,
      );
      fixture.destroy();
    }
  });
  it('warns when published teams are no longer complete', async () => {
    const published = (...sides: ('HOME' | 'AWAY' | null)[]) =>
      quickList({
        organizer: true,
        match: {
          lineupsPublished: true,
          signups: sides.map((team, i) => signup({ name: `Gracz ${i}`, team })),
        },
      });

    const even = await render(published('HOME', 'AWAY'));
    expect(even.page.querySelector('[data-testid="lineups-state"]')?.textContent).toContain(
      'gracze mogą je zobaczyć',
    );
    even.fixture.destroy();

    const { page } = await render(published('HOME', 'AWAY', null));
    expect(page.querySelector('[data-testid="lineups-state"]')?.textContent).toContain(
      'opublikowane, ale niekompletne',
    );
    expect(button(page, 'Ukryj składy').disabled).toBe(false);
  });
});
