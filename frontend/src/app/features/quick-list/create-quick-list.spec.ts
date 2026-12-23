import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApolloTestingController, ApolloTestingModule } from 'apollo-angular/testing';
import pl from '../../../../public/i18n/pl.json';
import { Session } from '../../core/auth/session';
import { CreateQuickListDocument } from '../../core/graphql/generated';
import {
  controlledFakeTurnstile,
  provideFakeTurnstile,
  TEST_HUMAN_CHECK_TOKEN,
} from '../../shared/human-check/testing';
import { CreateQuickList } from './create-quick-list';
import { quickList } from './quick-list.testing';

describe('CreateQuickList', () => {
  let apollo: ApolloTestingController;
  const signedIn = signal(false);

  beforeEach(() => {
    signedIn.set(false);
    TestBed.configureTestingModule({
      imports: [
        CreateQuickList,
        ApolloTestingModule,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
      providers: [
        provideRouter([]),
        provideFakeTurnstile(),
        { provide: Session, useValue: { signedIn } },
      ],
    });
  });

  afterEach(() => apollo.verify());

  /** Creates the component; a test may override providers (e.g. Turnstile) before calling this. */
  async function render() {
    apollo = TestBed.inject(ApolloTestingController);
    const fixture = TestBed.createComponent(CreateQuickList);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture;
  }

  function fill(page: HTMLElement, name: string, value: string) {
    const field = page.querySelector<HTMLInputElement | HTMLTextAreaElement>(
      `[formcontrolname="${name}"]`,
    )!;
    field.value = value;
    field.dispatchEvent(new Event('input'));
  }

  it('mentions doing without an account only to a visitor', async () => {
    const fixture = await render();
    const page = fixture.nativeElement as HTMLElement;
    expect(page.querySelector('h1 + p')?.textContent).toContain('Bez konta i bez logowania.');

    signedIn.set(true);
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.querySelector('h1 + p')?.textContent?.trim()).toBe(
      'Dostaniesz link dla graczy i osobny link organizatora.',
    );
  });

  it('creates the list and shows both links', async () => {
    const fixture = await render();
    const page = fixture.nativeElement as HTMLElement;
    // The day comes from the date picker (a calendar in a popover), as a local-midnight Date
    fixture.componentInstance['form'].controls.details.controls.date.setValue(
      new Date(2099, 11, 1),
    );
    fill(page, 'venue', ' Orlik Słoneczna ');
    fill(page, 'note', '');
    fill(page, 'organizerName', ' Marek ');
    page.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();

    const operation = apollo.expectOne(CreateQuickListDocument);
    expect(operation.operation.variables).toEqual({
      input: {
        date: '2099-12-01',
        time: '20:00',
        venue: 'Orlik Słoneczna',
        signupLimit: 14,
        note: null,
        repeatsWeekly: false,
        organizerName: 'Marek',
        humanCheck: TEST_HUMAN_CHECK_TOKEN,
      },
    });
    operation.flushData({
      createQuickList: {
        __typename: 'CreatedQuickList',
        organizerToken: 'secret-organizer',
        list: quickList(),
      },
    });
    await fixture.whenStable();
    fixture.detectChanges();

    const links = [...page.querySelectorAll<HTMLInputElement>('app-copy-link input')].map(
      (i) => i.value,
    );
    expect(links).toEqual([
      `${location.origin}/m/k7Qx2vLp9aBc`,
      `${location.origin}/o/secret-organizer`,
    ]);
    expect(page.textContent).toContain('później nie da się go wyświetlić ponownie');
  });

  it('sent before the human check has passed, waits for it and then sends itself', async () => {
    const turnstile = controlledFakeTurnstile();
    TestBed.overrideProvider(turnstile.provider.provide, { useValue: turnstile.provider.useValue });
    const fixture = await render();
    const page = fixture.nativeElement as HTMLElement;
    fixture.componentInstance['form'].controls.details.controls.date.setValue(
      new Date(2099, 11, 1),
    );
    fill(page, 'venue', 'Orlik Słoneczna');
    page.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    fixture.detectChanges();

    apollo.expectNone(CreateQuickListDocument);
    expect(page.querySelector('[role="status"]')?.textContent).toContain(
      'sprawdzamy, czy nie jesteś robotem',
    );

    turnstile.askForClick();
    fixture.detectChanges();
    expect(page.querySelector('[role="status"]')?.textContent).toContain('Potwierdź powyżej');

    turnstile.pass();
    fixture.detectChanges();
    await fixture.whenStable();

    const operation = apollo.expectOne(CreateQuickListDocument);
    expect(operation.operation.variables['input'].humanCheck).toBe(TEST_HUMAN_CHECK_TOKEN);
    operation.flushData({
      createQuickList: {
        __typename: 'CreatedQuickList',
        organizerToken: 'secret-organizer',
        list: quickList(),
      },
    });
    await fixture.whenStable();
    fixture.detectChanges();
    expect(page.querySelector('[role="status"]')).toBeNull();
  });

  it('sends nothing while required fields are empty', async () => {
    const fixture = await render();
    const page = fixture.nativeElement as HTMLElement;
    fill(page, 'venue', '   ');
    page.querySelector<HTMLButtonElement>('button[type="submit"]')!.click();
    fixture.detectChanges();

    apollo.expectNone(CreateQuickListDocument);
    expect(page.textContent).toContain('Uzupełnij to pole.');
  });
});
