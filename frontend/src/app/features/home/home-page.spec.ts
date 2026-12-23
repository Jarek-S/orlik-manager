import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import pl from '../../../../public/i18n/pl.json';
import { Session } from '../../core/auth/session';
import { MyAccount } from '../account/my-account';
import { MyGroups } from '../groups/my-groups';
import { HomePage } from './home-page';

@Component({ selector: 'app-my-account', template: 'account' })
class MyAccountStub {}

@Component({ selector: 'app-my-groups', template: 'groups' })
class MyGroupsStub {}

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
      remove: { imports: [MyAccount, MyGroups] },
      add: { imports: [MyAccountStub, MyGroupsStub] },
    });
  });

  async function render(): Promise<HTMLElement> {
    const fixture = TestBed.createComponent(HomePage);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows the platform name and no account or groups to a visitor', async () => {
    const page = await render();

    expect(page.querySelector('h1')?.textContent).toContain('Orlik Manager');
    expect(page.querySelector('app-my-account')).toBeNull();
    expect(page.querySelector('app-my-groups')).toBeNull();
  });

  it('shows the account and the groups to a signed-in user', async () => {
    signedIn.set(true);
    const page = await render();

    expect(page.querySelector('app-my-account')).not.toBeNull();
    expect(page.querySelector('app-my-groups')).not.toBeNull();
  });
});
