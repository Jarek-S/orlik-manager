import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import { GroupScorers } from './group-scorers';
import { GroupScorersDocument, type GroupScorersQuery } from './scorers.generated';

describe('GroupScorers', () => {
  let apollo: ApolloTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        ApolloTestingModule,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
      providers: [provideRouter([])],
    });
    apollo = TestBed.inject(ApolloTestingController);
  });

  afterEach(() => apollo.verify());

  async function show(groupScorers: GroupScorersQuery['groupScorers']): Promise<HTMLElement> {
    const fixture = TestBed.createComponent(GroupScorers);
    fixture.componentRef.setInput('id', 'g1');
    fixture.detectChanges();
    const query = apollo.expectOne(GroupScorersDocument);
    expect(query.operation.variables).toEqual({ groupId: 'g1' });
    query.flushData({
      group: { id: 'g1', name: 'Czwartki' },
      groupScorers,
    });
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows places, goals, assists and matches, and marks the signed-in player', async () => {
    const player = { me: false };
    const page = await show({
      matches: 3,
      players: [
        { ...player, place: 1, playerId: 'p1', name: 'Ania', matches: 3, goals: 4, assists: 1 },
        { ...player, place: 2, playerId: 'p2', name: null, matches: 2, goals: 1, assists: 0 },
        {
          ...player,
          place: 3,
          playerId: 'p3',
          name: 'Ja',
          matches: 1,
          goals: 0,
          assists: 0,
          me: true,
        },
      ],
    });
    const rows = [...page.querySelectorAll('tbody tr')].map((row) =>
      [...row.children].map((cell) => cell.textContent?.trim().replace(/\s+/g, ' ')),
    );

    expect(rows).toEqual([
      ['1', 'Ania', '4', '1', '3'],
      ['2', 'Były zawodnik', '1', '0', '2'],
      ['3', 'Ja (Ty)', '0', '0', '1'],
    ]);
    expect(page.querySelector('header')?.textContent).toContain('Rozegrane mecze: 3.');
  });

  it('says so when nothing has been played', async () => {
    const page = await show({ matches: 0, players: [] });

    expect(page.querySelector('table')).toBeNull();
    expect(page.textContent).toContain('Tabela pojawi się po pierwszym meczu.');
  });
});
