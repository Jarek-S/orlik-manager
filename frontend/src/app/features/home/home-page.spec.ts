import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import pl from '../../../../public/i18n/pl.json';
import { Session } from '../../core/auth/session';
import { MyGroups } from '../groups/my-groups';
import { NearestMatch } from '../matches/nearest-match';
import { HomePage } from './home-page';

@Component({ selector: 'app-my-groups', template: 'groups' })
class MyGroupsStub {}

@Component({ selector: 'app-nearest-match', template: 'match' })
class NearestMatchStub {}

describe('HomePage', () => {
  const signedIn = signal(false);

  beforeEach(async () => {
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
      remove: { imports: [MyGroups, NearestMatch] },
      add: { imports: [MyGroupsStub, NearestMatchStub] },
    });
    // The nearest match is a deferred part of the page
    await TestBed.compileComponents();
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

  it('shows a signed-in user their nearest match and groups instead of a quick list', async () => {
    signedIn.set(true);
    const page = await render();

    expect(page.querySelector('app-my-groups')).not.toBeNull();
    await vi.waitFor(() => expect(page.querySelector('app-nearest-match')).not.toBeNull());
    expect(page.querySelector('a[href="/new"]')).toBeNull();
  });
});
