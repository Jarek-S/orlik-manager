import { Component, computed, inject, input } from '@angular/core';
import { TranslocoService } from '@jsverse/transloco';
import { toSignal } from '@angular/core/rxjs-interop';
import { apiErrorCode } from '../../core/graphql/api-error';

/**
 * Why an API call failed, in the user's language: the translation of the error code (`errors.<code>`), or a
 * general message for a code the translations do not know yet.
 */
@Component({
  selector: 'app-api-error',
  template: `<p role="alert" class="text-destructive">{{ message() }}</p>`,
})
export class ApiError {
  private readonly transloco = inject(TranslocoService);
  private readonly lang = toSignal(this.transloco.langChanges$);

  /** The error from an Apollo operation (e.g. a resource's `error()`). */
  readonly error = input.required<unknown>();

  protected readonly message = computed(() => {
    this.lang();
    const { code, parameters } = apiErrorCode(this.error());
    const key = `errors.${code}`;
    const message = this.transloco.translate(key, parameters);
    return message === key ? this.transloco.translate('errors.UNKNOWN') : message;
  });
}
