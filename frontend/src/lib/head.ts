/**
 * Page title helper. Used by client-rendered dashboard pages so each route
 * has a descriptive `<title>` for accessibility, SEO, and browser tabs.
 */
export function updateHead(title: string): void {
  if (typeof document === 'undefined') return;
  document.title = title;
}
