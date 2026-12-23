import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import pl from '../../../../public/i18n/pl.json';
import { Session } from '../../core/auth/session';
import { MyGroups } from '../groups/my-groups';
import { HomePage } from './home-page';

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
      remove: { imports: [MyGroups] },
      add: { imports: [MyGroupsStub] },
    });
  });

  async function render(): Promise<HTMLElement> {
    const fixture = TestBed.createComponent(HomePage);
    await fixture.whenStable();
    return fixture.nativeElement as HTMLElement;
  }

  it('shows the platform name and offers a visitor a quick list', async () => {
    const page = await render();

    expect(page.querySelector('h1')?.textContent).toContain('Orlik Manager');
    expect(page.querySelector('section a[href="/new"]')).not.toBeNull();
    expect(page.querySelector('app-my-groups')).toBeNull();
  });

  it('shows a signed-in user their groups instead of a quick list', async () => {
    signedIn.set(true);
    const page = await render();

    expect(page.querySelector('app-my-groups')).not.toBeNull();
    expect(page.querySelector('a[href="/new"]')).toBeNull();
  });
});
