import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { rememberReturn, returnGuard } from './return-path';
import { Session } from './session';

@Component({ template: '' })
class Page {}

describe('returnGuard', () => {
  const signedIn = signal(false);

  beforeEach(() => {
    localStorage.clear();
    sessionStorage.clear();
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: '', pathMatch: 'full', component: Page, canActivate: [returnGuard] },
          { path: '**', component: Page },
        ]),
        { provide: Session, useValue: { signedIn } },
      ],
    });
  });

  afterEach(() => {
    vi.useRealTimers();
    localStorage.clear();
    sessionStorage.clear();
  });

  async function start(): Promise<string> {
    const router = TestBed.inject(Router);
    await router.navigateByUrl('/elsewhere');
    await router.navigateByUrl('/');
    return router.url;
  }

  it.each([
    [true, '/groups/1', '/groups/1'],
    [true, '/invite/abc', '/invite/abc'],
    [false, '/invite/abc', '/invite/abc'],
    [false, '/groups/1', '/'],
    [true, '//evil.example', '/'],
    [true, 'https://evil.example', '/'],
  ])('signed in = %s, remembered %s: ends at %s', async (value, path, url) => {
    signedIn.set(value);
    rememberReturn(path);

    expect(await start()).toBe(url);
  });

  it('goes back only once', async () => {
    signedIn.set(true);
    rememberReturn('/groups/1');

    expect(await start()).toBe('/groups/1');
    expect(await start()).toBe('/');
  });

  /** Another tab has its own session storage; the local one is shared. */
  function inAnotherTab(): void {
    sessionStorage.clear();
  }

  it('goes back in the tab from the e-mail also when the first one has just gone back', async () => {
    signedIn.set(true);
    rememberReturn('/invite/abc');
    expect(await start()).toBe('/invite/abc');

    inAnotherTab();
    expect(await start()).toBe('/invite/abc');
    expect(await start()).toBe('/');
  });

  it('goes back where this tab signed in from, whatever other tabs do', async () => {
    signedIn.set(true);
    rememberReturn('/invite/abc');
    localStorage.clear();

    expect(await start()).toBe('/invite/abc');
  });

  it('goes back again after signing in again from the same page', async () => {
    signedIn.set(true);
    rememberReturn('/invite/abc');
    expect(await start()).toBe('/invite/abc');
    rememberReturn('/invite/abc');

    expect(await start()).toBe('/invite/abc');
  });

  it('does not send another tab back later', async () => {
    signedIn.set(true);
    vi.useFakeTimers({ toFake: ['Date'] });
    rememberReturn('/groups/1');
    expect(await start()).toBe('/groups/1');

    inAnotherTab();
    vi.setSystemTime(Date.now() + 60 * 1000 + 1);
    expect(await start()).toBe('/');
  });

  it('forgets after a day', async () => {
    signedIn.set(true);
    vi.useFakeTimers({ toFake: ['Date'] });
    rememberReturn('/groups/1');
    vi.setSystemTime(Date.now() + 24 * 60 * 60 * 1000 + 1);

    expect(await start()).toBe('/');
  });
});
