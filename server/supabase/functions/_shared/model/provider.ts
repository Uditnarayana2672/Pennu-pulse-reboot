// The model provider port (S7-C3, PP-D106). The relay only knows this; the first real adapter is Claude Haiku through
// the IBM ICA gateway (ica_haiku.ts), used for testing only and swapped before launch by changing the adapter and a
// secret, with no app update. Tests use fake.ts. Request and reply text never reach a log.

export interface ModelMessage {
  role: "user" | "assistant";
  content: string;
}

/** A function the model may call. [parameters] is a JSON schema; every argument is an id or a word span (LLD 21 §5.4). */
export interface ModelTool {
  name: string;
  description: string;
  parameters: Record<string, unknown>;
}

export interface ModelRequest {
  system: string;
  messages: ModelMessage[];
  tools?: ModelTool[];
  /** True to receive text as it is written; tool-call answers are read whole. */
  stream: boolean;
  maxTokens: number;
}

export type ModelEvent =
  | { type: "text"; text: string }
  /** [arguments] is the raw JSON text the model wrote, passed on unparsed: the phone validates it. */
  | { type: "tool_call"; name: string; arguments: string }
  | { type: "usage"; inputTokens: number; outputTokens: number };

export interface ModelProvider {
  /** Names the adapter and model, for the trace and the question log; never a secret. */
  readonly id: string;
  call(req: ModelRequest, signal?: AbortSignal): AsyncIterable<ModelEvent>;
}

/** The provider did not answer in time. Not counted (the handler counts only finished answers). */
export class ModelTimeout extends Error {
  override name = "ModelTimeout";
}

/** The provider refused or failed. [status] is the HTTP status; the reply body is never kept. */
export class ModelFailed extends Error {
  override name = "ModelFailed";
  constructor(readonly status: number) {
    super(`model call failed: ${status}`);
  }
}
