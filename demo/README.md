# Demo

> **For:** evaluators · **Answers:** what the demo videos show and how to record them

Local folder for demo videos. The video files are ignored by git (`.gitignore`): videos are never committed, only kept next to the code for a demo.

## e2e-demo.mp4

A 90-second video of one complete, passing run of the E2E suite (E2E-1 to E2E-9, light resource profile, 2026-11-24). It is a **replay at accelerated speed of the real recorded run**, not a live screen recording: build and wait times are shortened, and the clock on screen shows the real elapsed time. The first screen has the machine specs; the last has the result of each test. The 5000 events/s load test (NF-5) was not part of the run.

The file is only in the working tree where it was copied, because git ignores it. To make a new one, record a run and build the video with the tools described in [`docs/STATUS.md`](../docs/STATUS.md) (they live outside the repository, in `~/projects/e2e-demo-tools`):

```sh
~/projects/e2e-demo-tools/run-e2e.sh                 # records the run (set TESTS to choose the classes, REPO to the worktree)
node ~/projects/e2e-demo-tools/make-video.js <demo-dir> e2e/target/failsafe-reports <output-base> ~/projects/e2e-demo-tools/specs.json
```

Keep the load low: run one class at a time on a busy machine (see `e2e/README.md`).
