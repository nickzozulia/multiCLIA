# Bench

Bench compares AI models on the same tasks. It gives each model a goal such as "find out where my IP is, check the weather there and make a QR code of it", watches which MultiCLIA actions the model calls and with which arguments, and checks the final answer. Actions never run: each one returns a prepared text, so a bench run is safe, repeatable and needs no network apart from the model itself.

```
bench.run qwen3:8b llama3.1:8b --runs 3
```

## Quick start

| Command | What it does |
|---|---|
| `bench.run <models...> [--runs N] [--tasks agent\|file.json]` | Run the tasks on up to 8 models and save the results |
| `bench.list` | Saved runs, newest last, with each model's accuracy |
| `bench.compare [old id] [new id]` | What changed between two runs. No ids: the last two |
| `bench.export [id\|latest] [--to folder] [--format csv,json,md,html\|all]` | Copy a run out, by default into `./bench-<id>` |
| `bench.init [file]` | Write a tasks file with examples, by default `./bench-tasks.json` |
| `bench.folder [folder\|default]` | Show or change where runs are saved |

Bench is not offered to the AI assistant or to MCP clients: it calls models and runs for minutes.

## Models

A model is either a name from `ai.list` or any Ollama model, such as `qwen3:8b`, which is then called at `http://localhost:11434`.

- Before its first task a model is loaded with a short warm-up message, so the first task does not pay the loading time. After its last task an Ollama model is unloaded, so the next model gets all the memory. Models run one after another, never at the same time.
- If a model cannot start (not downloaded, server not running) it is marked "did not run" with the reason, and the others go on.
- Models added with a command line (`claude -p`, `gemini`) work too, but they report no token counts, so tokens and tokens/s stay empty for them.

## What is measured

| Measure | Meaning |
|---|---|
| Accuracy | Share of runs where the model called exactly the expected actions with matching arguments, and its answer passed the answer checks |
| Simple / Hard | The same, split by tasks marked hard (several steps, Russian, conditions) |
| Sometimes fails | Tasks that passed in some runs and failed in others |
| Always fails | Tasks that failed in every run |
| Median, p95 | Time per task run. p95 is the nearest-rank 95th percentile: 95% of runs were at least this fast |
| In/task, Out/task | Prompt and output tokens per task, all model calls of the task together |
| Tok/s | Output tokens divided by generation time. For Ollama this is pure generation time; for OpenAI-compatible servers it is the request time, so it comes out lower |
| Memory | How much memory the Ollama model used after its first task, and how much of it was on the GPU |

The built-in agent tasks send about 6–7 thousand prompt tokens and get about 100 output tokens per task: the list of actions in the prompt is most of the work, which is why prompt processing speed matters more than generation speed here.

## Files

Every `bench.run` saves a folder named after the start time, such as `~/.multiclia/bench/20261223-005724/`:

| File | Contents |
|---|---|
| `report.html` | Charts and tables, one file, opens offline, light and dark |
| `report.md` | Summary, per-task table with ✅ ⚠️ ❌, unstable and failing tasks |
| `runs.csv` | One row per task run |
| `summary.csv` | One row per model |
| `tasks.csv` | One row per task, one column per model with the share of passed runs |
| `result.json` | Everything above in one file; `bench.list`, `bench.compare` and `bench.export` read it |
| `tasks.json` | A copy of your tasks file, when the run used one |

CSV files follow RFC 4180: comma separated, quotes only where needed, a dot for decimals, no byte order mark. They load as they are into pandas, R, DuckDB or a spreadsheet:

```python
import pandas as pd
runs = pd.read_csv("runs.csv")
runs.groupby(["model", "hard"])["passed"].mean()
```

`runs.csv` columns: `bench_id, model, task, hard, run, passed, millis, model_calls, prompt_tokens, output_tokens, generation_ms, tokens_per_second, problem`. `problem` says why a run failed, for example `step 2: notes.add instead of files.write` or `answer 'Canberra', expected contains Sydney`, followed by the actions the model really called.

`summary.csv` columns: `bench_id, model, describe, runs, passed, accuracy, simple_passed, simple_runs, hard_passed, hard_runs, avg_ms, median_ms, p95_ms, avg_model_calls, avg_prompt_tokens, avg_output_tokens, tokens_per_second, memory_gb, vram_gb, flaky, always_failed, error`. `flaky` and `always_failed` are task ids separated by `;`.

### The HTML report

