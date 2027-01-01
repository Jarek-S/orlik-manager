import {
  Component,
  computed,
  DestroyRef,
  DOCUMENT,
  effect,
  inject,
  input,
  linkedSignal,
  signal,
  untracked,
  viewChild,
} from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { rxResource, toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { TranslocoDirective, TranslocoPipe, TranslocoService } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { catchError, map, type Observable, of } from 'rxjs';
import {
  AddToQuickListDocument,
  QuickListDocument,
  type QuickListFieldsFragment,
  RemoveFromQuickListDocument,
  SignUpForQuickListDocument,
  WithdrawFromQuickListDocument,
} from './quick-list.generated';
import { ApiError } from '../../shared/api-error/api-error';
import { HumanCheck } from '../../shared/human-check/human-check';
import { AllowedText, cleanText, letterRequired } from '../../shared/user-text/user-text';
import { CoachPadExport } from './coachpad-export';
import { formatMatchDate } from '../../shared/match-time/match-date';
import { Lineups } from '../../shared/teams/lineups';
import { OrganizerPanel } from './organizer-panel';
import { PersonName } from '../../shared/teams/person-name';
import { PlacesControl } from './places-control';
import { TeamsEditor } from './teams-editor';

type Signup = QuickListFieldsFragment['match']['signups'][number];

/** One person by the name, as the API compares them: case, extra spaces and the way accents are written aside. */
function sameName(a: string, b: string): boolean {
  return cleanText(a).toLowerCase() === cleanText(b).toLowerCase();
}

/** How often an open page fetches the list again, so changes by others show up without reloading it. */
export const REFRESH_EVERY_MS = 60 * 1000;

/**
 * The page behind the public link (`/m/<token>`): the current date, who is on the list and on the waiting list,
 * signing up with a name and withdrawing this browser's own entries. The browser is recognized by its cookie; a
 * browser that manages the list also gets the organizer panel, removes any entry, and adds people with the same form
 * but without the anti-bot check and the per-browser limit, also when the sign-ups are closed.
 */
@Component({
  selector: 'app-quick-list-page',
  imports: [
    TranslocoDirective,
    TranslocoPipe,
    AllowedText,
    ReactiveFormsModule,
    RouterLink,
    HlmButton,
    ApiError,
    HumanCheck,
    NgTemplateOutlet,
    OrganizerPanel,
    PersonName,
    PlacesControl,
    TeamsEditor,
    Lineups,
    CoachPadExport,
  ],
  templateUrl: './quick-list-page.html',
})
export class QuickListPage {
  private readonly apollo = inject(Apollo);
  private readonly transloco = inject(TranslocoService);
  private readonly humanCheck = viewChild(HumanCheck);
  private readonly lang = toSignal(this.transloco.langChanges$, {
    initialValue: this.transloco.getActiveLang(),
  });

  /** From the route `/m/:token`. */
  readonly token = input.required<string>();

  private readonly loaded = rxResource({
    params: () => this.token(),
    stream: ({ params: token }) =>
      this.apollo
        .query({ query: QuickListDocument, variables: { token }, fetchPolicy: 'no-cache' })
        .pipe(
          map((result) => ({ list: result.data?.quickList ?? null, error: null as unknown })),
          // An error as a value: a resource in its error state throws from value(), also in signals built on it
          catchError((error: unknown) => of({ list: null, error })),
        ),
  });

  /** The latest state: from loading, then from each sign-up or withdrawal. */
  protected readonly list = linkedSignal<QuickListFieldsFragment | null>(
    () => this.loaded.value()?.list ?? null,
  );
  protected readonly loading = this.loaded.isLoading;
  protected readonly loadError = computed(() => this.loaded.value()?.error ?? null);

  protected readonly confirmed = computed(() =>
    this.signups().filter((s) => s.status === 'CONFIRMED'),
  );
  protected readonly waitlist = computed(() =>
    this.signups().filter((s) => s.status === 'WAITLIST'),
  );
  protected readonly when = computed(() => {
    const list = this.list();
    return list ? formatMatchDate(list.match.startsAt, this.lang()) : '';
  });
  protected readonly started = computed(() => {
    const list = this.list();
    return list ? new Date(list.match.startsAt).getTime() <= Date.now() : false;
  });
  /** The match is over: a list that does not repeat stays like this until it expires. */
  protected readonly played = computed(() => this.list()?.match.played ?? false);
  protected readonly organizer = computed(() => this.list()?.organizer ?? false);
  /** The organizer, or the person the organizer chose to pick the teams (on their own phone or by the link). */
  protected readonly picksTeams = computed(
    () => this.organizer() || (this.list()?.selector ?? false),
  );
  /** The person chosen to pick the teams, shown to everybody. */
  protected readonly selectorName = computed(
    () => this.signups().find((signup) => signup.selector)?.name ?? null,
  );
  protected readonly closed = computed(() => this.list()?.match.signupsClosed ?? false);
  /** The teams are picked once the sign-ups are closed or the match has started. */
  protected readonly teamsMode = computed(
    () => this.picksTeams() && (this.closed() || this.started()),
  );
  /** The sign-up form is there: until the kick-off, for players only while the sign-ups are open. */
  protected readonly canAdd = computed(
    () => !this.started() && (this.organizer() || !this.closed()),
  );
  protected readonly full = computed(() => {
    const list = this.list();
    return list ? this.confirmed().length >= list.match.signupLimit : false;
  });
  /** This browser has an entry already, or manages the list: the form adds others, not oneself. */
  protected readonly addsOthers = computed(
    () => this.organizer() || this.signups().some((signup) => signup.mine),
  );

  protected readonly name = new FormControl('', {
    nonNullable: true,
    validators: [Validators.required, letterRequired, Validators.maxLength(40)],
  });
  protected readonly signUpForm = new FormGroup({ name: this.name });
  protected readonly busy = signal(false);
  protected readonly actionError = signal<unknown>(null);
  protected readonly waitingForCheck = signal(false);
  /** The name typed is on the list or the waiting list already: said at once, before asking the server. */
  protected readonly nameTaken = signal<string | null>(null);
  /** The entry whose "remove" the organizer pressed: it asks once more before removing. */
  protected readonly confirmingRemoval = signal<string | null>(null);

  /** Counts the changes made on this page: a refresh asked for before one of them is out of date. */
  private changes = 0;

  constructor() {
    // Others' changes (sign-ups, the teams, closing) without reloading the page: every minute while the page is
    // seen, and at once when somebody comes back to it (e.g. from the messenger the link came in)
    const document = inject(DOCUMENT);
    const destroyRef = inject(DestroyRef);
    const refreshWhenSeen = () => {
      if (document.visibilityState === 'visible') {
        this.refresh();
      }
    };
    const timer = setInterval(refreshWhenSeen, REFRESH_EVERY_MS);
    document.addEventListener('visibilitychange', refreshWhenSeen);
    destroyRef.onDestroy(() => {
      clearInterval(timer);
      document.removeEventListener('visibilitychange', refreshWhenSeen);
    });

    // Added to a phone's home screen, the icon opens this list, not the home page: the list's own manifest
    // (backend, QuickListManifestController) while its page is open, the site's again after leaving it
    const manifest = document.querySelector<HTMLLinkElement>('link[rel="manifest"]');
    const siteManifest = manifest?.getAttribute('href');
    effect(() =>
      manifest?.setAttribute('href', `/m/${encodeURIComponent(this.token())}/manifest.webmanifest`),
    );
    destroyRef.onDestroy(() => {
      if (siteManifest) {
        manifest?.setAttribute('href', siteManifest);
      }
    });

    // Signed up before the human check passed: send once it has
    effect(() => {
      if (this.waitingForCheck() && this.humanCheck()?.token()) {
        untracked(() => this.signUp());
      }
    });
  }

  protected signUp(): void {
    const name = cleanText(this.name.value);
    const humanCheck = this.humanCheck();
    const token = humanCheck?.token();
    if (!name || this.name.hasError('letter')) {
      this.waitingForCheck.set(false);
      this.name.setValue(name);
      this.name.markAsTouched();
      return;
    }
    if (this.signups().some((signup) => sameName(signup.name, name))) {
      this.waitingForCheck.set(false);
      this.nameTaken.set(name);
      return;
    }
    if (this.busy()) {
      this.waitingForCheck.set(false);
      return;
    }
    if (this.organizer()) {
      this.add(name);
      return;
    }
    if (!token) {
      this.waitingForCheck.set(true);
      return;
    }
    this.run(
      this.apollo
        .mutate({
          mutation: SignUpForQuickListDocument,
          fetchPolicy: 'no-cache',
          variables: { input: { token: this.token(), name, humanCheck: token } },
        })
        .pipe(map((result) => result.data?.signUpForQuickList ?? null)),
      () => {
        this.name.reset();
        humanCheck?.reset();
      },
      () => humanCheck?.reset(),
    );
  }

  /** The organizer adds anybody: no anti-bot check, no per-browser limit; only the organizer removes the entry. */
  private add(name: string): void {
    this.run(
      this.apollo
        .mutate({
          mutation: AddToQuickListDocument,
          fetchPolicy: 'no-cache',
          variables: { token: this.token(), name },
        })
        .pipe(map((result) => result.data?.addToQuickList ?? null)),
      () => this.name.reset(),
    );
  }

  protected withdraw(signup: Signup): void {
    if (this.busy()) {
      return;
    }
    this.run(
      this.apollo
        .mutate({
          mutation: WithdrawFromQuickListDocument,
          fetchPolicy: 'no-cache',
          variables: { token: this.token(), signupId: signup.id },
        })
        .pipe(map((result) => result.data?.withdrawFromQuickList ?? null)),
    );
  }

  protected remove(signup: Signup): void {
    if (this.busy()) {
      return;
    }
    this.run(
      this.apollo
        .mutate({
          mutation: RemoveFromQuickListDocument,
          fetchPolicy: 'no-cache',
          variables: { token: this.token(), signupId: signup.id },
        })
        .pipe(map((result) => result.data?.removeFromQuickList ?? null)),
      () => this.confirmingRemoval.set(null),
    );
  }

  /** A change from the organizer panel or the teams editor. */
  protected updated(list: QuickListFieldsFragment): void {
    this.changes++;
    this.list.set(list);
    this.actionError.set(null);
  }

  /**
   * Fetches the list again in the background. What is typed (a name, the edit form, a team's name) stays: only the
   * shown list changes. Failures stay quiet — the page keeps what it shows and tries again later.
   */
  private refresh(): void {
    if (!this.list()) {
      return;
    }
    const seen = this.changes;
    this.apollo
      .query({
        query: QuickListDocument,
        variables: { token: this.token() },
        fetchPolicy: 'no-cache',
      })
      .subscribe({
        next: (result) => {
          const list = result.data?.quickList;
          if (list && seen === this.changes) {
            this.list.set(list);
          }
        },
        error: () => undefined,
      });
  }

  private signups(): readonly Signup[] {
    return this.list()?.match.signups ?? [];
  }

  private run(
    operation: Observable<QuickListFieldsFragment | null>,
    done?: () => void,
    failed?: () => void,
  ): void {
    this.busy.set(true);
    this.actionError.set(null);
    this.waitingForCheck.set(false);
    operation.subscribe({
      next: (list) => {
        this.busy.set(false);
        if (list) {
          this.changes++;
          this.list.set(list);
        }
        done?.();
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.actionError.set(error);
        failed?.();
        // A refusal mostly means the list changed meanwhile (the name taken, the sign-ups closed, the entry gone):
        // show it as it is now, not at the next refresh
        this.refresh();
      },
    });
  }
}
