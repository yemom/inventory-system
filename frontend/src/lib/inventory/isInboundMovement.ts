/**
 * True when an inventory movement increases available stock. Older backend
 * rows may omit direction, so use the signed quantity as a fallback.
 */
export function isInboundMovement(direction: string, quantity: number): boolean {
  const normalizedDirection = direction.trim().toLowerCase();
  if (normalizedDirection === 'in') return true;
  if (normalizedDirection === 'out') return false;
  return Number.isFinite(quantity) && quantity > 0;
}
