/** A touch screen: a phone or a tablet, which shares links instead of showing QR codes. */
export function touchScreen(window: Window | null): boolean {
  return !!window?.matchMedia?.('(pointer: coarse)').matches;
}

/** An Android browser: it opens an app given by an intent address. */
export function android(window: Window | null): boolean {
  return !!window && /Android/i.test(window.navigator.userAgent);
}
