/** A request to open one test's details on its device page. */
export interface TestFocus {
  serial: string;
  className: string;
  methodName: string;
  /** Changes on every request, so clicking the same test again re-opens / re-scrolls it. */
  nonce: number;
}

export type OpenTest = (serial: string, className: string, methodName: string) => void;
