# Orchestration

## Goal

Recover the next compensation command from a saga history.

## Decision

Replay a saga journal into an ordered stack of completed steps. A failure freezes forward progress and exposes one compensation at a time. Deduplicated event IDs and deterministic command keys let a dispatcher retry the pending action across restarts.

## Constraints

An offline replay and compensation planner. Persist journal records and dispatch commands with idempotent handlers in the calling system. Each POST supplies a complete saga history.

## Verification

Replay a partial workflow and verify the exact command that remains after compensation. Exercise both valid and malformed HTTP requests. Run [the checks](../src/test/java/dev/ranaut/EngineTest.java) with `bash verify.sh`. The optional `bash benchmark.sh` measures the full verification cycle, including tool startup and compilation where applicable.
