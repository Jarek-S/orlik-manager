import {
  afterNextRender,
  Component,
  computed,
  ElementRef,
  inject,
  input,
  type OnInit,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map, type Observable } from 'rxjs';
import {
  AddPlayerDocument,
  DetachPlayerAccountDocument,
  type GroupFieldsFragment,
  HandOverGroupDocument,
  RemovePlayerDocument,
  SetAdminDocument,
  UpdatePlayerDocument,
} from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { AllowedText, cleanText, letterRequired } from '../../shared/user-text/user-text';

/** The API's limits (`GroupController.PlayerInput`). */
const MAX_NAME = 40;
const MAX_NUMBER = 99;
/** As `GroupController.PlayerDetailsInput`; nobody is born in the future. */
const LIMITS = {
  birthYear: { min: 1900, max: new Date().getFullYear() },
  heightCm: { min: 100, max: 250 },
  weightKg: { min: 20, max: 250 },
};

/**
 * What is done to a player only after a question: `remove` takes them out of the group, `detach` only their account
 * (the profile stays on the list).
 */
type Action = 'remove' | 'detach' | 'grantAdmin' | 'revokeAdmin' | 'handOver';

export type GroupPlayer = GroupFieldsFragment['players'][number];

/**
 * For whoever runs the group: adds a player without an account, or changes ({@link player}) anybody's name and shirt
 * number, removes a player and detaches the account of somebody who joined by mistake. The owner also decides here who
 * is an admin and hands the group over. An ordinary player only changes their own profile. Birth year, height and
 * weight are optional; only the person decides whether the whole group sees them.
 * A repeated name or number is only pointed out. Every change gives the whole group back through {@link changed}.
 * After adding, the form is empty again and ready for the next player.
 */
