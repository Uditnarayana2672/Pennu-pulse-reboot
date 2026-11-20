// Publishes the signed config by committing it to the site repo (GitHub Pages serves it at
// config/v1/<channel>.json on the config host). A fine-grained token with contents:write on that one
// repo is the only credential, held in a function secret.

import { b64, fromB64, fromUtf8, utf8 } from "./bytes.ts";
import { AppError } from "./errors.ts";
import type { Channel } from "./config_build.ts";

export interface SiteFile {
  sha: string;
  configVersion: number | null;
}

export interface SitePublisher {
  /** What is published now, or null if the file does not exist yet. */
  current(channel: Channel): Promise<SiteFile | null>;
  put(channel: Channel, content: string, previousSha: string | null, message: string): Promise<{ commit: string }>;
}

export function githubSite(opts: { token: string; repo: string; branch: string; fetchFn?: typeof fetch }): SitePublisher {
  const fetchFn = opts.fetchFn ?? fetch;
  const url = (c: Channel) => `https://api.github.com/repos/${opts.repo}/contents/config/v1/${c}.json`;
  const headers = {
    authorization: `Bearer ${opts.token}`,
    accept: "application/vnd.github+json",
    "x-github-api-version": "2022-11-28",
    "user-agent": "penny-pulse-config-publisher",
  };
  const fail = async (res: Response, what: string): Promise<never> => {
    await res.body?.cancel();
    console.error("github failed:", what, res.status);
    throw new AppError("Internal", "Could not publish the config file.");
  };

  return {
    async current(channel) {
      const res = await fetchFn(`${url(channel)}?ref=${encodeURIComponent(opts.branch)}`, { headers });
      if (res.status === 404) {
        await res.body?.cancel();
        return null;
      }
      if (!res.ok) return fail(res, "get");
      const body = await res.json() as { sha: string; content?: string };
      let configVersion: number | null = null;
      try {
        const envelope = JSON.parse(fromUtf8(fromB64((body.content ?? "").replace(/\s+/g, "")))) as { payload: string };
        configVersion = (JSON.parse(fromUtf8(fromB64(envelope.payload))) as { meta: { configVersion: number } }).meta.configVersion;
      } catch {
        // an unreadable file still has a sha to replace; the version floor then comes from elsewhere
      }
      return { sha: body.sha, configVersion };
    },

    async put(channel, content, previousSha, message) {
      const res = await fetchFn(url(channel), {
        method: "PUT",
        headers: { ...headers, "content-type": "application/json" },
        body: JSON.stringify({ message, content: b64(utf8(content)), branch: opts.branch, ...(previousSha ? { sha: previousSha } : {}) }),
      });
      if (!res.ok) return fail(res, "put");
      const body = await res.json() as { commit?: { sha?: string } };
      return { commit: body.commit?.sha ?? "" };
    },
  };
}
