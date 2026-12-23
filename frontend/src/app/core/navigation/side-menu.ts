import { Component, computed, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { NgIcon, provideIcons } from '@ng-icons/core';
import { lucideCircleUser, lucideClipboardList, lucideUsers } from '@ng-icons/lucide';
import { filter, map } from 'rxjs';

const ITEMS = [
  { key: 'account', link: '/account', icon: 'lucideCircleUser', pages: /^\/account$/ },
  // The start page of a signed-in user is the list of their groups
  { key: 'groups', link: '/', icon: 'lucideUsers', pages: /^\/(groups\/.+)?$/ },
  { key: 'quickList', link: '/new', icon: 'lucideClipboardList', pages: /^\/new$/ },
];

/** A signed-in user's menu: a column on the left, on a phone a row under the top bar. */
@Component({
  selector: 'app-side-menu',
  imports: [TranslocoDirective, RouterLink, NgIcon],
  providers: [provideIcons({ lucideCircleUser, lucideClipboardList, lucideUsers })],
  host: {
    class:
      'block shrink-0 border-b bg-(--navy-900)/70 md:w-56 md:border-r md:overflow-y-auto md:border-b-0',
  },
  template: `
    <nav *transloco="let t; prefix: 'menu'" [attr.aria-label]="t('label')">
      <ul class="flex gap-1 p-2 max-md:justify-center md:flex-col md:p-3">
        @for (item of items(); track item.key) {
          <li>
            <a
              [routerLink]="item.link"
              [attr.aria-current]="item.current ? 'page' : null"
              class="flex items-center gap-3 rounded-md px-3 py-2 text-sm text-muted-foreground hover:bg-white/10 hover:text-foreground aria-[current=page]:bg-white/15 aria-[current=page]:font-semibold aria-[current=page]:text-foreground max-md:gap-1.5 max-md:px-2"
            >
              <ng-icon [name]="item.icon" aria-hidden="true" class="text-lg" />
              {{ t(item.key) }}
            </a>
          </li>
        }
      </ul>
    </nav>
  `,
})
export class SideMenu {
  private readonly router = inject(Router);

  private readonly url = toSignal(
    this.router.events.pipe(
      filter((event) => event instanceof NavigationEnd),
      map((event) => event.urlAfterRedirects),
    ),
    { initialValue: this.router.url },
  );

  protected readonly items = computed(() => {
    const path = this.url().split(/[?#]/)[0];
    return ITEMS.map((item) => ({ ...item, current: item.pages.test(path) }));
  });
}
