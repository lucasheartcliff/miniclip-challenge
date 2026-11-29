# ADR 0021: The batch job overwrites only the computed day (dynamic partition overwrite)

**English** · [Português](0021-batch-dynamic-partition-overwrite.pt-BR.md) · [Español](0021-batch-dynamic-partition-overwrite.es.md)

- Status: accepted
- Issue: #10, #13

## Context

ADR 0012 says a rerun replaces the day it computes. The job writes with `SaveMode.Overwrite` and `partitionBy("day")`. With Spark's default partition overwrite mode (`static`), `Overwrite` deletes the whole output folder first, which would erase every other day.

## Decision

The session sets `spark.sql.sources.partitionOverwriteMode=dynamic` (`BatchJob.session`). Only the partitions present in the new result are replaced, so a rerun of a day never duplicates rows and never touches another day. A day with no `init` events produces an empty result and therefore replaces nothing.

## Consequences

- Rerunning is safe and idempotent (IT-B-2, IT-B-3).
- If the day produces no rows, a previous partition for that day is left as it was; it is not cleared.
- The setting is on the session, so any other write in the same session would also be dynamic.

## Alternatives considered

- Write to a path per day and swap folders: more code and a window in which the day is missing.
- Delete the day's folder by hand before writing: not atomic with the write and needs file-system code.
- Append and deduplicate on read: leaves duplicates on disk for every reader to handle.
