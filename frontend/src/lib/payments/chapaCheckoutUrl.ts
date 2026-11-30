/**
 * Strict frontend validation of a Chapa checkout URL before redirecting.
 * Defense in depth; backend already validates. Exact hostname match; https
 * only; no user-info; no unexpected ports; no malformed URLs; no substrings.
 */

export const CHAPA_CHECKOUT_TRUSTED_HOSTS = ['checkout.chapa.co', 'chapa.co', 'www.chapa.co'];

export function isSafeChapaCheckoutUrl(url: string | null | undefined): boolean {
  if (typeof url !== 'string' || url.trim() === '') return false;
  // reject control/space sneaking
  for (let i = 0; i < url.length; i++) {
    const c = url.charCodeAt(i);
    if (c <= 0x20 || c === 0x7f) return false;
  }
  let u: URL;
  try {
    u = new URL(url);
  } catch {
    return false;
  }
  if (u.protocol !== 'https:') return false;
  if (u.username || u.password) return false; // user-info
  if (u.port && u.port !== '443') return false; // unexpected ports
  const host = u.hostname.toLowerCase();
  return CHAPA_CHECKOUT_TRUSTED_HOSTS.includes(host);
}
