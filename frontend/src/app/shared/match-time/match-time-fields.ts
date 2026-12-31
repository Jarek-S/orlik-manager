import { Component, computed, inject, input } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { type FormControl, ReactiveFormsModule } from '@angular/forms';
import { TranslocoDirective, TranslocoService } from '@jsverse/transloco';
import { HlmDatePickerImports } from '@spartan-ng/helm/date-picker';
import { HlmSelectImports } from '@spartan-ng/helm/select';
import { useCalendarLanguage } from '../../core/i18n/calendar-i18n';
import { dayOf, formatDay, KICK_OFF_TIMES, todayInPoland } from './match-date';

/** The day and hour of a match (Polish time) in the parent's form. */
@Component({
  selector: 'app-match-time-fields',
  imports: [TranslocoDirective, ReactiveFormsModule, HlmDatePickerImports, HlmSelectImports],
  host: { class: 'contents' },
  template: `
    <ng-container *transloco="let t; prefix: 'quickList'">
      <div class="grid grid-cols-1 gap-4 sm:grid-cols-[3fr_2fr]">
        <div class="flex flex-col gap-1">
          <label [for]="id('date')">{{ t('create.date') }}</label>
          <hlm-date-picker
            [formControl]="date()"
            autoCloseOnSelect
            align="start"
            [minDate]="firstDay"
            [maxDate]="lastDay"
            [formatDate]="formatDay()"
          >
            <hlm-date-picker-trigger
              [buttonId]="id('date')"
              [class]="fieldClass"
              [forceInvalid]="invalid(date())"
            >
              {{ t('create.pickDate') }}
            </hlm-date-picker-trigger>
          </hlm-date-picker>
          @if (invalid(date())) {
            <span class="text-sm text-destructive">{{ t('form.required') }}</span>
          }
        </div>
        <div class="flex flex-col gap-1">
          <label [for]="id('time')">{{ t('create.time') }}</label>
          <hlm-select [formControl]="time()">
            <hlm-select-trigger
              [buttonId]="id('time')"
              [class]="fieldClass + ' data-[size=default]:h-auto'"
              [forceInvalid]="invalid(time())"
            >
              <hlm-select-value />
            </hlm-select-trigger>
            <hlm-select-content *hlmSelectPortal class="max-h-72">
              <hlm-select-group>
                @for (time of times; track time) {
                  <hlm-select-item [value]="time">{{ time }}</hlm-select-item>
                }
              </hlm-select-group>
            </hlm-select-content>
          </hlm-select>
          @if (invalid(time())) {
            <span class="text-sm text-destructive">{{ t('form.required') }}</span>
          }
        </div>
      </div>
    </ng-container>
  `,
})
export class MatchTimeFields {
  private readonly lang = toSignal(inject(TranslocoService).langChanges$, { initialValue: 'pl' });

  readonly date = input.required<FormControl<Date | null>>();
  readonly time = input.required<FormControl<string>>();
  readonly idPrefix = input.required<string>();

  /** Days before today (Polish time) and more than a year ahead cannot be picked — the backend refuses them. */
  protected readonly firstDay = dayOf(todayInPoland());
  protected readonly lastDay = new Date(
    this.firstDay.getFullYear() + 1,
    this.firstDay.getMonth(),
    this.firstDay.getDate(),
  );
  protected readonly times = KICK_OFF_TIMES;
  protected readonly formatDay = computed(() => {
    const lang = this.lang();
    return (day: Date) => formatDay(day, lang);
  });
  protected readonly fieldClass =
    'h-auto w-full rounded-md border-input bg-(--navy-950)/60 px-3 py-2 text-base font-normal dark:bg-(--navy-950)/60 dark:hover:bg-(--navy-950)/80';

  constructor() {
    useCalendarLanguage();
  }

  protected id(field: string): string {
    return `${this.idPrefix()}-${field}`;
  }

  protected invalid(control: FormControl): boolean {
    return control.invalid && control.touched;
  }
}
