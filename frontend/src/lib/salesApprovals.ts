/**
 * Paths for the maker-checker sale review endpoints.
 *
 * The controller spells them `/void-approve`, `/void-reject`,
 * `/refund-approve`, `/refund-reject`. Keeping the spelling in one place stops
 * dashboards from drifting to `/approve-void`, which has no mapping and fails
 * with a 404 while looking like a permission problem.
 */
export function approvalEndpoint(
  saleOrderId: number,
  type: 'void' | 'refund',
  verdict: 'approve' | 'reject',
): string {
  return `/sales/${saleOrderId}/${type}-${verdict}`;
}
