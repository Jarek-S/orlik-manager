import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { TranslocoTestingModule } from '@jsverse/transloco';
import pl from '../../../../public/i18n/pl.json';
import { SideMenu } from './side-menu';

@Component({ template: '' })
class Page {}

describe('SideMenu', () => {
  beforeEach(() => {
    TestBed.configureTestingModule({
      imports: [
        SideMenu,
        TranslocoTestingModule.forRoot({
          langs: { pl },
          translocoConfig: { availableLangs: ['pl'], defaultLang: 'pl' },
        }),
      ],
      providers: [provideRouter([{ path: '**', component: Page }])],
    });
  });

  it('links the account, the groups and a list without a group', async () => {
    const fixture = TestBed.createComponent(SideMenu);
    await fixture.whenStable();
    const links = [...(fixture.nativeElement as HTMLElement).querySelectorAll('a')];

    expect(links.map((link) => [link.textContent?.trim(), link.getAttribute('href')])).toEqual([
      ['Konto', '/account'],
      ['Grupy', '/'],
      ['Lista bez grupy', '/new'],
    ]);
  });

  it.each([
    ['/', 'Grupy'],
    ['/groups/new', 'Grupy'],
    ['/groups/0193a0b4?x=1', 'Grupy'],
    ['/account', 'Konto'],
    ['/new', 'Lista bez grupy'],
    ['/privacy', undefined],
  ])('marks where the page %s belongs', async (url, item) => {
    const fixture = TestBed.createComponent(SideMenu);
    await TestBed.inject(Router).navigateByUrl(url);
    await fixture.whenStable();
    const current = (fixture.nativeElement as HTMLElement).querySelectorAll(
      '[aria-current="page"]',
    );

    expect([...current].map((link) => link.textContent?.trim())).toEqual(item ? [item] : []);
  });
});
