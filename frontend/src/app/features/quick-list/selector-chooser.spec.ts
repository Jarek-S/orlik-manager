import { TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';
import { BrnSelect } from '@spartan-ng/brain/select';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import {
  ChooseQuickListSelectorDocument,
  type QuickListFieldsFragment,
  RenewQuickListSelectorLinkDocument,
} from '../../core/graphql/generated';
import { SelectorChooser } from './selector-chooser';
import { quickList, signup } from './quick-list.testing';

describe('SelectorChooser', () => {
  let apollo: ApolloTestingController;
  const anna = signup({ name: 'Anna' });
  const kuba = signup({ name: 'Kuba', status: 'WAITLIST', waitlistPosition: 1 });

  beforeEach(() => {
    // Spartan's select measures its trigger; jsdom has no ResizeObserver
    globalThis.ResizeObserver ??= class {
      observe = () => undefined;
      unobserve = () => undefined;
      disconnect = () => undefined;
    } as unknown as typeof ResizeObserver;
    TestBed.configureTestingModule({
      imports: [
        SelectorChooser,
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
    const fixture = TestBed.createComponent(SelectorChooser);
    fixture.componentRef.setInput('list', list);
    const changes: QuickListFieldsFragment[] = [];
    fixture.componentInstance.changed.subscribe((changed) => changes.push(changed));
    await settle(fixture);
    return { fixture, page: fixture.nativeElement as HTMLElement, changes };
  }

  /** Apollo's testing backend answers in a later task, after the flush. */
  async function settle(fixture: ReturnType<typeof TestBed.createComponent<SelectorChooser>>) {
    fixture.detectChanges();
    await new Promise((resolve) => setTimeout(resolve));
    await fixture.whenStable();
    fixture.detectChanges();
  }

  function pick(fixture: ReturnType<typeof TestBed.createComponent<SelectorChooser>>, id: string) {
    fixture.debugElement.query(By.directive(BrnSelect)).triggerEventHandler('valueChange', id);
  }

  it('chooses a person and gives the list back', async () => {
    const list = quickList({ organizer: true, match: { signups: [anna, kuba] } });
    const { fixture, page, changes } = await render(list);
    expect(page.querySelector('[data-testid="selector-hint"]')).toBeNull();

    pick(fixture, kuba.id);
    const chosen = quickList({
      organizer: true,
      match: { signups: [anna, { ...kuba, selector: true }] },
    });
    const operation = apollo.expectOne(ChooseQuickListSelectorDocument);
    expect(operation.operation.variables).toEqual({ token: list.token, signupId: kuba.id });
    operation.flushData({ chooseQuickListSelector: chosen });
    await settle(fixture);

    expect(changes).toEqual([chosen]);
  });

  it('chooses nobody: the organizer picks the teams', async () => {
    const list = quickList({
      organizer: true,
      match: { signups: [{ ...anna, selector: true }] },
    });
    const { fixture } = await render(list);

    pick(fixture, '');

    const operation = apollo.expectOne(ChooseQuickListSelectorDocument);
    expect(operation.operation.variables).toEqual({ token: list.token, signupId: null });
    operation.flushData({ chooseQuickListSelector: quickList({ organizer: true }) });
    await settle(fixture);
  });

  it('makes the selector link and shows it once', async () => {
    const list = quickList({
      organizer: true,
      match: { signups: [{ ...anna, selector: true }] },
    });
    const { fixture, page } = await render(list);
    expect(page.querySelector('[data-testid="selector-hint"]')?.textContent).toContain(
      'Anna ułoży i opublikuje składy',
    );

    const create = [...page.querySelectorAll('button')].find(
      (button) => button.textContent?.trim() === 'Link dla wybierającego',
    )!;
    create.click();
    apollo
      .expectOne(RenewQuickListSelectorLinkDocument)
      .flushData({ renewQuickListSelectorLink: 'S'.repeat(43) });
    await settle(fixture);

    const link = page.querySelector<HTMLInputElement>('[data-testid="selector-link"] input');
    expect(link?.value).toBe(`${location.origin}/s/${'S'.repeat(43)}`);
    expect(page.querySelector('[data-testid="selector-link"]')?.textContent).toContain(
      'Link tylko dla: Anna',
    );
  });
});
