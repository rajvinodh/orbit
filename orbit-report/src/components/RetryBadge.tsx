/** Marks a test that needed retries: "FLAKY" if it passed in the end, else "N attempts". */
export function RetryBadge({ attempts, flaky }: { attempts?: number; flaky?: boolean }) {
  if (!attempts || attempts <= 1) return null;
  return flaky ? (
    <span
      title={`Failed, then passed on attempt ${attempts}`}
      className="px-1.5 py-0.5 rounded text-[10px] font-semibold bg-purple-900 text-purple-300"
    >
      FLAKY
    </span>
  ) : (
    <span
      title={`Failed on all ${attempts} attempts`}
      className="px-1.5 py-0.5 rounded text-[10px] font-semibold bg-gray-800 text-gray-400"
    >
      {attempts} attempts
    </span>
  );
}
