<h1 align="center">MultiCLIA</h1>

<p align="center">
  <strong>A multifunctional CLI application that turns your terminal into a Swiss Army knife.</strong>
</p>

<p align="center">
  <a href="https://github.com/Akillot/MultiCLIA/releases/latest"><img src="https://img.shields.io/github/v/release/Akillot/MultiCLIA?style=flat-square&color=blue" alt="Release"></a>
  <a href="https://github.com/Akillot/MultiCLIA/blob/master/LICENSE"><img src="https://img.shields.io/github/license/Akillot/MultiCLIA?style=flat-square" alt="License"></a>
  <img src="https://img.shields.io/github/stars/Akillot/MultiCLIA?style=flat-square" alt="Stars">
  <img src="https://img.shields.io/github/commit-activity/t/Akillot/MultiCLIA?style=flat-square" alt="Commits">
  <img src="https://img.shields.io/badge/java-17+-orange?style=flat-square" alt="Java 17+">
  <img src="https://img.shields.io/badge/platform-macOS%20%7C%20Linux-lightgrey?style=flat-square" alt="Platform">
</p>

---

## What is MultiCLIA?

MultiCLIA is a command-line application for macOS and Linux (and Windows through WSL) that bundles everyday developer tools into one interactive terminal app, with an AI assistant that can use those tools for you. Every tool works the same way from the menu, from your shell, for MCP clients such as Claude Code, and for the AI assistant.