@Component({
  selector: 'app-player-form',
  imports: [TranslocoDirective, ReactiveFormsModule, HlmButton, AllowedText, ApiError],
  host: { class: 'block', '(keydown.escape)': 'closed.emit()' },
  template: `
    <form
      *transloco="let t; prefix: 'groups.player'"
      class="flex flex-col gap-3 rounded-md border border-white/15 bg-white/5 p-3"
      novalidate
      [attr.aria-label]="player() ? t('editTitle', { name: player()!.displayName }) : t('add')"
      [formGroup]="form"
      (ngSubmit)="save()"
    >
      <div class="grid grid-cols-[1fr_5.5rem] gap-3">
        <div class="flex min-w-0 flex-col gap-1">
          <label class="text-sm" [for]="id('name')">{{ t('name') }}</label>
          <input
            #name
            class="form-input"
            formControlName="displayName"
            appAllowedText="name"
            autocomplete="off"
            [id]="id('name')"
            [maxlength]="maxName"
            [attr.aria-invalid]="invalid('displayName')"
            [attr.aria-describedby]="id('notes')"
          />
        </div>
        <div class="flex min-w-0 flex-col gap-1">
          <label class="text-sm" [for]="id('number')">{{ t('number') }}</label>
          <input
            class="form-input"
            type="number"
            inputmode="numeric"
            min="1"
            formControlName="shirtNumber"
            [id]="id('number')"
            [max]="maxNumber"
            [attr.aria-invalid]="invalid('shirtNumber')"
            [attr.aria-describedby]="id('notes')"
          />
        </div>
      </div>
      <div class="flex flex-col gap-1 text-sm empty:hidden" [id]="id('notes')" aria-live="polite">
        @if (invalid('displayName')) {
          <p class="text-destructive">{{ t('nameRequired') }}</p>
        }
        @if (invalid('shirtNumber')) {
          <p class="text-destructive">{{ t('numberRange', { max: maxNumber }) }}</p>
        }
        @if (sameName(); as name) {
          <p class="text-(--notice-gold)">{{ t('sameName', { name }) }}</p>
        }
        @if (sameNumber(); as other) {
          <p class="text-(--notice-gold)">
            {{ t('sameNumber', { number: other.shirtNumber, name: other.displayName }) }}
          </p>
        }
      </div>
      @if (player(); as player) {
        <div class="grid grid-cols-3 gap-3">
          <div class="flex min-w-0 flex-col justify-end gap-1">
            <label class="text-sm" [for]="id('birthYear')">{{ t('birthYear') }}</label>
            <input
              class="form-input"
              type="number"
              inputmode="numeric"
              formControlName="birthYear"
              [id]="id('birthYear')"
              [min]="limits.birthYear.min"
              [max]="limits.birthYear.max"
              [attr.aria-invalid]="invalid('birthYear')"
              [attr.aria-describedby]="id('details-notes')"
            />
          </div>
          <div class="flex min-w-0 flex-col justify-end gap-1">
            <label class="text-sm" [for]="id('heightCm')">{{ t('heightCm') }}</label>
            <input
              class="form-input"
              type="number"
              inputmode="numeric"
              formControlName="heightCm"
              [id]="id('heightCm')"
              [min]="limits.heightCm.min"
              [max]="limits.heightCm.max"
              [attr.aria-invalid]="invalid('heightCm')"
              [attr.aria-describedby]="id('details-notes')"
            />
          </div>
          <div class="flex min-w-0 flex-col justify-end gap-1">
            <label class="text-sm" [for]="id('weightKg')">{{ t('weightKg') }}</label>
            <input
              class="form-input"
              type="number"
              inputmode="numeric"
              formControlName="weightKg"
              [id]="id('weightKg')"
              [min]="limits.weightKg.min"
              [max]="limits.weightKg.max"
              [attr.aria-invalid]="invalid('weightKg')"
              [attr.aria-describedby]="id('details-notes')"
            />
          </div>
        </div>
        <div class="flex flex-col gap-1 text-sm" [id]="id('details-notes')" aria-live="polite">
          @if (invalid('birthYear')) {
            <p class="text-destructive">{{ t('birthYearRange', limits.birthYear) }}</p>
          }
          @if (invalid('heightCm')) {
            <p class="text-destructive">{{ t('heightCmRange', limits.heightCm) }}</p>
          }
          @if (invalid('weightKg')) {
            <p class="text-destructive">{{ t('weightKgRange', limits.weightKg) }}</p>
          }
          @if (!player.me) {
            <p class="text-muted-foreground">
              {{ t(player.details?.shared ? 'detailsSeenByGroup' : 'detailsHidden') }}
            </p>
          }
        </div>
        @if (player.me) {
          <fieldset class="flex flex-col gap-2 text-sm">
            <legend class="mb-1">{{ t('detailsWho') }}</legend>
            @for (shared of [false, true]; track shared) {
              <label class="flex items-start gap-2">
                <input
                  type="radio"
                  class="mt-0.5 size-4 shrink-0 accent-(--stadium-accent)"
                  formControlName="shared"
                  [value]="shared"
                />
                {{ t(shared ? 'detailsGroup' : 'detailsPrivate') }}
              </label>
            }
          </fieldset>
        }
      }
      @if (error()) {
        <app-api-error [error]="error()" />
      }
      <div class="flex flex-wrap items-center gap-2">
        @if (confirming(); as action) {
          <p class="w-full text-sm">
            {{
              t(
                action === 'remove' && player()!.hasAccount
                  ? 'removeAccountQuestion'
                  : action + 'Question',
                { name: player()!.displayName }
              )
            }}
          </p>
          <button
            hlmBtn
            [variant]="action === 'grantAdmin' ? 'default' : 'destructive'"
            size="sm"
            type="button"
            [disabled]="busy()"
            (click)="confirm(action)"
          >
            {{ t(action + 'Confirm') }}
          </button>
          <button hlmBtn variant="ghost" size="sm" type="button" (click)="confirming.set(null)">
            {{ t('removeCancel') }}
          </button>
        } @else {
          <button hlmBtn size="sm" type="submit" [disabled]="busy()">
            {{ player() ? t('save') : t('submit') }}
          </button>
          <button hlmBtn variant="ghost" size="sm" type="button" (click)="closed.emit()">
            {{ player() ? t('cancel') : t('close') }}
          </button>
          @if (mayTakeOut()) {
            <div
              class="ml-auto flex flex-wrap justify-end gap-2"
              [class]="roleActions().length ? 'w-full border-t border-white/15 pt-2' : ''"
            >
              @for (action of roleActions(); track action) {
                <button
                  hlmBtn
                  variant="ghost"
                  size="sm"
                  type="button"
                  (click)="confirming.set(action)"
                >
                  {{ t(action) }}
                </button>
              }
              @if (player()!.hasAccount) {
                <button
                  hlmBtn
                  variant="ghost"
                  size="sm"
                  type="button"
                  (click)="confirming.set('detach')"
                >
                  {{ t('detach') }}
                </button>
              }
              <button
                hlmBtn
                variant="ghost"
                size="sm"
                type="button"
                class="text-destructive"
                (click)="confirming.set('remove')"
              >
                {{ t('remove') }}
              </button>
            </div>
          }
        }
      </div>
    </form>
  `,
})
export class PlayerForm implements OnInit {
  private readonly apollo = inject(Apollo);
  private readonly nameField = viewChild<ElementRef<HTMLInputElement>>('name');

