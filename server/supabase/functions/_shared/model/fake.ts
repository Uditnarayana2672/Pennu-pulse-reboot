// A scripted provider for tests (S7-C3): each call plays the next script, or throws its error. It keeps every request
// so a test can check the prompt, the tools and the size limit the relay asked for.

import type { ModelEvent, ModelProvider, ModelRequest } from "./provider.ts";

export type Script = ModelEvent[] | Error;

export class FakeProvider implements ModelProvider {
  readonly id = "fake";
  readonly requests: ModelRequest[] = [];
  private readonly scripts: Script[];

  constructor(...scripts: Script[]) {
    this.scripts = scripts;
  }

  async *call(req: ModelRequest): AsyncIterable<ModelEvent> {
    this.requests.push(req);
    const script = this.scripts.shift() ?? [{ type: "text", text: "ok" }];
    if (script instanceof Error) throw script;
    for (const e of script) {
      await Promise.resolve();
      yield e;
    }
  }
}

/** Shorthands for scripts. */
export const text = (...parts: string[]): ModelEvent[] => parts.map((t) => ({ type: "text", text: t }));
export const call = (name: string, args: unknown): ModelEvent => ({
  type: "tool_call",
  name,
  arguments: typeof args === "string" ? args : JSON.stringify(args),
});
export const usage = (inputTokens: number, outputTokens: number): ModelEvent => ({ type: "usage", inputTokens, outputTokens });
