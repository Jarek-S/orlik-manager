import { TestBed } from '@angular/core/testing';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import {
  type QuickListFieldsFragment,
  UpdateQuickListDocument,
} from '../../core/graphql/generated';
import { PlacesControl } from './places-control';
import { quickList, signup } from './quick-list.testing';

describe('PlacesControl', () => {
  let apollo: ApolloTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        PlacesControl,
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

  async function render(list: QuickListFieldsFragment) {
    const fixture = TestBed.createComponent(PlacesControl);
    fixture.componentRef.setInput('list', list);
    const changes: QuickListFieldsFragment[] = [];
    fixture.componentInstance.changed.subscribe((changed) => changes.push(changed));
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return { page: fixture.nativeElement as HTMLElement, changes };
  }

  function button(page: HTMLElement, label: string): HTMLButtonElement {
    return page.querySelector<HTMLButtonElement>(`button[aria-label="${label}"]`)!;
  }

  it('lets the organizer add a place at once, keeping the other details', async () => {
    const list = quickList({
      organizer: true,
      match: { signupLimit: 10, signups: [signup({ name: 'Anna' })] },
    });
    const { page, changes } = await render(list);

    expect(page.querySelector('[data-testid="places"]')?.textContent).toContain('1 / 10 miejsc');
    button(page, 'Jedno miejsce więcej').click();

    const update = apollo.expectOne(UpdateQuickListDocument);
    expect(update.operation.variables).toEqual({
      input: {
        token: list.token,
        date: list.match.date,
        time: list.match.time.slice(0, 5),
        venue: list.match.venue,
        signupLimit: 11,
        note: list.match.note,
        repeatsWeekly: list.repeatsWeekly,
      },
    });
    const updated = quickList({ organizer: true, match: { signupLimit: 11 } });
    update.flushData({ updateQuickList: updated });
    await new Promise((resolve) => setTimeout(resolve));
    expect(changes).toEqual([updated]);
  });

  it('takes a place away, but not below 8', async () => {
    const { page } = await render(quickList({ organizer: true, match: { signupLimit: 9 } }));

    button(page, 'Jedno miejsce mniej').click();
    const update = apollo.expectOne(UpdateQuickListDocument);
    expect(update.operation.variables['input'].signupLimit).toBe(8);
    update.flushData({ updateQuickList: quickList({ organizer: true }) });
  });

  it('moves an older, smaller list straight to the minimum', async () => {
    const { page } = await render(quickList({ organizer: true, match: { signupLimit: 2 } }));

    expect(button(page, 'Jedno miejsce mniej').disabled).toBe(true);
    button(page, 'Jedno miejsce więcej').click();
    const update = apollo.expectOne(UpdateQuickListDocument);
    expect(update.operation.variables['input'].signupLimit).toBe(8);
    update.flushData({ updateQuickList: quickList({ organizer: true }) });
  });

  it('shows players only the number', async () => {
    const { page } = await render(quickList({ match: { signupLimit: 10 } }));

    expect(page.querySelector('[data-testid="places"]')?.textContent).toContain('0 / 10 miejsc');
    expect(page.querySelector('button')).toBeNull();
  });

  it('shows the organizer only the number after the kick-off', async () => {
    const { page } = await render(
      quickList({ organizer: true, match: { startsAt: '2020-01-01T19:00:00Z' } }),
    );

    expect(page.querySelector('button')).toBeNull();
  });
});