  readonly group = input.required<GroupFieldsFragment>();
  /** The player to change; without one the form adds a new player. */
  readonly player = input<GroupPlayer | null>(null);
  readonly changed = output<GroupFieldsFragment>();
  readonly closed = output<void>();

  protected readonly maxName = MAX_NAME;
  protected readonly maxNumber = MAX_NUMBER;
  protected readonly limits = LIMITS;
  protected readonly form = new FormGroup({
    displayName: new FormControl('', {
      nonNullable: true,
      validators: [
        Validators.required,
        Validators.pattern(/\S/),
        letterRequired,
        Validators.maxLength(MAX_NAME),
      ],
    }),
    shirtNumber: new FormControl<number | null>(null, [
      Validators.min(1),
      Validators.max(MAX_NUMBER),
      Validators.pattern(/^\d+$/),
    ]),
    birthYear: optionalNumber(LIMITS.birthYear),
    heightCm: optionalNumber(LIMITS.heightCm),
    weightKg: optionalNumber(LIMITS.weightKg),
    shared: new FormControl(false, { nonNullable: true }),
  });
  private readonly typed = toSignal(this.form.valueChanges, { initialValue: this.form.value });

  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  /** What to ask about before doing it. */
  protected readonly confirming = signal<Action | null>(null);
  /** The owner takes out admins and players, an admin only players (as `GroupAccess.requireTakeOut`). */
  protected readonly mayTakeOut = computed(() => {
    const role = this.player()?.role;
    const myRole = this.group().myRole;
    return (
      (role === 'PLAYER' && (myRole === 'OWNER' || myRole === 'ADMIN')) ||
      (role === 'ADMIN' && myRole === 'OWNER')
    );
  });

  /** The owner decides about roles of people with accounts and hands the group over only to an admin. */
  protected readonly roleActions = computed((): Action[] => {
    const player = this.player();
    if (this.group().myRole !== 'OWNER' || !player?.hasAccount || player.role === 'OWNER') {
      return [];
    }
    return player.role === 'ADMIN' ? ['handOver', 'revokeAdmin'] : ['grantAdmin'];
  });

  private readonly others = computed(() =>
    this.group().players.filter((other) => other.id !== this.player()?.id),
  );
  protected readonly sameName = computed(() => {
    const name = comparable(this.typed().displayName ?? '');
    return (
      name && this.others().find((other) => comparable(other.displayName) === name)?.displayName
    );
  });
  protected readonly sameNumber = computed(() => {
    const number = this.typed().shirtNumber;
    return number ? this.others().find((other) => other.shirtNumber === number) : undefined;
  });

