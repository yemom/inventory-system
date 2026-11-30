/**
 * Checkout URL validation: strict hostname matching, no substring tricks.
 */
import { isSafeChapaCheckoutUrl } from './chapaCheckoutUrl';

describe('isSafeChapaCheckoutUrl', () => {
  it('accepts official Chapa checkout URLs', () => {
    expect(isSafeChapaCheckoutUrl('https://checkout.chapa.co/checkout/payment/abc123')).toBe(true);
    expect(isSafeChapaCheckoutUrl('https://checkout.chapa.co/checkout/payment/abc123?x=1')).toBe(true);
    expect(isSafeChapaCheckoutUrl('https://checkout.chapa.co:443/checkout/payment/abc')).toBe(true);
    expect(isSafeChapaCheckoutUrl('https://CHECKOUT.CHAPA.CO/x')).toBe(true);
  });

  it('rejects HTTP and non-HTTPS schemes', () => {
    expect(isSafeChapaCheckoutUrl('http://checkout.chapa.co/checkout/payment/x')).toBe(false);
    expect(isSafeChapaCheckoutUrl('ftp://checkout.chapa.co/x')).toBe(false);
    expect(isSafeChapaCheckoutUrl('javascript://checkout.chapa.co/x')).toBe(false);
    expect(isSafeChapaCheckoutUrl('file:///etc/passwd')).toBe(false);
  });

  it('rejects malformed URLs', () => {
    expect(isSafeChapaCheckoutUrl('not a url')).toBe(false);
    expect(isSafeChapaCheckoutUrl('https://')).toBe(false);
    expect(isSafeChapaCheckoutUrl('')).toBe(false);
    expect(isSafeChapaCheckoutUrl(null as unknown as string)).toBe(false);
    expect(isSafeChapaCheckoutUrl(undefined)).toBe(false);
    expect(isSafeChapaCheckoutUrl('//checkout.chapa.co/x')).toBe(false); // scheme-relative
  });

  it('rejects invalid hosts and malicious subdomains (exact match only)', () => {
    expect(isSafeChapaCheckoutUrl('https://evil.example.com/checkout/payment/x')).toBe(false);
    expect(isSafeChapaCheckoutUrl('https://checkout.chapa.co.evil.com/x')).toBe(false); // suffix trick
    expect(isSafeChapaCheckoutUrl('https://evil-checkout.chapa.co/x')).toBe(false); // not exact host
    expect(isSafeChapaCheckoutUrl('https://checkout.chapa.co.attacker.io/x')).toBe(false);
    expect(isSafeChapaCheckoutUrl('https://evil.checkout.chapa.co/x')).toBe(false); // subdomain
    expect(isSafeChapaCheckoutUrl('https://xxcheckout.chapa.co/x')).toBe(false);
  });

  it('rejects user-info and unexpected ports', () => {
    expect(isSafeChapaCheckoutUrl('https://evil.com@checkout.chapa.co/x')).toBe(false);
    expect(isSafeChapaCheckoutUrl('https://checkout.chapa.co@evil.com/x')).toBe(false);
    expect(isSafeChapaCheckoutUrl('https://checkout.chapa.co:8080/x')).toBe(false);
    expect(isSafeChapaCheckoutUrl('https://checkout.chapa.co:80/x')).toBe(false);
    expect(isSafeChapaCheckoutUrl('https://checkout.chapa.co:444/x')).toBe(false);
  });

  it('accepts default port 443 explicitly', () => {
    expect(isSafeChapaCheckoutUrl('https://checkout.chapa.co:443/x')).toBe(true);
  });
});
