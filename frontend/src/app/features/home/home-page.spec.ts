import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import pl from '../../../../public/i18n/pl.json';
import { Session } from '../../core/auth/session';
import { MyAccount } from '../account/my-account';
import { HomePage } from './home-page';

@Component({ selector: 'app-my-account', template: 'account' })
class MyAccountStub {}

describe('HomePage', () => {
  const signedIn = signal(false);

  beforeEach(() => {
    signedIn.set(false);
    TestBed.configureTestingModule({
      imports: [
        HomePage,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
      providers: [provideRouter([]), { provide: Session, useValue: { signedIn } }],
    });
    TestBed.overrideComponent(HomePage, {
      remove: { imports: [MyAccount] },
      add: { imports: [MyAccountStub] },
    });
  });

  async function render(): Promise<HTMLElement> {
    const fixture = TestBed.createComponent(HomePage);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows the platform name and no account to a visitor', async () => {
    const page = await render();

    expect(page.querySelector('h1')?.textContent).toContain('Orlik Manager');
    expect(page.querySelector('app-my-account')).toBeNull();
  });

  it('shows the account to a signed-in user', async () => {
    signedIn.set(true);
    const page = await render();

    expect(page.querySelector('app-my-account')).not.toBeNull();
  });
});
