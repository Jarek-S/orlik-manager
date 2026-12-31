import {
  afterNextRender,
  Component,
  ElementRef,
  inject,
  input,
  type OnInit,
  output,
  signal,
  viewChild,
} from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { map, type Observable } from 'rxjs';
import {
  AddPitchDocument,
  DeletePitchDocument,
  type PitchFieldsFragment,
  type PitchSurface,
  UpdatePitchDocument,
} from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import { AllowedText, cleanText, letterRequired } from '../../shared/user-text/user-text';

/** The API's limits (`PitchController.PitchInput`). */
const MAX_NAME = 60;
const MAX_ADDRESS = 120;

export const SURFACES: readonly PitchSurface[] = [
  'ARTIFICIAL_GRASS',
  'GRASS',
  'INDOOR',
  'SAND',
  'OTHER',
];

type Pitches = readonly PitchFieldsFragment[];

/**
 * For whoever runs the group: adds a pitch, or changes or deletes the given one. Every change gives all pitches of the
 * group back through {@link changed} and ends with {@link closed}.
 */
@Component({
  selector: 'app-pitch-form',
  imports: [TranslocoDirective, ReactiveFormsModule, HlmButton, AllowedText, ApiError],
  host: { class: 'block', '(keydown.escape)': 'closed.emit()' },
  template: `
    <form
      *transloco="let t; prefix: 'groups.pitches'"
      class="flex flex-col gap-3 rounded-md border border-white/15 bg-white/5 p-3"
      novalidate
      [attr.aria-label]="pitch() ? t('editName', { name: pitch()!.name }) : t('add')"
      [formGroup]="form"
      (ngSubmit)="save()"
    >
      <div class="flex flex-col gap-1">
        <label class="text-sm" [for]="id('name')">{{ t('name') }}</label>
        <input
          #name
          class="form-input"
          formControlName="name"
          appAllowedText="line"
          autocomplete="off"
          [id]="id('name')"
          [maxlength]="maxName"
          [placeholder]="t('namePlaceholder')"
          [attr.aria-invalid]="invalid('name')"
          [attr.aria-describedby]="id('name-error')"
        />
        <p class="text-sm text-destructive empty:hidden" [id]="id('name-error')" aria-live="polite">
          {{ invalid('name') ? t('nameRequired') : '' }}
        </p>
      </div>
      <div class="flex flex-col gap-1">
        <label class="text-sm" [for]="id('address')">{{ t('address') }}</label>
        <input
          class="form-input"
          formControlName="address"
          appAllowedText="line"
          autocomplete="off"
          [id]="id('address')"
          [maxlength]="maxAddress"
          [attr.aria-invalid]="invalid('address')"
          [attr.aria-describedby]="id('address-error')"
        />
        <p
          class="text-sm text-destructive empty:hidden"
          [id]="id('address-error')"
          aria-live="polite"
        >
          {{ invalid('address') ? t('addressLetter') : '' }}
        </p>
      </div>
      <div class="flex flex-col gap-1">
        <label class="text-sm" [for]="id('surface')">{{ t('surface') }}</label>
        <select class="form-input" formControlName="surface" [id]="id('surface')">
          @for (surface of surfaces; track surface) {
            <option class="bg-(--navy-950)" [value]="surface">
              {{ t('surfaces.' + surface) }}
            </option>
          }
        </select>
      </div>
      @if (error()) {
        <app-api-error [error]="error()" />
      }
      <div class="flex flex-wrap items-center gap-2">
        @if (confirming()) {
          <p class="w-full text-sm wrap-break-word">
            {{ t('deleteQuestion', { name: pitch()!.name }) }}
          </p>
          <button
            hlmBtn
            variant="destructive"
            size="sm"
            type="button"
            [disabled]="busy()"
            (click)="delete()"
          >
            {{ t('deleteConfirm') }}
          </button>
          <button hlmBtn variant="ghost" size="sm" type="button" (click)="confirming.set(false)">
            {{ t('deleteCancel') }}
          </button>
        } @else {
          <button hlmBtn size="sm" type="submit" [disabled]="busy()">
            {{ pitch() ? t('save') : t('submit') }}
          </button>
          <button hlmBtn variant="ghost" size="sm" type="button" (click)="closed.emit()">
            {{ t('cancel') }}
          </button>
          @if (pitch()) {
            <button
              hlmBtn
              variant="ghost"
              size="sm"
              type="button"
              class="ml-auto text-destructive"
              (click)="confirming.set(true)"
            >
              {{ t('delete') }}
            </button>
          }
        }
      </div>
    </form>
  `,
})
export class PitchForm implements OnInit {
  private readonly apollo = inject(Apollo);
  private readonly nameField = viewChild<ElementRef<HTMLInputElement>>('name');

