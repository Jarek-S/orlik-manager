import { TestBed } from '@angular/core/testing';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import {
  CloseQuickListSignupsDocument,
  type QuickListFieldsFragment,
  RenewQuickListOrganizerLinkDocument,
  UpdateQuickListDocument,
} from '../../core/graphql/generated';
import { OrganizerPanel } from './organizer-panel';
import { quickList } from './quick-list.testing';

describe('OrganizerPanel', () => {
  let apollo: ApolloTestingController;

  beforeEach(() => {
    // The time list (Spartan's select) measures its trigger; jsdom has no ResizeObserver
    globalThis.ResizeObserver ??= class {
      observe = () => undefined;
      unobserve = () => undefined;
      disconnect = () => undefined;
    } as unknown as typeof ResizeObserver;
    TestBed.configureTestingModule({
      imports: [
        OrganizerPanel,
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

  async function render(list = quickList({ organizer: true })) {
    const fixture = TestBed.createComponent(OrganizerPanel);
    fixture.componentRef.setInput('list', list);
    const changes: QuickListFieldsFragment[] = [];
    fixture.componentInstance.changed.subscribe((changed) => changes.push(changed));
    await settle(fixture);
    return { fixture, page: fixture.nativeElement as HTMLElement, changes };
  }

  /** Apollo's testing backend answers in a later task, after the flush. */
  async function settle(fixture: ReturnType<typeof TestBed.createComponent<OrganizerPanel>>) {
    fixture.detectChanges();
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
    fixture.detectChanges();
  }

  function button(page: HTMLElement, text: string): HTMLButtonElement {
    const found = [...page.querySelectorAll('button')].find((b) => b.textContent?.trim() === text);
    expect(found, text).toBeDefined();
    return found!;
  }

  it('gives the link for players', async () => {
    const { page } = await render();

    expect(
      page.querySelector<HTMLInputElement>('input[aria-label="Kopiuj link dla graczy"]')!.value,
    ).toMatch(/\/m\/k7Qx2vLp9aBc$/);
  });

  it('shows a computer the link for players as a QR code too, not a phone', async () => {
    const computer = await render();
    button(computer.page, 'Kod QR').click();
    await settle(computer.fixture);
    expect(
      computer.page.querySelector('[data-testid="qr-code"]')?.getAttribute('aria-label'),
    ).toMatch(/\/m\/k7Qx2vLp9aBc$/);
    computer.fixture.destroy();

    vi.stubGlobal(
      'matchMedia',
      vi.fn((query: string) => ({ matches: query === '(pointer: coarse)' })),
    );
    const phone = await render();
    expect(phone.page.querySelector('app-qr-code')).toBeNull();
    vi.unstubAllGlobals();
  });

  it('closes the sign-ups', async () => {
    const { page } = await render();
    button(page, 'Zamknij zapisy').click();

    const operation = apollo.expectOne(CloseQuickListSignupsDocument);
    expect(operation.operation.variables).toEqual({ token: 'k7Qx2vLp9aBc', closed: true });
    operation.flushData({ closeQuickListSignups: quickList({ organizer: true }) });
  });

  it('edits the details starting from the current ones', async () => {
    const { fixture, page } = await render(
      quickList({
        organizer: true,
        repeatsWeekly: true,
        match: { venue: 'Orlik Słoneczna', signupLimit: 12, note: 'Zbiórka' },
      }),
    );
    button(page, 'Edytuj listę').click();
    await settle(fixture);
    const limit = page.querySelector<HTMLInputElement>('#qe-limit')!;
    expect(page.querySelector<HTMLInputElement>('#qe-venue')!.value).toBe('Orlik Słoneczna');
    limit.value = '10';
    limit.dispatchEvent(new Event('input'));
    button(page, 'Zapisz zmiany').click();

    const operation = apollo.expectOne(UpdateQuickListDocument);
    expect(operation.operation.variables).toEqual({
      input: {
        token: 'k7Qx2vLp9aBc',
        date: '2099-12-01',
        time: '20:00',
        venue: 'Orlik Słoneczna',
        signupLimit: 10,
        note: 'Zbiórka',
        repeatsWeekly: true,
      },
    });
    operation.flushData({ updateQuickList: quickList({ organizer: true }) });
    await settle(fixture);

    expect(page.querySelector('#qe-limit')).toBeNull();
  });

  it('shows the new organizer link once after confirming', async () => {
    const { fixture, page } = await render();
    button(page, 'Resetuj link organizatora').click();
    await settle(fixture);
    expect(page.textContent).toContain('Obecny link organizatora przestanie działać');
    button(page, 'Utwórz nowy link').click();

    apollo
      .expectOne(RenewQuickListOrganizerLinkDocument)
      .flushData({ renewQuickListOrganizerLink: 'n'.repeat(43) });
    await settle(fixture);

    expect(
      page.querySelector<HTMLInputElement>('[data-testid="renewed-link"] input')!.value,
    ).toMatch(/\/o\/n{43}$/);
  });

  it('offers no changes after the kick-off', async () => {
    const { fixture, page } = await render();
    fixture.componentRef.setInput('started', true);
    await settle(fixture);

    expect(page.textContent).toContain('Mecz już się zaczął');
    const buttons = [...page.querySelectorAll('button')].map((b) => b.textContent?.trim());
    expect(buttons).not.toContain('Edytuj listę');
    expect(buttons).not.toContain('Zamknij zapisy');
  });
});
