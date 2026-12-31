import { expect, type Page } from '@playwright/test';

/** Picks the day a week from now in the field with the id `field`, in the date picker's calendar (moving to the next month when needed). */
export async function pickDayInAWeek(page: Page, field: string): Promise<void> {
  const day = new Date(Date.now() + 7 * 24 * 3600 * 1000);
  await page.locator(`#${field}`).click();
  if (day.getMonth() !== new Date().getMonth()) {
    await page.getByRole('button', { name: 'Następny miesiąc' }).click();
  }
  await page
    .locator('button[role="gridcell"]:not([data-outside="true"])')
    .getByText(String(day.getDate()), { exact: true })
    .click();
  await expect(page.locator(`#${field}`)).not.toContainText('Wybierz dzień');
}
