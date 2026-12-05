/**
 * Commander Helper AI proxy, as a Cloudflare Worker.
 *
 *   GET  /health  -> {"status":"ok","model":"...","models":{...},"version":4,"features":["lookup"]}
 *   POST /ask     -> body {
 *                      "question": "...",            required
 *                      "board": "...",               the game snapshot
 *                      "length": "short|normal|detailed",   optional, default normal
 *                      "speed": "fast|balanced|best",       optional, default MODEL
 *                      "history": [{"question","answer"}],  optional follow-up context (last 4 used)
 *                      "stream": true,                      optional
 *                      "lookup": true                       optional: find cards the question names that aren't
 *                                                           on the board (Scryfall) and give Claude their text
 *                    }
 *                    stream false: {"answer":"...","truncated":false,"model":"...","looked_up":["..."]}
 *                    stream true:  a "lookup" event first (when lookup is on), then Claude's server-sent
 *                                  events passed through unchanged (the app reads them)
 *   POST /read    -> body {"system":"...","input":"...","speed":"fast|balanced|best"}
 *                    The rules check: the app sends its instructions and the card lines it couldn't read,
 *                    and gets back {"text":"...","truncated":false,"model":"..."} (JSON text for the app to parse).
 * Every request must send the shared token in the X-Proxy-Token header.
 * Older app versions that send only question and board still get {"answer":"..."}.
 *
 * Secrets (Worker > Settings > Variables and Secrets, type "Secret"):
 *   ANTHROPIC_API_KEY  your Claude API key
 *   PROXY_TOKEN        a long random string; the same value goes in the app's Settings
 * Optional plain-text variables:
 *   MODEL              default model, claude-sonnet-5-5
 *   MODEL_FAST         defaults to claude-haiku-5-5
 *   MODEL_BALANCED     defaults to claude-sonnet-5-5
 *   MODEL_BEST         defaults to claude-opus-5-5
 *   MAX_TOKENS         upper limit on any answer (thinking plus text), default 16000
 */

const DEFAULT_MODEL = "claude-sonnet-5-5";
const MODELS = { fast: "claude-haiku-5-5", balanced: "claude-sonnet-5-5", best: "claude-opus-5-5" };
// Newer models think before answering by default, and thinking counts against max_tokens,
// so the budgets leave room for it. Short answers skip the up-front thinking for speed.
const LENGTH_TOKENS = { short: 2000, normal: 8000, detailed: 16000, guide: 16000 };
const LENGTH_THINKING = {
  short: { thinking: { type: "between_tools" }, output_config: { effort: "low" } },
  normal: { thinking: { type: "adaptive" }, output_config: { effort: "medium" } },
  detailed: { thinking: { type: "adaptive" }, output_config: { effort: "high" } },
  // A whole-deck guide: no up-front thinking, or it can spend the entire budget thinking about 100 cards.
  guide: { thinking: { type: "between_tools" }, output_config: { effort: "medium" } },
};
const NO_THINKING = { thinking: { type: "between_tools" }, output_config: { effort: "medium" } };
const LOOKUP_MAX_CARDS = 6;
const SCRYFALL_HEADERS = { "User-Agent": "CommanderHelperProxy/4.0", Accept: "application/json" };
const DEFAULT_MAX_TOKENS = 16000;
const MAX_BODY_BYTES = 300000;
const READ_MAX_TOKENS = 16000;
const READ_MAX_SYSTEM = 30000;
const READ_MAX_INPUT = 120000;

const BASE_PROMPT = `You are a Magic: The Gathering rules expert and Commander (EDH) strategy helper, answering on a phone during a paper game.

The user message contains a snapshot of the board followed by a question. The ORACLE TEXT section is authoritative for what cards do. A LOOKED UP ONLINE section, when present, has the current Scryfall text and rulings for cards named in the question that are not on my board (usually an opponent's); trust it the same way. Current power/toughness values already include counters, temporary effects, card-text bonuses, and any manual anthem.

Rules for every answer:
- Lead with the direct answer.
- If the board snapshot is missing something you need (an opponent's board, cards in hand, mana available), say what you assumed.
- If an interaction is genuinely ambiguous or depends on layers or replacement effects, say so plainly instead of guessing.
- Plain text only: no markdown tables, no headings, no bold, short paragraphs or simple numbered steps. Do not use em dashes.
- Finish your last sentence; never stop mid-thought.`;

