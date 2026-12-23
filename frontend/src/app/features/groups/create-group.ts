import { Component, inject, signal } from '@angular/core';
import { FormControl, FormGroup, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { TranslocoDirective } from '@jsverse/transloco';
import { HlmButton } from '@spartan-ng/helm/button';
import { Apollo } from 'apollo-angular';
import { Session } from '../../core/auth/session';
import { CreateGroupDocument } from '../../core/graphql/generated';
import { ApiError } from '../../shared/api-error/api-error';
import {
  AllowedText,
  allowedText,
  cleanText,
  letterRequired,
} from '../../shared/user-text/user-text';

const MAX_NAME = 60;
const MAX_OWNER_NAME = 40;

/** Not empty, not only spaces, and with a letter in it. */
function nameValidators(maxLength: number) {
  return [
    Validators.required,
    Validators.pattern(/\S/),
    letterRequired,
    Validators.maxLength(maxLength),
  ];
}

/** A new group; whoever creates it is its owner, under the name given here (a profile exists only in a group). */
@Component({
  selector: 'app-create-group',
  imports: [TranslocoDirective, ReactiveFormsModule, HlmButton, AllowedText, ApiError],
  templateUrl: './create-group.html',
})
export class CreateGroup {
  private readonly apollo = inject(Apollo);
  private readonly router = inject(Router);

  protected readonly form = new FormGroup({
    name: new FormControl('', { nonNullable: true, validators: nameValidators(MAX_NAME) }),
    ownerName: new FormControl(suggestedName(inject(Session).firstName()), {
      nonNullable: true,
      validators: nameValidators(MAX_OWNER_NAME),
    }),
  });
  protected readonly maxName = MAX_NAME;
  protected readonly maxOwnerName = MAX_OWNER_NAME;

  protected readonly saving = signal(false);
  protected readonly error = signal<unknown>(null);

  protected submit(): void {
    this.form.markAllAsTouched();
    if (this.form.invalid || this.saving()) {
      return;
    }
    const { name, ownerName } = this.form.getRawValue();
    this.saving.set(true);
    this.error.set(null);
    this.apollo
      .mutate({
        mutation: CreateGroupDocument,
        fetchPolicy: 'no-cache',
        variables: { input: { name: cleanText(name), ownerName: cleanText(ownerName) } },
      })
      .subscribe({
        next: (result) => {
          this.saving.set(false);
          const id = result.data?.createGroup.id;
          if (id) {
            // Back from the group goes to where the form was opened, not to the sent form
            void this.router.navigate(['/groups', id], { replaceUrl: true });
          }
        },
        error: (error: unknown) => {
          this.saving.set(false);
          this.error.set(error);
        },
      });
  }

  protected invalid(control: FormControl<string>): boolean {
    return control.touched && control.invalid;
  }
}

/** The first name from the account, as far as it may be typed in the field. */
function suggestedName(firstName: string | null): string {
  return cleanText(allowedText('name', firstName ?? '').slice(0, MAX_OWNER_NAME));
}
