import { extractErrorMessage } from '@/lib/api/response';

interface QueryError {
  resource: string;
  failed: boolean;
  error: unknown;
}

interface QueryErrorNoticeProps {
  errors: QueryError[];
}

export default function QueryErrorNotice({ errors }: QueryErrorNoticeProps) {
  const failedQueries = errors.filter(query => query.failed);
  if (failedQueries.length === 0) return null;

  return (
    <div role="alert" className="rounded-lg border border-red-200 bg-red-50 p-3 text-sm text-red-800">
      <p className="font-medium">Some data could not be loaded.</p>
      <ul className="mt-1 list-inside list-disc">
        {failedQueries.map(query => (
          <li key={query.resource}>
            {query.resource}: {extractErrorMessage(query.error)}
          </li>
        ))}
      </ul>
    </div>
  );
}