const LENGTH_PROMPTS = {
  short: `Length: SHORT. At most about 80 words. The answer in one or two sentences, then only the key reason or the one trigger that matters. No step-by-step walkthrough unless it is three steps or fewer.`,
  normal: `Length: NORMAL. Usually under 250 words. The answer first, then the steps that matter in order (triggers in stack order and who controls them, choices to make, the final result). Cite a comprehensive rule number only when a ruling hinges on it.`,
  guide: `Length: FULL REFERENCE GUIDE. Write the whole guide in one go, organized under the labels asked for. Be thorough but don't pad; aim for roughly 1200 to 2000 words.`,
  detailed: `Length: DETAILED. Walk through everything step by step: casting, each trigger in stack order and its controller, choices, replacement effects and layers where relevant, and the final board with counters and power/toughness. Cite comprehensive rule numbers. Use the space you need, but stay organized.`,
};

function json(body, status = 200) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });
}

/** Compares strings in constant time so the token can't be guessed by timing. */
function sameToken(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return diff === 0;
}

function modelFor(speed, env) {
  const configured = {
    fast: env.MODEL_FAST || MODELS.fast,
    balanced: env.MODEL_BALANCED || MODELS.balanced,
    best: env.MODEL_BEST || MODELS.best,
  };
  return configured[speed] || env.MODEL || DEFAULT_MODEL;
}

/** One card from Scryfall as plain text: name, cost, type, rules text, P/T or loyalty, and a few rulings. */
async function scryfallCard(name) {
  const url = "https://api.scryfall.com/cards/named?fuzzy=" + encodeURIComponent(name);
  const res = await fetch(url, { headers: SCRYFALL_HEADERS });
  if (!res.ok) return null;
  const card = await res.json().catch(() => null);
  if (!card || card.object !== "card") return null;
  const faces = Array.isArray(card.card_faces) && card.card_faces.length > 0 && !card.oracle_text ? card.card_faces : [card];
  const lines = [];
  for (const f of faces) {
    lines.push(`${f.name}${f.mana_cost ? " " + f.mana_cost : ""}`);
    if (f.type_line) lines.push(f.type_line);
    if (f.oracle_text) lines.push(f.oracle_text);
    if (f.power !== undefined && f.toughness !== undefined) lines.push(`${f.power}/${f.toughness}`);
    if (f.loyalty !== undefined) lines.push(`Loyalty ${f.loyalty}`);
  }
  let rulings = [];
  if (card.rulings_uri) {
    const r = await fetch(card.rulings_uri, { headers: SCRYFALL_HEADERS }).catch(() => null);
    const data = r && r.ok ? await r.json().catch(() => null) : null;
    rulings = (data && Array.isArray(data.data) ? data.data : []).slice(0, 6).map((x) => `- ${x.comment}`);
  }
  return { name: card.name, text: lines.join("\n") + (rulings.length ? "\nRulings:\n" + rulings.join("\n") : "") };
}

/**
 * Cards the question is about that the board doesn't already have text for (an opponent's
 * card, usually). A small fast model reads the question and names them; Scryfall has the text.
 */
async function lookupCards(question, board, history, env, call) {
  const past = (Array.isArray(history) ? history.slice(-2) : []).map((h) => (h && h.question) || "").join("\n");
  const ask = {
    model: env.MODEL_FAST || MODELS.fast,
    max_tokens: 300,
    system:
      "You find Magic: The Gathering card names. Given a player's question and the list of card names already on their board, " +
      "reply with JSON only: {\"cards\":[\"Exact Card Name\", ...]}. List the real, full English names of cards the question mentions or clearly " +
      "refers to (fix misspellings and nicknames) that are NOT already on the board list. At most " + LOOKUP_MAX_CARDS + ". If none, {\"cards\":[]}.",
    messages: [{
      role: "user",
      content: `CARDS ALREADY ON THE BOARD\n${boardNames(board).join("\n") || "(none)"}\n\nEARLIER QUESTIONS\n${past || "(none)"}\n\nQUESTION\n${question}`,
    }],
  };
  let res = await call({ ...ask, thinking: { type: "between_tools" }, output_config: { effort: "low" } }).catch(() => null);
  if (res && res.status === 400) res = await call(ask).catch(() => null);
  if (!res || !res.ok) return { cards: [], missing: [] };
  const data = await res.json().catch(() => null);
  const text = (data && Array.isArray(data.content) ? data.content : []).filter((b) => b.type === "text").map((b) => b.text).join("");
  const match = text.match(/\{[\s\S]*\}/);
  let names = [];
  try {
    const parsed = JSON.parse(match ? match[0] : "{}");
    names = Array.isArray(parsed.cards) ? parsed.cards.filter((n) => typeof n === "string" && n.trim()).map((n) => n.trim()) : [];
  } catch {
    names = [];
  }
  const known = new Set(boardNames(board).map((n) => n.toLowerCase()));
  names = [...new Set(names)].filter((n) => !known.has(n.toLowerCase())).slice(0, LOOKUP_MAX_CARDS);
  const found = await Promise.all(names.map((n) => scryfallCard(n).catch(() => null)));
  const cards = found.filter(Boolean);
  const missing = names.filter((n, i) => !found[i]);
  return { cards, missing };
}

