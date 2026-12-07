import { render, screen } from '@testing-library/react';
import QueryErrorNotice from '@/components/ui/QueryErrorNotice';

describe('QueryErrorNotice', () => {
  it('does not render when every query succeeds', () => {
    const { container } = render(
      <QueryErrorNotice errors={[
        { resource: 'Products', failed: false, error: undefined },
      ]} />,
    );

    expect(container).toBeEmptyDOMElement();
  });

  it('identifies failed resources and displays their errors', () => {
    render(
      <QueryErrorNotice errors={[
        { resource: 'Products', failed: true, error: new Error('Network unavailable') },
        { resource: 'Orders', failed: false, error: undefined },
      ]} />,
    );

    expect(screen.getByRole('alert')).toHaveTextContent('Products: Network unavailable');
    expect(screen.queryByText(/Orders:/)).not.toBeInTheDocument();
  });
});
