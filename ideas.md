# Ideas

Parked ideas for Bertil Desktop, to pick up later.

## Let Bertils call Java through our own MCP server

**Goal:** a Bertil (a `claude` process started by the wrapper) can ask Bertil Desktop to do things that run in Java, such as playing text-to-speech, in the middle of its run, and get the result back.

**Approach:** the Java web server also acts as an MCP server, at one extra URL such as `http://localhost:8085/mcp`. Claude Code is the MCP client, so it is already built in.

- Every request is a POST to that one URL with a JSON-RPC message; its `"method"` says what it is (much like our own `?method=`).
- Methods to handle: `initialize` (announce only the `tools` capability), `notifications/initialized` (no answer, reply `202 Accepted`), `ping` (empty result), `tools/list` (each tool's name, description and `inputSchema`) and `tools/call` (run it, answer with `content`, or `isError: true` with a message). Any other method gets the JSON-RPC error `-32601 Method not found`.
- The wrapper starts `claude` with `--mcp-config <file>`, where the file is `{ "mcpServers": { "bertil": { "type": "http", "url": "http://localhost:8085/mcp" } } }`.
- Claude then sees each tool as `mcp__bertil__<name>`, such as `mcp__bertil__play_tts`. Allow exactly those names in the settings file, so the Bertil does not need `Bash`.
- Put the Bertil's ID in the URL (such as `/mcp?bertil=<id>`), so Java knows which Bertil called.
- The tool's description tells Claude when to use it. General behavior can go in `--append-system-prompt`.

**Why not the alternatives:**
- Action markers in the answer (such as `[TTS: hello]`): the wrapper only sees the answer when the run is over, Claude never learns whether it worked, and the format is fragile.
- Claude calling our HTTP server with `curl`: works, but needs the `Bash` tool, which allows anything on the machine, and every call is a fragile shell command.

**Before building:** check the current MCP specification for the protocol version string (`2025-06-18` is from memory) and the HTTP details, such as the `Mcp-Session-Id` header.