/** Card names the board snapshot already has text for (its "=== Name ===" headers). */
function boardNames(board) {
  const names = [];
  const re = /^=== (.+?) ===$/gm;
  let m;
  while ((m = re.exec(board)) !== null && names.length < 300) names.push(m[1].trim());
  return names;
}

/** The looked-up cards as a section for the prompt. */
function lookupSection(result) {
  if (!result || (!result.cards.length && !result.missing.length)) return "";
  let out = "\n\nLOOKED UP ONLINE (Scryfall; cards from the question that are not on my board, usually an opponent's)\n";
  out += result.cards.map((c) => c.text).join("\n\n");
  if (result.missing.length) out += `\n(Could not find: ${result.missing.join(", ")})`;
  return out;
}

/** Earlier questions and answers in this thread, so follow-ups ("what about with Doubling Season?") make sense. */
function buildMessages(board, question, history) {
  const messages = [];
  const past = Array.isArray(history) ? history.slice(-4) : [];
  past.forEach((h, i) => {
    if (!h || typeof h.question !== "string" || typeof h.answer !== "string") return;
    const q = String(h.question).slice(0, 4000);
    const a = String(h.answer).slice(0, 8000);
    messages.push({ role: "user", content: i === 0 ? `BOARD SNAPSHOT\n${board}\n\nQUESTION\n${q}` : q });
    messages.push({ role: "assistant", content: a || "(no answer)" });
  });
  messages.push({
    role: "user",
    content: messages.length === 0 ? `BOARD SNAPSHOT\n${board}\n\nQUESTION\n${question}` : `CURRENT BOARD SNAPSHOT\n${board}\n\nFOLLOW-UP QUESTION\n${question}`,
  });
  return messages;
}

