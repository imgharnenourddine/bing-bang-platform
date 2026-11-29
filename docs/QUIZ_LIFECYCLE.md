# Quiz lifecycle and timing (F06.3)

```mermaid
stateDiagram-v2
    DRAFT --> OPEN: start
    OPEN --> QUESTION_ACTIVE: open first
    QUESTION_ACTIVE --> QUESTION_CLOSED: close or expire
    QUESTION_CLOSED --> QUESTION_ACTIVE: automatic next
    QUESTION_CLOSED --> FINISHED: automatic finish
```

ADMIN mutations use the shared HTTP session and CSRF. Start/open accept `{"expectedVersion":0}`; close/next/finish accept `{"expectedQuestionId":"<uuid>","expectedVersion":1}`. Each returns the authoritative administrator state with lifecycle version, current question metadata, opening, deadline and closing instants, server time, next-question availability and allowed actions. Retrieve a new version after each transition. A stale ID/version or invalid state returns 409. No operation accepts a client-provided deadline or arbitrary next question.

| Method | Endpoint | Meaning |
| --- | --- | --- |
| POST | `/api/admin/quiz/start` | Revalidate readiness under lock and enter OPEN |
| POST | `/api/admin/quiz/questions/open` | Open the first question |
| POST | `/api/admin/quiz/questions/close` | Close the expected question only after its deadline |
| POST | `/api/admin/quiz/questions/next` | Open the next ordered question after closure |
| POST | `/api/admin/quiz/finish` | Finish only after the last question closes |
| GET | `/api/admin/quiz/status` | Administrator state |
| GET | `/api/quiz/status` | PARTICIPANT-only safe state |

The participant DTO contains only the current question and ordered option IDs/text while active; it never contains correct flags, future question text or other participants' answers. It returns no correction after close. Admin preparation endpoints remain ADMIN-only. Security configuration denies everything else by default.

Opening stores UTC instants from the server Clock; the persisted deadline is `openedAt + durationSeconds`. `app.quiz.expiry-poll-ms` defaults to 1000 ms and `app.quiz.expiry-initial-delay-ms` defaults to 0. A shared Spring scheduled task scans persisted expired sessions, rechecks the session row and question UUID under a pessimistic write lock, and closes exactly once. Delayed expiration records the original deadline as the cutoff. An administrator cannot close a question before its persisted deadline; an early request returns 409 `QUESTION_STILL_ACTIVE`. After closing, the scheduler opens the next question in position order, or finishes the quiz after the last question. A manually closed or previously closed question is also advanced on the next scheduler pass. On restart the same scan reconciles an expired or closed persisted question; unexpired deadlines are not restarted. The next question receives its full configured duration from the time it is opened, including after delayed recovery. Close and subsequent transition are committed together on an automatic expiry, with after-commit events for both. The existing manual next and finish endpoints remain available for compatibility, subject to the same version and state checks. Multi-instance closing is serialized by PostgreSQL, but the existing simple message broker remains single-instance.

V8 adds `question_closed_at` and `quiz_question_timings` so each opened question retains opening, deadline and closing times. The new session CHECK is `NOT VALID` to preserve pre-V8 historical rows whose close time was never stored; PostgreSQL still checks new or updated rows. No old close time is invented. An active pre-V8 question is added to timing history using its persisted timestamps when closed. Legacy already-closed questions may have no historical cutoff. Operators should review legacy rows before validating the new constraint. Neither V7 nor earlier migrations were modified.

Question editing and lifecycle transitions lock the same session row; the F06.2 lock path now refreshes the managed entity after locking to avoid stale first-level cache state. The F06.4 answer transaction takes a shared lock (`findByIdForAnswer`), re-reads the active question and persisted deadline after acquiring the lock, uses a trusted server acceptance time **strictly before** the deadline, and inserts under the existing uniqueness constraint before releasing the lock. A concurrent exclusive closing transition must wait for admitted answer transactions. Align clocks on all application instances and verify the database/clock boundary in integration tests. Clock is injected for deterministic tests; it is server time, not a client-provided timestamp.

Participant answer submission and fixed scoring are implemented in F06.4; administrator leaderboard and personal results are implemented in F06.5; F06.6 publishes non-sensitive lifecycle events after commit for both scheduler and REST transitions. Maven, V8 execution, Hibernate schema validation, PostgreSQL races, restart recovery and live HTTP/security behavior remain unverified until run in an integration environment.


F06.4 answer and feedback endpoints use the existing lifecycle timing records and role boundaries. See [QUIZ_ANSWER_AND_SCORING.md](QUIZ_ANSWER_AND_SCORING.md).


F06.5 exposes final results only after FINISHED. See [QUIZ_RESULTS_AND_LEADERBOARD.md](QUIZ_RESULTS_AND_LEADERBOARD.md).


F06.6 publishes committed lifecycle invalidations including persisted revisions and deadlines, including scheduler closures. See [QUIZ_REALTIME_SYNCHRONIZATION.md](QUIZ_REALTIME_SYNCHRONIZATION.md).

## Pause, resume and completed attempts (V9)

ADMIN may call `POST /api/admin/quiz/pause` or `/api/admin/quiz/resume` with `{ "expectedVersion": n }` while a question is active. Pause takes the session write lock before the deadline, rejects new answers, and persists `pausedAt`. Existing accepted answers remain idempotently recoverable. Resume retains the remaining duration, updates the persisted question deadline and timing record in the same transaction, and broadcasts an after-commit invalidation. A paused question cannot expire or be closed. An expired question cannot be paused. Clocks are server-owned.

`POST /api/admin/quiz/reset` with the current version archives a started or completed attempt and creates a new DRAFT quiz with copied questions and options under new IDs. Reset during a running or paused question stops the current attempt; its answers and timing remain preserved and the administrator history labels it INTERRUPTED. Previous answers and awards are preserved. `GET /api/admin/quiz/attempts` lists archived completed and interrupted attempts; `GET /api/admin/quiz/attempts/{id}/leaderboard` retrieves an archived leaderboard for ADMIN only. Interrupted rankings include only questions that were opened. Participant endpoints continue to expose only the current attempt. Reset does not start the new attempt. V9 requires coordinated Flyway deployment; never change a previously applied migration.

V10 changes the active-session uniqueness index so an archived interrupted attempt does not prevent the next quiz from starting. Answers and timings remain attached to the original attempt.
