# Contributing

Thanks for your interest in Bertil Agent Orchestrator! Bug reports, ideas and pull requests are all welcome.

## Reporting a bug or an idea

Open an issue with what you did, what you expected and what happened instead. The server log in `logs/` often shows why, but it contains every prompt and answer, so only share the lines that matter, and nothing private.

**Security issues:** members can run commands on your machine, so a way for a web page or another program to reach them is serious. Please report it privately through GitHub's "Report a vulnerability" on the Security tab instead of in a public issue.

## Making a change

1. Fork the repository and create a branch from `main`.
2. Make your change, and keep each pull request to one thing.
3. Compile and try it (see below).
4. Open a pull request that says what it changes and why, and how you tested it.

## Building and testing

There is no build tool: the dependencies are jars in `libs/`. On Windows, `start.bat` compiles and starts the server; on macOS and Linux, `start.sh` does. `-encoding UTF-8` is required when compiling.

There are no automated tests yet. A few things to keep in mind when you try a change:

- **Every member's turn is a real `claude` run** and uses your Claude plan. To test team logic without that, pass a fake `bertil.claudewrapper.process.ProcessService` (override `exec` to return a stream-json `result` line) to `TeamService`, or a fake `bertil.agentinstance.AgentInstance` to `TeamMember`.
- **Use another port** for a test server, so it doesn't clash with the one you use: change `BERTIL_WEBSERVER_PORT` and `BERTIL_WEBSERVER_CORS_ALLOWED_ORIGIN` in `config/base.yaml` in a copy of the project folder.
- **Front-end changes** need a browser: there is no build step, so reload the page.

## Code style

[CLAUDE.md](CLAUDE.md) describes the architecture and the conventions; please follow them. In short:

- American English in code, comments and text.
- A one-line `//` comment above every function and every important block, saying why or how (`/* */` in CSS).
- JavaScript: every file is a self-invoking arrow function, components follow `appendX(parent, options)`, and the spacing in parentheses follows the examples in CLAUDE.md.
- Java: no framework; services are created by hand in `Main` and passed in through constructors.
- `src/bertil/claudewrapper/` is a copy of [Bertil Claude Wrapper](https://github.com/bertil-agents/bertil-claude-wrapper). A change there must also go to that repository, and the wrapper must never depend on `bertil.orchestrator`.

## License

By contributing, you agree that your contributions will be licensed under the [Apache License 2.0](LICENSE), like the rest of the project.
