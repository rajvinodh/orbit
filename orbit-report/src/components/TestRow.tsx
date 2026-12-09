import { useEffect, useRef, useState } from "react";
import type { TestResult } from "../types/report";
import { StatusBadge } from "./StatusBadge";
import { ScreenshotCarousel } from "./ScreenshotCarousel";
import { LogcatViewer } from "./LogcatViewer";
import { RetryBadge } from "./RetryBadge";

function fmtMs(ms: number) {
  return ms >= 1000 ? `${(ms / 1000).toFixed(1)}s` : `${ms}ms`;
}

interface Props {
  test: TestResult;
  /** Set when this row was navigated to; each new value expands, scrolls to and highlights it. */
  focusNonce?: number;
}

export function TestRow({ test, focusNonce }: Props) {
  const [open, setOpen] = useState(false);
  const [openedForNonce, setOpenedForNonce] = useState<number | undefined>(undefined);
  const [fadedNonce, setFadedNonce] = useState<number | undefined>(undefined);
  const rowRef = useRef<HTMLTableRowElement>(null);

  // New navigation request → expand (adjusting state during render, not in an effect)
  if (focusNonce !== undefined && focusNonce !== openedForNonce) {
    setOpenedForNonce(focusNonce);
    setOpen(true);
  }
  const highlight = focusNonce !== undefined && focusNonce !== fadedNonce;

  useEffect(() => {
    if (focusNonce === undefined) return;
    rowRef.current?.scrollIntoView({ behavior: "smooth", block: "center" });
    const timer = setTimeout(() => setFadedNonce(focusNonce), 2000);
    return () => clearTimeout(timer);
  }, [focusNonce]);

  return (
    <>
      <tr
        ref={rowRef}
        className={`border-b border-gray-800 cursor-pointer hover:bg-gray-900 transition-colors ${
          highlight ? "bg-blue-950/60 outline outline-1 outline-blue-500/60" : ""
        }`}
        onClick={() => setOpen((o) => !o)}
      >
        <td className="py-2 px-3">
          <div className="flex flex-wrap items-center gap-1">
            <StatusBadge status={test.status} />
            <RetryBadge attempts={test.attempts} flaky={test.flaky} />
          </div>
        </td>
        <td className="py-2 px-3 text-gray-300">
          <span className="text-gray-500">{test.className}.</span>
          {test.methodName}
          {test.ignoredReason && (
            <div className="text-xs text-gray-600 mt-0.5">{test.ignoredReason}</div>
          )}
        </td>
        <td className="py-2 px-3 text-gray-400 text-right">{fmtMs(test.durationMs)}</td>
        <td className="py-2 px-3 text-gray-600 text-xs">
          {test.externalId ?? ""}
        </td>
        <td className="py-2 px-3 text-gray-600 text-center select-none">
          {open ? "▲" : "▼"}
        </td>
      </tr>

      {open && (
        <tr className="border-b border-gray-800 bg-gray-900">
          <td colSpan={5} className="px-4 py-3">
            {test.exception && (
              <div className="mb-2">
                <div className="text-xs text-gray-400 mb-1">Exception</div>
                <pre className="bg-gray-950 rounded p-2 text-xs text-red-300 overflow-x-auto max-h-48 overflow-y-auto whitespace-pre-wrap">
                  {test.exception}
                </pre>
              </div>
            )}

            {test.previousAttempts && test.previousAttempts.length > 0 && (
              <div className="mb-2">
                <div className="text-xs text-gray-400 mb-1">
                  Previous attempts ({test.previousAttempts.length})
                </div>
                <ol className="space-y-1">
                  {test.previousAttempts.map((a, i) => (
                    <li key={i} className="text-xs">
                      <div className="flex items-center gap-2 text-gray-500">
                        <span>Attempt {i + 1}</span>
                        <StatusBadge status={a.status} />
                        <span>{fmtMs(a.durationMs)}</span>
                      </div>
                      {a.exception && (
                        <pre className="mt-1 bg-gray-950 rounded p-2 text-red-300/80 overflow-x-auto max-h-32 overflow-y-auto whitespace-pre-wrap">
                          {a.exception}
                        </pre>
                      )}
                    </li>
                  ))}
                </ol>
              </div>
            )}

            <ScreenshotCarousel paths={test.screenshots} />

            {test.video && (
              <div className="mt-2">
                <div className="text-xs text-gray-400 mb-1">Video</div>
                <video
                  src={test.video}
                  controls
                  className="max-h-72 rounded border border-gray-700"
                />
              </div>
            )}

            {test.files?.length > 0 && (
              <div className="mt-2">
                <div className="text-xs text-gray-400 mb-1">Files</div>
                <ul className="flex flex-col gap-1">
                  {test.files.map((f) => (
                    <li key={f}>
                      <a
                        href={f}
                        download
                        className="text-xs text-blue-400 hover:text-blue-300 break-all"
                      >
                        {f.split("/").pop()}
                      </a>
                    </li>
                  ))}
                </ul>
              </div>
            )}

            {test.logcat.length > 0 && (
              <LogcatViewer lines={test.logcat} title="Logcat" />
            )}

            {test.crashLog.length > 0 && (
              <LogcatViewer lines={test.crashLog} title="Crash log" />
            )}
          </td>
        </tr>
      )}
    </>
  );
}