  readonly groupId = input.required<string>();
  /** The pitch to change; without one the form adds a new pitch. */
  readonly pitch = input<PitchFieldsFragment | null>(null);
  readonly changed = output<Pitches>();
  readonly closed = output<void>();

  protected readonly maxName = MAX_NAME;
  protected readonly maxAddress = MAX_ADDRESS;
  protected readonly surfaces = SURFACES;
  protected readonly form = new FormGroup({
    name: new FormControl('', {
      nonNullable: true,
      validators: [
        Validators.required,
        Validators.pattern(/\S/),
        letterRequired,
        Validators.maxLength(MAX_NAME),
      ],
    }),
    address: new FormControl('', {
      nonNullable: true,
      validators: [letterRequired, Validators.maxLength(MAX_ADDRESS)],
    }),
    surface: new FormControl<PitchSurface>('ARTIFICIAL_GRASS', { nonNullable: true }),
  });
  protected readonly busy = signal(false);
  protected readonly error = signal<unknown>(null);
  protected readonly confirming = signal(false);

  constructor() {
    afterNextRender(() => this.nameField()?.nativeElement.focus());
  }

  ngOnInit(): void {
    const pitch = this.pitch();
    if (pitch) {
      this.form.setValue({
        name: pitch.name,
        address: pitch.address ?? '',
        surface: pitch.surface,
      });
    }
  }

  protected save(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.busy()) {
      return;
    }
    const { name, address, surface } = this.form.getRawValue();
    const values = { name: cleanText(name), address: cleanText(address) || null, surface };
    const pitch = this.pitch();
    const fetchPolicy = 'no-cache';
    this.run(
      pitch
        ? this.apollo
            .mutate({
              mutation: UpdatePitchDocument,
              fetchPolicy,
              variables: { pitchId: pitch.id, input: values },
            })
            .pipe(map((result) => result.data?.updatePitch))
        : this.apollo
            .mutate({
              mutation: AddPitchDocument,
              fetchPolicy,
              variables: { groupId: this.groupId(), input: values },
            })
            .pipe(map((result) => result.data?.addPitch)),
    );
  }

  protected delete(): void {
    this.run(
      this.apollo
        .mutate({
          mutation: DeletePitchDocument,
          fetchPolicy: 'no-cache',
          variables: { pitchId: this.pitch()!.id },
        })
        .pipe(map((result) => result.data?.deletePitch)),
    );
  }

  private run(change: Observable<Pitches | undefined>): void {
    this.busy.set(true);
    this.error.set(null);
    change.subscribe({
      next: (pitches) => {
        this.busy.set(false);
        if (pitches) {
          this.changed.emit(pitches);
          this.closed.emit();
        }
      },
      error: (error: unknown) => {
        this.busy.set(false);
        this.error.set(error);
      },
    });
  }

  protected id(field: string): string {
    return `pitch-${this.pitch()?.id ?? 'new'}-${field}`;
  }

  protected invalid(name: 'name' | 'address'): boolean {
    const control = this.form.controls[name];
    return control.touched && control.invalid;
  }
}
