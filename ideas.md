# Ideas

Parked ideas for Bertil Agent Orchestrator, to pick up later.

## Features

None of these are built yet. The ones under Next are the suggested next steps.

### Next

- **Pause and resume a team:** a button on the team page. The current turn finishes, then nobody gets a new one until the team is resumed. Today a team only pauses by itself, after a failed run.
- **A budget per team:** the team pauses when it has cost a set amount, such as $5, and asks the user through "Needs you" whether to continue. Builds on pause and resume. Today there are only limits per prompt and on the number of turns.
- **@mentions:** only the members a message mentions get a turn, which saves usage and makes bigger teams practical. The design is under "@mentions" below.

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

## @mentions

**Goal:** a message only gives a turn to the members it is meant for. `maxConcurrentWorkers` limits how many work at once, but every message still gives every other member a turn, and most of them just answer `PASS`. In a test with the trip planner (3 members), one question took 9 turns: 3 answers, 1 repeat and 5 `PASS`. It gets much worse with 8 members.

**Who gets a turn:**

| Message | Who gets a turn |
|---|---|
| `@Sarah` (one or more names) | Only the members mentioned |
| `@all` | Everyone |
| No mention, from the user, a cron job or another outside source | Everyone, as today |
| No mention, from a member | Nobody |

The last row is where the savings are: "Thanks, sounds good!" no longer starts a turn for everyone else. The risk is that the team goes quiet when a member forgets the @, but one message from the user starts it again.

**How it fits in:** only the check for "is there something new to answer?" changes (`Team.getReasonNotToAct`).

- On every tick, a member looks through its unread messages, as today, but only those that give it a turn according to the table count.
- Nobody misses anything: a member that isn't mentioned keeps the messages unread, and gets them all with its next turn.
- No queue and no list of mentions is needed. A mentioned member that has to wait keeps the message unread, so it finds the mention again on the next tick.
- The fair order works as it is. It only compares members that are `WAITING`, and one that isn't mentioned is `IDLE`, so it never blocks anyone.
- A mention ends a member's rest (`RESTING`), as a message from the user does today, so a task isn't picked up late.
- A mentioned member that is off call gets its turn when it is put on call again.
- The log says why, such as `"Tom" doesn't act, since the new messages only mention others.`

**Details:**

- Names match ignoring case, and only as a whole, so `@Maxine` doesn't mention Max. Names may contain spaces, so look for each member's own name after an `@` rather than splitting the text into words.
- An `@` followed by something that isn't a member, such as `@Override` or an email address, is not a mention.
- The name `all` must be refused for a member.
- The members' system prompt must explain it: write `@Name` when you want someone to act, and without it nobody gets a turn.
- The templates must use it too, such as "report back to @Steve". Otherwise the leader never gets a turn when someone is done.

**To decide:** whether the team page should help with names, such as a list of members when the user types `@`.

## Let Bertils call Java through our own MCP server

**Goal:** a Bertil (a `claude` process started by the wrapper) can ask Bertil Agent Orchestrator to do things that run in Java, such as playing text-to-speech, in the middle of its run, and get the result back.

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