  constructor() {
    afterNextRender(() => this.nameField()?.nativeElement.focus());
  }

  ngOnInit(): void {
    const player = this.player();
    if (player) {
      this.form.setValue({
        displayName: player.displayName,
        shirtNumber: player.shirtNumber ?? null,
        birthYear: player.details?.birthYear ?? null,
        heightCm: player.details?.heightCm ?? null,
        weightKg: player.details?.weightKg ?? null,
        shared: player.details?.shared ?? false,
      });
    }
  }

  protected save(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.busy()) {
      return;
    }
    const { displayName, shirtNumber, shared, ...details } = this.form.getRawValue();
    const values = { displayName: cleanText(displayName), shirtNumber };
    const player = this.player();
    if (player) {
      this.run(
        this.apollo
          .mutate({
            mutation: UpdatePlayerDocument,
            fetchPolicy: 'no-cache',
            variables: {
              playerId: player.id,
              input: { ...values, details },
              shareDetails: player.me ? shared : null,
            },
          })
          .pipe(map((result) => result.data?.updatePlayer)),
        () => this.closed.emit(),
      );
    } else {
      this.run(
        this.apollo
          .mutate({
            mutation: AddPlayerDocument,
            fetchPolicy: 'no-cache',
            variables: { groupId: this.group().id, input: values },
          })
          .pipe(map((result) => result.data?.addPlayer)),
        () => {
          this.form.reset();
          this.nameField()?.nativeElement.focus();
        },
      );
    }
  }

  protected confirm(action: Action): void {
    this.run(this.change(action, this.player()!.id), () => this.closed.emit());
  }

  private change(action: Action, playerId: string): Observable<GroupFieldsFragment | undefined> {
    const fetchPolicy = 'no-cache';
    const variables = { playerId };
    switch (action) {
      case 'remove':
        return this.apollo
          .mutate({ mutation: RemovePlayerDocument, fetchPolicy, variables })
          .pipe(map((result) => result.data?.removePlayer));
      case 'detach':
        return this.apollo
          .mutate({ mutation: DetachPlayerAccountDocument, fetchPolicy, variables })
          .pipe(map((result) => result.data?.detachPlayerAccount));
      case 'handOver':
        return this.apollo
          .mutate({ mutation: HandOverGroupDocument, fetchPolicy, variables })
          .pipe(map((result) => result.data?.handOverGroup));
      case 'grantAdmin':
      case 'revokeAdmin':
        return this.apollo
          .mutate({
            mutation: SetAdminDocument,
            fetchPolicy,
            variables: { playerId, admin: action === 'grantAdmin' },
          })
          .pipe(map((result) => result.data?.setAdmin));
    }
  }

  private run(change: Observable<GroupFieldsFragment | undefined>, done: () => void): void {
    this.busy.set(true);
    this.error.set(null);
    change.subscribe({
      next: (group) => {
        this.busy.set(false);
        if (group) {
          this.changed.emit(group);
          done();
        }
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(error);
      },
    });
  }

  protected id(field: string): string {
    return `player-${this.player()?.id ?? 'new'}-${field}`;
  }

  protected invalid(name: keyof typeof this.form.controls): boolean {
    const control = this.form.controls[name];
    return control.touched && control.invalid;
  }
}

function optionalNumber({ min, max }: { min: number; max: number }): FormControl<number | null> {
  return new FormControl<number | null>(null, [
    Validators.min(min),
    Validators.max(max),
    Validators.pattern(/^\d+$/),
  ]);
}

/** Names differing only in case or spaces are the same name to people. */
function comparable(name: string): string {
  return cleanText(name).toLocaleLowerCase();
}
