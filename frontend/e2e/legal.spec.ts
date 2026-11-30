import { expect, test } from '@playwright/test';

test('the footer leads to the privacy policy and the terms', async ({ page }) => {
  await page.goto('/');
  await page.getByRole('link', { name: 'Polityka prywatności' }).click();
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Polityka prywatności');
  await expect(page.getByRole('link', { name: 'jarek@orlik.net.pl' }).first()).toBeVisible();

  await page.getByRole('link', { name: 'Regulamin' }).click();
  await expect(page.getByRole('heading', { level: 1 })).toHaveText(
    'Regulamin serwisu Orlik Manager',
  );
});