| Chart | How to read it |
|---|---|
| Accuracy | Longer is better |
| Simple and hard tasks | Two bars per model; a big gap means the model copes with one step but not with chains |
| Generation speed | Tokens per second; left out when no model reported tokens |
| Time per task | One dot per run, hollow when the run failed; the tick is the median. A long tail to the right means some tasks make the model loop |
| Where models fail | Rows are tasks, columns are models. Empty cells passed every time; the darker the cell, the more often it failed; the number is passed runs out of all |

Every chart has its numbers in the tables below it, and hovering a bar, dot or cell shows its value.

## Your own tasks

```
bench.init my-tasks.json
bench.run qwen3:8b --tasks my-tasks.json
```

`bench.init` writes four examples to start from. A tasks file looks like this:

```json
{
  "name": "my-tasks",
  "tasks": [
    {
      "id": "tokyo-time",
      "goal": "What time is it in Tokyo right now?",
      "steps": [
        { "action": "time.now", "args": [ { "has": "Tokyo" } ] }
      ],
      "stubs": { "time.now": "23-12-2026 18:30 UTC+09:00" },
      "answer": { "has": "18:30" }
    }
  ]
}
```

| Field | Meaning |
|---|---|
| `name` | Name of the task set in reports. Without it the file name is used |
| `id` | Short unique name of the task |
| `goal` | What the user asks, in any language |
| `steps` | The actions the model must call, in this order, one check per argument. Leave `steps` out to allow any actions and check only the answer; `[]` means the model must answer without actions |
| `optional: true` | On a step: the model may skip it |
| `stubs` | What an action returns instead of running. Actions without a stub return `Done.` |
| `answer` | Checks on the model's final reply: one check, or a list where all must hold |
| `hard: true` | Count the task as hard. Ids starting with `hard-` are hard too |

A task needs `steps`, `answer` or both.

### Checks

Checks work for arguments and for answers, and ignore upper and lower case.

| Check | Passes when the text |
|---|---|
| `{"is": "Prague"}` | equals `Prague` (spaces around it are ignored) |
| `{"has": "rain"}` or `{"has": ["Lviv", "5"]}` | contains every part |
| `{"oneOf": ["C", "F"]}` | equals one of them |
| `{"matches": "\\b391\\b"}` | matches the regular expression somewhere |
| `{"not": {"has": "error"}}` | does not pass the inner check |
| `{"any": true}` | is not empty |
| `{"maybe": {"is": "M"}}` | is left out, or passes the inner check (arguments only) |

### Stubs

| Stub | Returns |
|---|---|
| `"Sunny, +20 °C"` | Always this text |
| `{"template": "{0}: +5 °C, cloudy"}` | The text with `{0}`, `{1}`… replaced by the arguments |
| `{"cases": [{"has": "lviv", "then": "+5 °C"}, {"is": "kyiv", "then": "+3 °C"}], "else": "Unknown city"}` | The first case that matches the first argument, otherwise `else` |

Before any model starts, the file is checked: invalid JSON names the line, a wrong field names the task, step and argument, and an action that does not exist (a typo such as `weather.cty`) stops the run with the list of unknown names. Files up to 5 MB are accepted.

## Comparing runs

```
bench.compare
```

```
Compare 20261222-235403 (agent, 30 tasks × 1) → 20261223-005724 (agent, 30 tasks × 1)

Model      Accuracy          Median                  p95                       Tok/s                 Out/task
qwen3:8b   83% → 80%  -3 ✗   6.7 s → 5.9 s  -0.8 ✓   12.1 s → 11.1 s  -1.0 ✓   21.3 → 23.9  +2.6 ✓   121 → 118  -4
✓ better, ✗ worse, = no change

qwen3:8b worse on: password-hash 1/1 → 0/1

With 30 tasks one run is worth 3.3 points of accuracy; a change of a few runs can be chance. Use --runs 3 or more to tell real changes from chance.
```

Only tasks with the same id and models with the same name are compared. The example above is the same model on the same tasks twice: one task flipped, which is why a difference of one or two runs is not yet a result. Use `--runs 3` or more, and look at which tasks moved, not only at the total.

## Where runs are saved

`~/.multiclia/bench` by default. `bench.folder ~/Documents/bench` saves new runs there; `bench.folder default` goes back. Runs already saved stay where they are, and `bench.list` and `bench.compare` look only in the current folder.

## Limits

- Up to 8 models and 1–20 runs per task in one `bench.run`.
- The actions are stubbed, so bench measures choosing actions and arguments and writing the answer, not what the real tools return.
- Results depend on the prompt: the built-in tasks use the same list of actions as `ai.ask`, so adding or renaming an action can move a model's score by a few tasks.
