# Demo videos

**English** · [Português](README.pt-BR.md) · [Español](README.es.md)

> **For:** evaluators · **Answers:** what the demo videos show and how to record them

Scripts that record short, captioned videos of the pipeline for someone who only watches: one video per component and one of the whole system. The published videos are committed in [`videos/`](videos/); the working outputs of a recording (`out/`) are ignored by git.

## The videos

The committed videos were recorded on 2026-11-29. Click a file to watch it.

| # | Video | Command | What it shows |
|---|-------|---------|---------------|
| 1 | [`01-generator.mp4`](videos/01-generator.mp4) | `demo/record.sh generator` | Events published to `game-events`: every user starts with `init`, keyed by user id, steady rate, JSON progress logs |
| 2 | [`02-normalizer.mp4`](videos/02-normalizer.mp4) | `demo/record.sh normalizer` | Hand-written valid and dirty events: `country_name` added, upper-case, number id to string; `schema-invalid`, `unmapped-id` and `malformed` events on `game-events-unknown` with their `reason` header |
| 3 | [`03-batch.mp4`](videos/03-batch.mp4) | `demo/record.sh batch` | The daily Spark job on known input: distinct users by country and platform equal to the hand computation, and a day with no events |
| 4 | [`04-streaming.mp4`](videos/04-streaming.mp4) | `demo/record.sh streaming` | The per-minute job on known input: purchases, revenue, distinct users, revenue and matches by country; a user with no `init` has no country row; a late event is dropped |
| 5 | [`05-system.mp4`](videos/05-system.mp4) | `demo/record.sh system` | Everything at once with the generator as the only source; container resource use; the normalizer and the streaming job killed and restarted (clean + unknown equals raw); the daily batch of today |

`demo/record.sh` with no argument records all five, one after the other. Each video opens with a title card (what the component does, where it is in the data flow) and the specs of the machine that ran it, and closes with a summary.

## What is real and what is not

The commands really run on a real Docker Compose stack, and every line in the video is output of those commands (Kafka messages, Parquet rows read with DuckDB, container stats). It is not a screen recording: the output is recorded with timestamps in a cast file (`demo/out/<name>.cast.tsv`) and replayed in a page rendered to video, so waits are shortened and each block is held long enough to read. The clock on screen shows the **real** elapsed time. Only the captions (what to look at, and the hand-computed expected values for the known input) are written by hand.

Scale is small on purpose (the laptop it was made on is easily overloaded): 3 partitions, 20 events/s (50 in video 5), the light CPU and memory caps of the E2E suite, one stack at a time, removed with its volumes at the end of each scenario. The 5000 events/s target is **not** shown. In video 5 the streaming watermark is 20 s instead of 120 s so the first rows show up within minutes; the title card says so.

## Make them

Needs Docker with the compose plugin, Node 18+ and `ffmpeg`, plus the module jars (the images are built from them). The script installs Playwright into `demo/node_modules` (ignored by git). The Parquet files are read with the `duckdb/duckdb` image, pulled on first use.

```sh
mvn -B package -DskipTests      # builds the module jars
demo/record.sh                  # all videos, into demo/out/<scenario>.mp4 (and .webm)
demo/record.sh normalizer       # or one: generator | normalizer | batch | streaming | system
cp demo/out/*.mp4 demo/videos/  # to publish a new recording: replace the committed videos
```

Keep the load low: do not run other heavy containers meanwhile.

## Files

| Path | Role |
|------|------|
| `record.sh` | Entry point: checks tools and jars, runs a scenario, renders its video |
| `scenarios/*.sh` | One script per video: titles, captions and the real commands |
| `lib/cast.sh` | Helpers: light profile, stack up and down, Kafka producer and consumer, DuckDB over the Parquet volume, cast records |
| `render.js`, `page.html` | Turn a cast into a video (Playwright and `ffmpeg`) |
| `data/` | The known input: the same events and hand-computed results as `e2e/` (`KnownScenario`) |
| `videos/` | The published videos (`.mp4`), committed |
| `out/` | Casts, logs and videos of the last recording (ignored by git) |

## Older video

`e2e-demo.mp4` (if present in your copy) is a 90-second replay of one passing run of the E2E suite, made with tools outside the repository (`~/projects/e2e-demo-tools`, see [`docs/STATUS.md`](../docs/STATUS.md)). The scripts above do not replace it: they show the components themselves.
