> **Source-Available Portfolio (All Rights Reserved)** — Source code is publicly visible solely for technical portfolio review and authorship verification (milkydev.xyz / Inflexus.world). Copying, compiling for deployment, running on third-party servers, redistribution, and AI/LLM-assisted adaptation are prohibited. [Full terms](https://inflexus.world/abuse).

<p align="center"><img src="assets/icon.png" width="128" height="128" alt="Twitch Live Announcer icon"></p>

<h1 align="center">Twitch Live Announcer</h1>

<p align="center">Bukkit plugin that watches a list of Twitch channels and announces the live ones in the game chat with clickable links. Works without API keys.</p>

<p align="center">
  <a href="https://github.com/milkycloud-dev/twitch-live-announcer/actions/workflows/build.yml"><img src="https://github.com/milkycloud-dev/twitch-live-announcer/actions/workflows/build.yml/badge.svg" alt="Build"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-proprietary-lightgrey" alt="License: proprietary"></a>
</p>

<p align="center"><a href="#english">English</a> | <a href="#русский">Русский</a></p>

<a id="english"></a>

## English

### Overview

Servers with partner streamers want players to know when a stream is on. The plugin checks the configured channels on a timer and posts one chat line with the live streamers. Names and a coloured button are clickable and open the stream. The line repeats while the stream is on and stops by itself when it ends.

### Features

- Any number of channels, each with its own display name and link.
- Two data sources:
  - **Helix**, the official Twitch API, one request for all channels. Needs a client id and secret.
  - **DecAPI**, a public endpoint, needs no keys. It makes one request per channel.
  - `auto` picks Helix when keys are set.
- An announcement right after a stream starts, then a repeat every `announce-interval-seconds`.
- Silence when nobody is online, if you want it.
- Message templates with `%name%`, `%names%` and `%click%`, `&` colour codes, hover text with the stream URL.
- Network calls run on an async thread; chat output runs on the main thread.

### Requirements

- Java 21
- Paper API 1.21 or a hybrid core based on it. Chat components use Adventure, which Spigot does not have.
- Outbound HTTPS from the server to `decapi.me`, or to `api.twitch.tv` and `id.twitch.tv`

### Configuration

| Key | Default | Meaning |
|---|---|---|
| `check-interval-seconds` | `90` | how often Twitch is polled, minimum 30 |
| `announce-interval-seconds` | `300` | how often the line repeats while someone is live, minimum 30 |
| `announce-only-when-players-online` | `true` | no announcements to an empty server |
| `announce-on-went-live` | `true` | announce right after a stream starts |
| `messages.*` | Russian texts | prefix, templates, button texts, colour and style, hover texts |
| `streamers[]` | one disabled example | `id`, `display-name`, `twitch-login`, `url`, `enabled` |
| `twitch.mode` | `auto` | `auto`, `helix` or `decapi` |
| `twitch.client-id`, `client-secret` | empty | Helix credentials |
| `twitch.timeout-ms` | `8000` | HTTP timeout, minimum 2000 |

### Commands and permissions

| Command | Permission | Effect |
|---|---|---|
| `/streamannounce status` (`/sa`, `/stream`) | `streamannounce.admin` (op) | source in use, intervals, live state of every channel |
| `/streamannounce check` | `streamannounce.admin` | check Twitch now and announce whoever is live |
| `/streamannounce reload` | `streamannounce.admin` | reload the config and restart the timers |

### Source history

The original source of 1.0.0 was lost. The code here is reconstructed from the release jar and compared with it method by method, including every string constant. Two findings:

- In the released jar the permission check `streamannounce.see` had been removed from the broadcast loop by patching the bytecode: the check was overwritten with `nop` instructions, and its string stayed in the constant pool. The reconstruction keeps the behaviour that was live: every online player receives announcements, and `streamannounce.see` is declared but not checked.
- The separator in the `status` output was an arrow and is now `|`.

### Known limitations

- `streamannounce.see` is not enforced, see above.
- In DecAPI mode a channel counts as live when the answer is not an "offline", "not found" or "error" text. A change in DecAPI wording can break detection.
- With several live streamers, the shared button opens the first stream; the others are in the tooltip and on the clickable names.
- JSON from Twitch is read with regular expressions, not a full parser.
- Default texts are in Russian.

### License

View only. See [LICENSE](LICENSE) and [upstream notices](NOTICE-PATCHES.md).


<a id="русский"></a>

## Русский

### Обзор

Серверам с партнёрскими стримерами важно, чтобы игроки знали, когда идёт эфир. Плагин по таймеру проверяет указанные каналы и пишет в чат одну строку со стримерами в эфире. Имена и цветная кнопка кликабельны и открывают стрим. Пока эфир идёт, строка повторяется, а после окончания пропадает сама.

### Возможности

- Любое число каналов, у каждого своё отображаемое имя и ссылка.
- Два источника данных:
  - **Helix**, официальный API Twitch, один запрос на все каналы. Нужны client id и secret.
  - **DecAPI**, публичный адрес без ключей, по запросу на канал.
  - Режим `auto` выбирает Helix, если ключи заданы.
- Анонс сразу после начала стрима, потом повтор каждые `announce-interval-seconds`.
- По желанию тишина, когда на сервере никого нет.
- Шаблоны сообщений с `%name%`, `%names%` и `%click%`, цвета через `&`, подсказка со ссылкой при наведении.
- Сетевые запросы идут в асинхронном потоке, вывод в чат на главном.

### Требования

- Java 21
- API Paper 1.21 или гибридное ядро на его основе. Сообщения собираются на Adventure, которого нет в Spigot.
- Исходящий HTTPS с сервера до `decapi.me` или до `api.twitch.tv` и `id.twitch.tv`

### Настройки

| Ключ | По умолчанию | Назначение |
|---|---|---|
| `check-interval-seconds` | `90` | как часто опрашивать Twitch, не меньше 30 |
| `announce-interval-seconds` | `300` | как часто повторять строку, пока кто-то в эфире, не меньше 30 |
| `announce-only-when-players-online` | `true` | не писать в пустой сервер |
| `announce-on-went-live` | `true` | анонс сразу после начала стрима |
| `messages.*` | тексты на русском | префикс, шаблоны, тексты кнопок, цвет и стиль, подсказки |
| `streamers[]` | один выключенный пример | `id`, `display-name`, `twitch-login`, `url`, `enabled` |
| `twitch.mode` | `auto` | `auto`, `helix` или `decapi` |
| `twitch.client-id`, `client-secret` | пусто | ключи Helix |
| `twitch.timeout-ms` | `8000` | таймаут HTTP, не меньше 2000 |

### Команды и права

| Команда | Право | Что делает |
|---|---|---|
| `/streamannounce status` (`/sa`, `/stream`) | `streamannounce.admin` (op) | текущий источник, интервалы, состояние каждого канала |
| `/streamannounce check` | `streamannounce.admin` | проверить Twitch сейчас и объявить тех, кто в эфире |
| `/streamannounce reload` | `streamannounce.admin` | перечитать конфиг и перезапустить таймеры |

### История исходников

Исходники версии 1.0.0 были утеряны. Код здесь восстановлен по jar релиза и сверен с ним по каждому методу, включая все строковые константы. Две находки:

- В выпущенном jar проверку права `streamannounce.see` в цикле рассылки убрали правкой байткода: проверку затёрли инструкциями `nop`, а её строка осталась в пуле констант. Восстановленный код сохраняет живое поведение: анонсы получают все игроки онлайн, а `streamannounce.see` объявлено, но не проверяется.
- Разделитель в выводе `status` был стрелкой, теперь это `|`.

### Известные ограничения

- `streamannounce.see` не проверяется, см. выше.
- В режиме DecAPI канал считается в эфире, если ответ не похож на «offline», «not found» или «error». Если DecAPI поменяет формулировки, распознавание сломается.
- Если в эфире несколько стримеров, общая кнопка открывает первый стрим. Остальные есть в подсказке и на кликабельных именах.
- JSON от Twitch разбирается регулярными выражениями, а не полноценным парсером.
- Тексты по умолчанию на русском.

### Лицензия

Только для ознакомления. См. [условия](LICENSE) и [права авторов исходных компонентов](NOTICE-PATCHES.md).
