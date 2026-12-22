# API keys

Two tools use an API key. Everything else in MultiCLIA, including the AI assistant, works without keys.

| Key | Tool | Without it |
|---|---|---|
| `OPEN_WEATHER_API_KEY` | `weather.city` | Weather says the key is not set |
| `DEEPL_API_KEY` | `translate.text` | Translation uses your local AI model, if one is connected |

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

## DeepL

1. Sign up at [deepl.com/pro-api](https://www.deepl.com/pro-api). The free plan is enough.
2. Copy the key from your account.
3. Add it to `.env` and try `translate.text "good morning" DE`.

## AI models

The AI assistant needs no key. It runs a command-line tool you are already signed in to, such as `claude -p`, or talks to a local Ollama server. See the [AI section of the README](../README.md#ai).
