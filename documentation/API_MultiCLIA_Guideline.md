# API keys

Three tools can use an API key. All of them work without one, and so does everything else in MultiCLIA, including the AI assistant.

| Key | Tool | Without it |
|---|---|---|
| `OPEN_WEATHER_API_KEY` | `weather.city` | Weather comes from [wttr.in](https://wttr.in), which needs no key |
| `DEEPL_API_KEY` | `translate.text` | Translation uses your local AI model, if one is connected |
| `OLLAMA_API_KEY` | `web.search` | Search goes to DuckDuckGo, which often blocks automated searches |

## Where keys go

The easiest way: open `settings`, type `api` and answer the questions. MultiCLIA saves the key for you.

Or put the keys into `~/.multiclia/.env` yourself (`%USERPROFILE%\.multiclia\.env` on Windows, or the folder in `MULTICLIA_HOME`):

```
OPEN_WEATHER_API_KEY=your-key
DEEPL_API_KEY=your-key
```

`settings` → `api` also shows which keys it found and where the file is. When MultiCLIA writes the file on macOS or Linux, it makes it readable only by you.

Upgrading from 5.1 or earlier: the first time you start MultiCLIA from the folder that has your old `.env` and `config.json`, they are copied to `~/.multiclia`.

## OpenWeather

1. Sign up at [openweathermap.org](https://openweathermap.org).
2. Open **API keys** in your account and copy the default key, or create a new one.
3. Add it to `.env` and try `weather.city London`.

A new key can take a few hours to start working. Until then OpenWeather rejects it, and MultiCLIA says so.

Which source is used depends on `weather.source` (or **weather → source**):

| Source | Uses |
|---|---|
| `auto` (default) | OpenWeather when the key is set, wttr.in when it is not |
| `openweather` | Always OpenWeather; without the key, weather asks for it |
| `wttr` | Always wttr.in, even when the key is set |

Every answer names its source and the place it found, such as `(Mala Strana, Czech Republic, via wttr.in)`. wttr.in is a free service run by one person: it can be busy, and for a name it does not know it may answer with a nearby place, so check the place in the answer.

## Ollama web search

1. Sign in or sign up at [ollama.com](https://ollama.com). A free account is enough.
2. Open [ollama.com/settings/keys](https://ollama.com/settings/keys) and create a key.
3. Add it to `.env` as `OLLAMA_API_KEY` and try `web.search java 25 release notes`.

The key is only for search on ollama.com. Local models in Ollama do not need it, and MultiCLIA sends it nowhere else. The free plan has a search limit that Ollama does not publish; when it is reached, MultiCLIA says so.

Which source is used depends on `web.source` (or **web** → `source`):

| Source | Uses |
|---|---|
| `auto` (default) | Ollama web search when the key is set, DuckDuckGo when it is not |
| `ollama` | Always Ollama; without the key, search asks for it |
| `duckduckgo` | Always DuckDuckGo, even when the key is set |

DuckDuckGo has no API for programs: MultiCLIA reads its plain HTML page, and DuckDuckGo often answers automated searches with a bot check instead of results. MultiCLIA then says it was blocked; wait a few minutes or add the Ollama key. Search results are titles, links and short texts; the AI reads a whole page with `web.read`.

## DeepL

1. Sign up at [deepl.com/pro-api](https://www.deepl.com/pro-api). The free plan is enough.
2. Copy the key from your account.
3. Add it to `.env` and try `translate.text "good morning" DE`.

## AI models

The AI assistant needs no key. It runs a command-line tool you are already signed in to, such as `claude -p`, or talks to a local Ollama server. See the [AI section of the README](../README.md#ai).
