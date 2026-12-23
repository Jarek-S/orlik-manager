import { expect, type Page } from '@playwright/test';

/** A dev user from docker/keycloak/import/orlik-users-0.json (imported on dev only). */
export const anna = { email: 'anna@example.com', password: 'anna-orlik-dev' };
export const jan = { email: 'jan@example.com', password: 'jan-orlik-dev' };

export async function signIn(page: Page, user: typeof anna): Promise<void> {
  await page.goto('/');
  await page.getByTestId('auth').click();
  await expect(page).toHaveURL(/localhost:8080\/realms\/orlik\//);
  await page.locator('#username').fill(user.email);
  await page.locator('#password').fill(user.password);
  await page.locator('#kc-login').click();
  await expect(page).toHaveURL('http://localhost:4200/');
}