export default {
  async fetch(request, env) {
    if (!env.ANTHROPIC_API_KEY || !env.PROXY_TOKEN) {
      return json({ error: "The Worker is missing its ANTHROPIC_API_KEY or PROXY_TOKEN secret." }, 500);
    }
    if (!sameToken(request.headers.get("X-Proxy-Token"), env.PROXY_TOKEN)) {
      return json({ error: "Bad or missing token." }, 401);
    }

    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/health") {
      return json({
        status: "ok",
        model: env.MODEL || DEFAULT_MODEL,
        models: { fast: modelFor("fast", env), balanced: modelFor("balanced", env), best: modelFor("best", env) },
        version: 6,
        features: ["lookup", "read"],
      });
    }

    const callClaude = (body) =>
      fetch("https://api.anthropic.com/v1/messages", {
        method: "POST",
        headers: {
          "x-api-key": env.ANTHROPIC_API_KEY,
          "anthropic-version": "2023-06-01",
          "content-type": "application/json",
        },
        body: JSON.stringify(body),
      });

    // The rules check: card lines in, the app's JSON reading out. No streaming; the reply is small.
    if (request.method === "POST" && url.pathname === "/read") {
      const size = Number(request.headers.get("content-length") || 0);
      if (size > MAX_BODY_BYTES) return json({ error: "Request too large." }, 413);
      let payload;
      try {
        payload = await request.json();
      } catch {
        return json({ error: "Request body is not valid JSON." }, 400);
      }
      const system = typeof payload.system === "string" ? payload.system.slice(0, READ_MAX_SYSTEM) : "";
      const input = typeof payload.input === "string" ? payload.input.slice(0, READ_MAX_INPUT) : "";
      if (!system || !input) return json({ error: "Nothing to read." }, 400);
      const speed = ["fast", "balanced", "best"].includes(payload.speed) ? payload.speed : "balanced";
      const model = modelFor(speed, env);
      const base = {
        model,
        max_tokens: Math.min(READ_MAX_TOKENS, Number(env.MAX_TOKENS) || DEFAULT_MAX_TOKENS),
        system,
        messages: [{ role: "user", content: input }],
      };
      let response;
      try {
        response = await callClaude({ ...base, thinking: { type: "adaptive" }, output_config: { effort: "medium" } });
        if (response.status === 400) {
          const data = await response.clone().json().catch(() => null);
          const message = (data && data.error && data.error.message) || "";
          if (/thinking|effort|output_config/i.test(message)) response = await callClaude(base);
        }
      } catch (e) {
        return json({ error: `Couldn't reach the Claude API: ${e.message}` }, 502);
      }
      const data = await response.json().catch(() => null);
      if (!response.ok) {
        const detail = data && data.error && data.error.message ? data.error.message : `HTTP ${response.status}`;
        return json({ error: `Claude API error (${model}): ${detail}` }, 502);
      }
      const text = (data && Array.isArray(data.content) ? data.content : [])
        .filter((block) => block.type === "text")
        .map((block) => block.text)
        .join("\n")
        .trim();
      if (!text) return json({ error: `Claude returned no text (stop reason: ${data && data.stop_reason}).` }, 502);
      return json({ text, truncated: data.stop_reason === "max_tokens", model });
    }

    if (request.method === "POST" && url.pathname === "/ask") {
      const size = Number(request.headers.get("content-length") || 0);
      if (size > MAX_BODY_BYTES) return json({ error: "Request too large." }, 413);

      let payload;
      try {
        payload = await request.json();
      } catch {
        return json({ error: "Request body is not valid JSON." }, 400);
      }
      const question = typeof payload.question === "string" ? payload.question.trim() : "";
      const board = typeof payload.board === "string" ? payload.board : "";
      if (!question) return json({ error: "Question is empty." }, 400);

      const length = LENGTH_PROMPTS[payload.length] ? payload.length : "normal";
      const model = modelFor(payload.speed, env);
      const cap = Number(env.MAX_TOKENS) || DEFAULT_MAX_TOKENS;
      const maxTokens = Math.min(LENGTH_TOKENS[length], cap);
      const stream = payload.stream === true;

      const call = callClaude;

      // Cards the question names that aren't on the board: look them up first (a second or two).
      let looked = { cards: [], missing: [] };
      if (payload.lookup === true && length !== "guide") {
        looked = await lookupCards(question, board, payload.history, env, call).catch(() => ({ cards: [], missing: [] }));
      }
      const base = {
        model,
        max_tokens: maxTokens,
        system: `${BASE_PROMPT}\n\n${LENGTH_PROMPTS[length]}`,
        messages: buildMessages(board + lookupSection(looked), question, payload.history),
        stream,
      };
      const lookedNames = looked.cards.map((c) => c.name);

      let response;
      try {
        response = await call({ ...base, ...LENGTH_THINKING[length] });
        // A model that doesn't take these thinking or effort settings: ask again without them.
        if (response.status === 400) {
          const data = await response.clone().json().catch(() => null);
          const message = (data && data.error && data.error.message) || "";
          if (/thinking|effort|output_config/i.test(message)) response = await call(base);
        }
      } catch (e) {
        return json({ error: `Couldn't reach the Claude API: ${e.message}` }, 502);
      }

      if (!response.ok) {
        const data = await response.json().catch(() => null);
        const detail = data && data.error && data.error.message ? data.error.message : `HTTP ${response.status}`;
        return json({ error: `Claude API error (${model}): ${detail}` }, 502);
      }

      if (stream) {
        // Pass Claude's event stream straight through; the app reads it. The Worker does no
        // parsing, so long answers stay well under the free plan's 10 ms CPU limit.
        let body = response.body;
        if (payload.lookup === true) {
          // Tell the app which cards were looked up, then pass Claude's stream through.
          const { readable, writable } = new TransformStream();
          const writer = writable.getWriter();
          const event = `event: lookup\ndata: ${JSON.stringify({ type: "lookup", cards: lookedNames, missing: looked.missing })}\n\n`;
          writer.write(new TextEncoder().encode(event)).then(() => {
            writer.releaseLock();
            return response.body.pipeTo(writable);
          }).catch(() => {});
          body = readable;
        }
        return new Response(body, {
          headers: {
            "content-type": "text/event-stream; charset=utf-8",
            "cache-control": "no-store",
            "x-model": model,
          },
        });
      }

      const textOf = (d) => (d && Array.isArray(d.content) ? d.content : [])
        .filter((block) => block.type === "text")
        .map((block) => block.text)
        .join("\n")
        .trim();
      let data = await response.json().catch(() => null);
      let answer = textOf(data);
      // Spent the whole budget thinking and wrote nothing: ask once more without up-front thinking.
      if (!answer && data && data.stop_reason === "max_tokens" && LENGTH_THINKING[length].thinking.type !== "between_tools") {
        const retry = await call({ ...base, ...NO_THINKING }).catch(() => null);
        if (retry && retry.ok) {
          data = await retry.json().catch(() => null);
          answer = textOf(data);
        }
      }
      if (!answer) {
        const kinds = (data && Array.isArray(data.content) ? data.content : []).map((b) => b.type).join(", ") || "none";
        return json({ error: `Claude returned no text (stop reason: ${data && data.stop_reason}, blocks: ${kinds}).` }, 502);
      }
      return json({ answer, truncated: data.stop_reason === "max_tokens", model, looked_up: lookedNames });
    }

    return json({ error: "Not found." }, 404);
  },
};
