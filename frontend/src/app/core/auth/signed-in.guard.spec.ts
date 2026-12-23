import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { Session } from './session';
import { signedInGuard } from './signed-in.guard';

@Component({ template: '' })
class Page {}

describe('signedInGuard', () => {
  const signedIn = signal(false);

  beforeEach(() =>
    TestBed.configureTestingModule({
      providers: [
        provideRouter([
          { path: '', component: Page },
          { path: 'private', component: Page, canActivate: [signedInGuard] },
        ]),
        { provide: Session, useValue: { signedIn } },
      ],
    }),
  );

  it.each([
    [true, '/private'],
    [false, '/'],
  ])('with signed in = %s ends at %s', async (value, url) => {
    signedIn.set(value);
    const router = TestBed.inject(Router);

    await router.navigateByUrl('/private');

    expect(router.url).toBe(url);
  });
});