> **Status:** MultiCLIA is feature-complete as of 5.1.0. Bugs are still fixed, new features are not planned. New tools can still be added from outside as [external apps](#external-apps).

---

## Features

| Module | What it does |
|--------|-------------|
| **AI** | One chat for any AI model that has a command-line tool, cloud or local |
| **Translate** | Text translation via DeepL, or your local AI model when there is no DeepL key |
| **Cryptography** | Hashes, passwords, encryption and decryption |
| **QR** | QR codes from text, drawn in the terminal |
| **Network** | Your IP, open ports, ping, traceroute, DNS, HTTP requests |
| **Weather** | Current weather in a city: from wttr.in without a key, or from OpenWeather with one. `weather.source auto`, `openweather` or `wttr` picks the source |
| **Banner** | Big ASCII letters |
| **Terminal** | Run shell commands without leaving MultiCLIA |
| **Time** | Time in any zone, calendar, timer |
| **Settings** | Colors, prompt symbol, memory, CPU, API keys |
| **Files** | List, find, read and save files; the largest files in a folder |
| **Clipboard** | Copy a text to the clipboard or read it (macOS, Linux with xclip or wl-clipboard) |
| **Notes** | Short notes kept in `~/.multiclia/notes.json` |
| **Notify** | Desktop notifications and reminders: `notify.remind 20m stretch` |
| **Web** | Search the web (`web.search`) and read the text of a page without the HTML (`web.read`). Search uses Ollama web search with a free `OLLAMA_API_KEY`, or DuckDuckGo without one; `web.source auto`, `ollama` or `duckduckgo` picks the source |
| **Calc** | Expressions (`calc.eval (2+3)*4^2`, `15% * 80`, `sqrt(2)`) and unit conversion (`calc.convert 72 f c`) |
| **Bench** | Compare AI models on the same 30 tool-use tasks: `bench.run qwen3:8b llama3.1:8b --runs 3` shows accuracy, flaky tasks, median and p95 time, tokens/s, tokens per task and memory, and saves every run to `~/.multiclia/bench` as `runs.csv`, `summary.csv`, `tasks.csv`, `result.json`, `report.md` and `report.html` (charts for accuracy, speed, time per task and a task × model map of failures; one file, opens offline, light and dark). Your own tasks: `bench.init` writes `bench-tasks.json` with examples (expected actions and arguments, stubbed outputs, checks on the final answer with `has`, `is`, `matches` regex and `not`), then `bench.run qwen3:8b --tasks bench-tasks.json`; the file is checked against the real action names and copied into the run folder. `bench.compare` puts the last two runs side by side (or `bench.compare <old id> [new id]`): accuracy, median and p95 time, tokens/s per model, which tasks got better or worse, and how many points one run is worth so you can tell a change from chance. `bench.folder ~/Documents/bench` saves reports there instead (`bench.folder default` goes back). `bench.list` shows saved runs, `bench.export latest --to ~/Desktop/out --format csv` copies one out. Actions are stubbed, so nothing real runs |

## Quick Start

MultiCLIA runs on macOS and Linux (x64 and arm64). It brings its own Java, so you do not need to install one.

### Install with one line

```bash
curl -fsSL https://raw.githubusercontent.com/Akillot/multiCLIA/master/install.sh | sh
multiclia
```

The script picks the build for your system, checks its SHA-256 and puts the `multiclia` command into `~/.local/bin`. Run it again to update. To install a given version: `curl -fsSL … | MULTICLIA_VERSION=5.2.0 sh`.

### Homebrew

```bash
brew install akillot/multiclia/multiclia
```

### Windows

Use [WSL](https://learn.microsoft.com/windows/wsl/install) (`wsl --install` in PowerShell), then run the install line above inside the Linux terminal.

### Build from source

Needs Java 17+ and Maven.

```bash
git clone https://github.com/Akillot/MultiCLIA.git
cd MultiCLIA
./start.sh
```

Your settings, notes, models and API keys live in `~/.multiclia` (or the folder in `MULTICLIA_HOME`), so MultiCLIA behaves the same whichever folder you start it from. Keys are optional: weather and web search work without one, and DeepL is used only when its key is set; see the [API guide](./documentation/API_MultiCLIA_Guideline.md).

## Commands

| You type | What happens |
|----------|-------------|
| a name: `crypto`, `dice` | its page opens |
| a name with a dot: `crypto.hash abc` | the answer is printed in the menu |
| `help` | all commands, apps and actions on one page |
| anything else: `hi`, `what is 15% of 80?` | your AI model answers, using MultiCLIA's tools when it needs to (see [AI](#ai)). A mistyped command gets "Did you mean help?": a typo (`hepl`), the wrong keyboard layout (`рудз` is `help` on a Russian layout; also Ukrainian, German, French, Spanish and Polish). Without a model, MultiCLIA suggests the command itself |

Pages remember where you came from: `quit` returns to the previous page, `home` goes straight to the main menu.

Every command has one full name. Press `Tab` to complete it: `crypto.h` → `crypto.hash`. If several commands match, choose one with `↑` `↓` and press `Enter` to put it on the line.

Actions run a tool in one line, without opening its page:

```
crypto.hash "hello world"
crypto.password 12 strong
time.now Asia/Tokyo
weather.city Kyiv
files.largest ~/Downloads
clipboard.paste
calc.convert 5 km mi
notify.remind 1h30m call back
```

Put text with spaces in quotes.

Use `←` `→` to edit a line and `↑` `↓` in the main menu to repeat earlier commands. The last 1000 commands are kept in `~/.multiclia/history` between runs; a line that starts with a space is not kept.

### From your shell or scripts

Give an action as arguments, and MultiCLIA prints its result and exits without opening the menu:

```bash
multiclia crypto.hash "hello world"
multiclia time.now UTC
multiclia --version
```

Only the result goes to standard output, so it can be piped or saved. Errors go to standard error. The exit code is `0` on success, `1` when the action failed, and `2` when the arguments are not an action.

## AI

`ai` is one chat for any model you connect. Either MultiCLIA runs the command-line tool you already use and passes your question to it, or it talks to a local model server such as Ollama by `--endpoint`. Either way there are no API keys to store.

```
ai.add claude claude -p
ai.add local ollama run qwen3:8b --hidethinking
ai.add qwen --endpoint http://localhost:11434 --model qwen3:8b
ai.use local
ai.ask how do I find large files in a folder?
```

Every `ai.*` action also works from the menu prompt, and the `ai` page has `add` and `change` that ask step by step, so you never have to leave MultiCLIA to switch models. The command reads your question from standard input and must print the answer, as `claude -p` and `ollama run` do. Your question never becomes part of the command line, so quotes and characters like `&` or `|` are passed as they are. The first model you add is the one in use; `ai.use` switches. Open `ai` and type `ask` to chat: the model sees the earlier messages, `/new` starts over, an empty line leaves. Models live in `~/.multiclia/ai.json`:

```json
{
  "default": "local",
  "models": {
    "claude": { "command": ["claude", "-p"] },
    "notes":  { "command": ["claude", "-p"], "directory": "~/notes" },
    "local":  { "command": ["ollama", "run", "qwen3:8b", "--hidethinking"], "timeoutSeconds": 120 }
  }
}
```

### Let the model use MultiCLIA

A model can run MultiCLIA's own actions, such as `network.ports`, `network.ip`, `weather.city` or `crypto.hash`, when you ask it in the chat. MultiCLIA serves them over MCP:

```bash
multiclia --mcp-config > ~/.multiclia/self-mcp.json
```

Then connect Claude Code so that it may use only these actions, without a shell or your files:

```
ai.add claude claude -p --mcp-config ~/.multiclia/self-mcp.json --allowedTools mcp__multiclia
ai.ask which ports are open here, and what is the weather in Prague?
```

Only built-in actions that read or look things up are served: time and calendar, network checks (`ip`, `ports`, `ping`, `trace`, `dns`, `interfaces`, `stats`, `http` GET), system info (`settings.memory`, `settings.cpu`, `settings.java`, `settings.appearance`), `crypto.hash`, `crypto.password`, `qr.make`, `weather.city`, `banner.draw`, `translate.text`, `notify.send`, `web.search`, `web.read`, `calc.eval` and `calc.convert`. Nothing that changes your computer is served (no `files.write`, `clipboard.copy`, `notes.add`, `notify.remind`, no shell, no `settings.color`), and nothing that reads your private data either: no `files.*`, `clipboard.*` or `notes.*`, no `apps.*`, `ai.*` or external apps. Any MCP client can use `java -jar MultiCLIA-jar-with-dependencies.jar --mcp` the same way.

### Ask or give a task

`ai.ask` both answers and does. A plain question gets a plain answer. When the answer needs real data, or you ask for something to be done, the model runs MultiCLIA actions one at a time: weather, network, files, notes, the clipboard, the web, the calculator, translation, even the menu colors. Each step shows as it runs, and every step that changes something (writes a file, adds a note, copies to the clipboard, sets a reminder, changes a color) asks first:

```
ai.ask what is the difference between TCP and UDP?
ai.ask what is 72 °F in Celsius? Put the answer in a QR code
ai.ask read https://example.com, translate its title into Russian and add it to my notes
ai.ask make the main color green
ai.ask switch to claude
```

```
  1. settings.color main green  ⚠ changes things. Run it? [y/N] y
The main color is now green (46).
```

It works with the model in use: a local one by `--endpoint`, or a command such as `claude -p`, which is started once per step. When an action fails, the model sees the error and can try another way; a call that already failed or already worked is not run again, and it stops after 3 useless replies or 12 replies in all. Without a terminal to ask in, as when the output is piped, steps that change things are not run. On 30 tasks across several apps, run 3 times each, `qwen3:8b` finished 84% of the runs: 59 of 60 simple ones and 17 of 30 that need three or more steps.

Without a DeepL key, `translate.text` uses your local model, so translation works offline too.

When the model in use is a local one, MultiCLIA warms it up in the background as the menu opens, so the first question is answered in about a second instead of ten. Ollama keeps it loaded for 30 minutes after the last question (about 6 GB of memory for `qwen3:8b`), then frees the memory. A task keeps the newest results whole and cuts older ones short, so a long task still fits the model's context.

| Command | What it does |
|---------|-------------|
| `ai` | Open the chat page |
| `ai.ask <prompt...>` | Ask a question or give a task; works from the shell too |
| `ai.change` | Switch the model in use, Tab lists your models |
| `ai.add <name> <command...>` | Connect a model by its command, or by `--endpoint <url> --model <model>` (Ollama, or any `/v1` chat completions server) |
| `ai.use <name>` | Choose the model to chat with |
| `ai.list` | Show connected models |
| `ai.remove <name>` | Disconnect a model |

An answer that takes longer than 5 minutes is stopped; change it with `timeoutSeconds`. The model runs in the folder where you started MultiCLIA, so a tool like Claude Code can answer questions about that project; set `"directory": "~/notes"` to run it in a fixed folder instead. For a tool that takes the question only as an argument, add `"prompt": "argument"` to its entry. On Windows such a model refuses questions with `" & | < > ^ % !`, because they could change the command.

## External Apps

New features come from outside as [MCP](https://modelcontextprotocol.io) servers, so MultiCLIA itself stays small.

### Connect an MCP server

Any MCP server started by a command becomes an app with one line:

```
apps.add-mcp files npx -y @modelcontextprotocol/server-filesystem ~/Desktop
files.list_directory ~/Desktop
```

Its tools become commands right away: they are in `help` and `Tab`. Servers live in `~/.multiclia/mcp.json`, in the same format as Claude Desktop and Cursor, so you can paste the `mcpServers` block from a server's README there and type `apps.reload`:

```json
{
  "mcpServers": {
    "github": {
      "command": "npx",
      "args": ["-y", "@modelcontextprotocol/server-github"],
      "env": { "GITHUB_PERSONAL_ACCESS_TOKEN": "..." }
    }
  }
}
```

An app does not see your environment variables, so put the keys a server needs into `env`. Servers reached by a `url` are not supported yet.

### Write your own app

An app can also be a folder with a `manifest.json` and an MCP server in any language. Try the example (needs Python 3):

```bash
mkdir -p ~/.multiclia/apps
cp -R examples/apps/dice ~/.multiclia/apps/
```

Then in MultiCLIA:

```
apps.reload
dice.roll 6 3
```

| Command | What it does |
|---------|-------------|
| `apps` | Open the page for managing apps |
| `apps.list` | Show connected servers and app folders |
| `apps.add-mcp <id> <command...>` | Connect an MCP server |
| `apps.reload [id]` | Reload one app or all of them after an edit |
| `apps.remove <id>` | Disconnect a server, or move an app folder to `~/.multiclia/trash` |

`manifest.json`:

```json
{
  "id": "dice",
  "name": "Dice",
  "version": "1.0.0",
  "description": "Roll dice and flip a coin",
  "command": ["python3", "server.py"],
  "windowsCommand": ["python", "server.py"]
}
```

`id` must match the folder name. Only `id` and `command` are required. `windowsCommand` is used on Windows when it is given, otherwise `command` is used everywhere. Store the app's data in the folder from the `MULTICLIA_DATA_DIR` environment variable, not next to its code.

> **Security:** an external app is not sandboxed. It runs with your permissions and can read and change your files. MultiCLIA asks before the first run and again when the app's files or its entry in `mcp.json` change. A server you connect with `apps.add-mcp` is allowed at once, because you typed its command yourself. `settings.trust` turns the question off for all apps.

## How it works

Every tool is a list of **actions**: a name, parameters, a description, a handler, and a flag that says whether it changes anything. Four front ends read the same list, so a tool written once works everywhere:

```
                    ┌───────────── menu and Tab completion
                    ├───────────── shell: multiclia crypto.hash abc
 Action  ──────────►├───────────── MCP server: --mcp (only actions that change nothing)
 name, params,      └───────────── AI assistant: ai.ask (asks before actions that change things)
 handler, changes
        ▲
        └── external apps: any MCP server becomes a list of actions too
```

`ai.ask` runs a step loop built for small local models: the model answers with one JSON action at a time, sees each result, and finishes with `done`. The loop refuses calls that already failed or already worked, stops after 3 useless replies or 12 calls, and shortens old results so a long task fits a 16k context. An eval of 30 tasks measures it on `qwen3:8b`.

More in [Architecture](./documentation/Architecture.md).

## Project Structure

```
src/main/java/
├── core/
│   ├── init/        # Launcher: menu, one action from the shell, --mcp
│   ├── app/         # App, Action, Param, Args, AppRegistry
│   ├── commands/    # Parsing a line and running an action
│   ├── agent/       # ai.ask: action catalog, step loop, confirmation
│   ├── mcp/         # MultiCLIA as an MCP server
│   ├── external/    # External apps: MCP client, manifests, trust
│   └── ui/          # Menu, pages, colors, markdown, input
└── tools/           # One package per app: ai, calc, clipboard, cryptography,
                     # files, generate_art, network, notes, notify, qr,
                     # terminal_emulation, time, translate, weather, web
```

## Tech Stack

- **Java 17**, **Maven**
- **JLine 3** and **Jansi**: line editing, history, Tab completion, colors
- **Jackson**: JSON, including the MCP protocol on both sides
- **java.net.http**: HTTP for the weather, web pages and local models
- **ZXing**: QR codes
- **DeepL Java**: translation when a DeepL key is set
- **JUnit 5** and **Mockito**: 578 tests; GitHub Actions on macOS, Linux and Windows

## Documentation

- [Architecture](./documentation/Architecture.md): how actions, the front ends and the AI step loop fit together, and how to add a built-in app
- [API keys](./documentation/API_MultiCLIA_Guideline.md): weather and DeepL keys

## Contributing

MultiCLIA is feature-complete, so bug reports are the most useful contribution: open an issue with what you typed, what you expected, and your OS. A new tool is best written as an [external app](#external-apps), which needs no change to MultiCLIA.

## License

[MIT](./LICENSE) — use it however you want.

## Contact

**Nick Zozulia** — [nickzozulia@gmail.com](mailto:nickzozulia@gmail.com) — [@nickzozulia](https://x.com/nickzozulia)
