// The model relay. Step 6 ships a STUB (PP-D87, S6-C10): a canned streamed reply and no model
// provider key. Step 7 replaces stubRelay with a real call; the handler does not change.

export interface RelayRequest {
  purpose: string;
  body: Record<string, unknown>;
}

export interface RelayResult {
  /** Reply text in order, as the placeholder text the model produced (PP-D91). */
  chunks: AsyncIterable<string>;
  /**
   * "simple_read" when the model decided the question is a plain read: not counted (PP-Q45).
   * Decided by the relay, never by the phone, so the phone cannot opt out of counting.
   */
  kind: () => "normal" | "simple_read";
}

export type Relay = (req: RelayRequest) => RelayResult;

const CANNED = ["Penny's cloud answers are ", "not switched on yet. ", "This is a test reply."];

export const stubRelay: Relay = () => ({
  chunks: (async function* () {
    for (const c of CANNED) yield c;
  })(),
  kind: () => "normal",
});
