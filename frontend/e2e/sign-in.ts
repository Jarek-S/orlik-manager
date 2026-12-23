import { expect, type Page } from '@playwright/test';

/** A dev user from docker/keycloak/import/orlik-users-0.json (imported on dev only). */
export const anna = { username: 'anna', password: 'anna-orlik-dev', email: 'anna@example.com' };

export async function signIn(page: Page, user: typeof anna): Promise<void> {
  await page.goto('/');
  await page.getByTestId('auth').click();
  await expect(page).toHaveURL(/localhost:8080\/realms\/orlik\//);
  await page.locator('#username').fill(user.username);
  await page.locator('#password').fill(user.password);
  await page.locator('#kc-login').click();
  await expect(page).toHaveURL('http://localhost:4200/');
}
