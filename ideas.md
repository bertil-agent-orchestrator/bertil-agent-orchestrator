# Ideas

Parked ideas for Bertil Desktop, to pick up later.

## Features

None of these are built yet. The first three are the suggested next steps.

### Next

- **Pause and resume a team:** a button on the team page. The current turn finishes, then nobody gets a new one until the team is resumed. Today a team only pauses by itself, after a failed run.
- **A budget per team:** the team pauses when it has cost a set amount, such as $5, and asks the user through "Needs you" whether to continue. Builds on pause and resume. Today there are only limits per prompt and on the number of turns.
- **@mentions:** only the members a message mentions get a turn, which saves usage and makes bigger teams practical. `TeamType.MENTIONS` is already there as a placeholder.

### Following and steering teams

- **Stop this turn:** stop one member that is going the wrong way, without ending the team.
- **See what changed:** show the `git diff` of the team's working directory on the team page.
- **Export the chat:** download the discussion as Markdown from the team page. The text is already in `logs/teams/<teamID>/chat_events.txt`.

### How teams work

- **Persist teams:** teams survive a restart of the server, with their members, events and cron jobs. Today they live only in memory.
- **Save as template:** turn a team that works well into a team template with one click.
- **Teams that talk to each other:** such as a review team that hands its findings to a development team.

### Agents

- **A second kind of agent:** such as Codex or Gemini, as a new implementation of `AgentInstance`.
- **A voice and avatar per member:** so the user can hear and see who is talking.

### Small things

- **The user's name in the chat:** show `user.name` instead of "User". The server clears "Needs you" when the source is `"User"`, so only change what is shown, not the source.
- **Dark scrollbars:** the browser's default ones are white and stand out on the dark pages.
- **A release script:** builds a zip with everything needed to run, so people don't have to compile it.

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
