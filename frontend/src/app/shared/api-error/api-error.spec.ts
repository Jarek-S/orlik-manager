import { TestBed } from '@angular/core/testing';
import { CombinedGraphQLErrors } from '@apollo/client/errors';
import { TranslocoTestingModule } from '@jsverse/transloco';
import { ApiError } from './api-error';

describe('ApiError', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        ApiError,
        TranslocoTestingModule.forRoot({
          langs: {
            pl: {
              errors: {
                ACCESS_DENIED: 'Nie masz do tego dostępu.',
                TOO_MANY_PLAYERS: 'Najwyżej {{ max }} zawodników.',
                UNKNOWN: 'Coś poszło nie tak.',
              },
            },
          },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
          preloadLangs: true,
        }),
      ],
    });
  });

  async function render(extensions: Record<string, unknown>): Promise<string> {
    const fixture = TestBed.createComponent(ApiError);
    fixture.componentRef.setInput(
      'error',
      new CombinedGraphQLErrors({ errors: [{ message: 'Failed', extensions }] }),
    );
    await fixture.whenStable();
    return (
      (fixture.nativeElement as HTMLElement).querySelector('[role="alert"]')?.textContent ?? ''
    );
  }

  it('translates the error code', async () => {
    expect(await render({ code: 'ACCESS_DENIED' })).toBe('Nie masz do tego dostępu.');
  });

  it('puts the parameters into the message', async () => {
    expect(await render({ code: 'TOO_MANY_PLAYERS', parameters: { max: 11 } })).toBe(
      'Najwyżej 11 zawodników.',
    );
  });

  it('falls back to a general message for a code without a translation', async () => {
    expect(await render({ code: 'BRAND_NEW_CODE' })).toBe('Coś poszło nie tak.');
  });
});
