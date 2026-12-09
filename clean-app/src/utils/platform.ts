/**
 * Keyboard shortcut labels for the visitor's platform: ⌘ on Mac, iPhone and iPad,
 * Ctrl everywhere else (Windows, Linux, Android, ChromeOS).
 */
interface NavigatorWithUAData extends Navigator {
  userAgentData?: { platform?: string };
}

export function isApplePlatform(): boolean {
  if (typeof navigator === 'undefined') return false;
  const nav = navigator as NavigatorWithUAData;
  const platform = nav.userAgentData?.platform || nav.platform || '';
  if (/mac|iphone|ipad|ipod|ios/i.test(platform)) return true;
  return /Macintosh|iPhone|iPad|iPod/.test(nav.userAgent || '');
}

const APPLE = isApplePlatform();

/** Label for the main shortcut modifier key: "⌘" or "Ctrl". */
export const MOD_KEY = APPLE ? '⌘' : 'Ctrl';

/** Rewrites "⌘K"-style text for the current platform ("Ctrl+K" off Apple devices). */
export function platformShortcutText(text: string): string {
  if (APPLE || text.indexOf('⌘') === -1) return text;
  return text.replace(/⌘\s*/g, 'Ctrl+');
}
