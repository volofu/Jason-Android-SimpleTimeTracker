# Task sync API, version 1

How Simple Time Tracker (STT) and a task app keep the same tasks. The task app is the server, STT on the phone is the
client. Anything that implements the two endpoints below works with STT.

- Client: `features/feature_task_sync`.
- Working example of the server, with a small web page: `dev_files/task_sync_server/server.py`.

## What it gives

- Tasks can be created, edited, completed and deleted on both sides.
- A pomodoro on a task can be started and stopped from the task app.
- Any STT activity can be chosen for a task in the task app.
- The task app sees every session of a task, pomodoros, and what is tracked right now.
- STT works without the connection. Changes are sent when it is back.

Who owns what:

| Data | Edited by |
| --- | --- |
| Tasks | Both. The last edit of a task wins, as a whole task |
| Activities | STT |
| Sessions, timer | STT |
| Commands (start, stop) | Task app creates, STT executes |

## General

- The user enters an address and a token in STT: Pomodoro settings, "Task app". Paths below are added to the address,
  so `https://example.com/api` gives `https://example.com/api/stt/v1/info`.
- `https` is required. `http` works only in debug builds of STT, for `localhost` and private addresses.
- Every request has `Authorization: Bearer <token>`. The token gives full access to the tasks, so make it long and
  random, and allow to revoke it.
- Bodies are JSON in UTF-8. Names of fields are in camelCase. STT ignores fields that it does not know, and the server
  should do the same.
- Time is ISO 8601 with a time zone, STT sends UTC: `2026-01-31T09:30:00.123Z`.
- Ids of tasks, sessions and commands are texts, unique forever. Use UUID. Whoever creates a task gives it the id.
- Ids of activities are whole numbers, given by STT.

Errors: an HTTP status and `{"error": "text for the user"}`.

| Status | Meaning for STT |
| --- | --- |
| 401, 403 | Token is wrong, the user is asked to enter it again |
| 404, 405 | There is no task app at this address |
| 410 | Cursor is not known. STT forgets it, sends everything again and gets everything again |
| 429, 503 | Try again after `Retry-After` seconds. The request must not have been processed |
| other | Text is shown in the settings, STT tries again on the next sync |

## GET /stt/v1/info

Checks the address and the token.

```json
{"name": "My tasks", "apiVersion": 1}
```

`name` is shown in STT.

## POST /stt/v1/sync

STT sends its changes, the server answers with its own. It is one request for everything, so save it in one
transaction.

### Request

```json
{
  "cursor": "41",
  "activities": [
    {"id": 1, "name": "Deep work", "archived": false}
  ],
  "activityRule": {"minutes": 25, "overActivityId": 1, "upToActivityId": 2},
  "tasks": [
    {
      "id": "0b7e...", "title": "Prepare the report", "estimateMinutes": 60, "activityId": null,
      "done": false, "deleted": false, "editedAt": "2026-01-31T09:30:00.123Z"
    }
  ],
  "sessions": [
    {
      "id": "5c1d...", "taskId": "0b7e...", "activityId": 1,
      "startedAt": "2026-01-31T09:00:00Z", "endedAt": "2026-01-31T09:25:00Z",
      "minutes": 25.0, "pomodoros": 1, "deleted": false
    }
  ],
  "timer": {"state": "running", "taskId": "0b7e...", "activityId": 1, "startedAt": "2026-01-31T09:30:00Z"},
  "commandResults": [{"id": "9a2f...", "result": "started"}]
}
```

- `cursor`: the one from the last answer, `null` for the first sync.
- `activities`, `activityRule`: only when changed, otherwise they are absent. `activities` is the whole list, replace the
  saved one. Do not offer the archived ones, but keep their names for old sessions.
- `activityRule`: activity of a task without `activityId`. Estimate over `minutes` gives `overActivityId`, a smaller or
  equal one gives `upToActivityId`. Both can be `null`. Without an estimate and an activity a task can't be started.
- `tasks`: changed tasks. For each one, by `id`:
  - not known: create it;
  - `editedAt` is the same or later than the saved one: replace these fields, keep the fields that STT does not know;
  - `editedAt` is earlier: ignore it, and return the saved task in the answer.
- `sessions`: create or replace by `id`, or remove if `deleted`. The same session can come many times. Do not reject a
  session of a task that is not known.
- `timer`: always there, replaces the saved one.
  - `running`: activity is tracked. `taskId` is `null` if it is an activity without a task.
  - `paused`: `taskId` is the task that will be continued, `activityId` is what the pause is spent on, can be `null`.
  - `stopped`: nothing is tracked, everything else is `null`.
- `commandResults`: these commands are finished, do not return them again. Ignore unknown ids.

At most 500 tasks and 500 sessions come in one request, the rest comes in the next one right after it.

### Answer

```json
{
  "cursor": "42",
  "now": "2026-01-31T09:31:00Z",
  "tasks": [
    {
      "id": "77aa...", "title": "Reply to a client", "estimateMinutes": 10, "activityId": null,
      "done": false, "deleted": false, "editedAt": "2026-01-31T09:30:40Z"
    }
  ],
  "commands": [
    {"id": "9a2f...", "type": "start", "taskId": "77aa...", "createdAt": "2026-01-31T09:30:50Z"}
  ],
  "hasMore": false
}
```

- `cursor`: any text, required. With it the server knows later what STT has already seen. A number that grows with
  every change is the simplest one. Do not use a clock: two changes can have the same time.
- `now`: time of the server, to find the age of commands.
- `tasks`: everything that changed after the received cursor, every task if it was `null`. With `deleted: true` only `id`
  and `editedAt` are needed. Keep deleted tasks as marked, otherwise STT does not learn about it. Tasks that have just
  come in this request can be returned too.
- `commands`: all that do not have a result yet, in every answer.
- `hasMore`: optional, `true` if not everything fits, STT asks again right away.

`title` and `editedAt` are required. If something is wrong, STT saves nothing from the answer and shows what is wrong.

When a task is edited in the task app, set `editedAt` to the current time. Changes of fields that STT does not know (for
example a description) should not change it.

## Commands

`start` starts the activity of the task and a pomodoro. If a pomodoro is already going, it is not restarted, only the
task changes. `stop` stops the timer, but only if this task is running or paused.

Send a new command with a new id for each press. STT executes each id once.

| Result | Meaning |
| --- | --- |
| `started`, `stopped` | Done |
| `needs_activity` | Task has no estimate and no activity. Ask for one of them and send a new command |
| `needs_delay_reason` | STT waits for the user to say what the time before was spent on, then starts by itself |
| `not_running` | Nothing to stop |
| `not_found` | No such task in STT |
| `superseded` | A later command came at the same time |
| `expired` | Older than 20 minutes |
| `unsupported` | Unknown `type` |
| `failed` | Something went wrong in STT |

Show `timer` as the state of tasks, not the results: the timer can be changed on the phone at any time.

## When STT syncs

- Every 5 seconds while the Pomodoro screen is opened.
- Right after something is started, stopped or edited in STT.
- About every 15 minutes in the background, Android does not allow it more often.
- When some app on the phone sends the broadcast `com.razeeman.util.simpletimetracker.ACTION_SYNC_TASKS` to the
  package of STT. With an automation app that receives a webhook, commands work immediately while STT is closed. The
  broadcast has no data, STT reads everything from the server.

## Checks for a new server

1. A wrong token gives 401, `info` with the right one gives the name.
2. `cursor: null` returns all tasks, the returned cursor returns only newer changes.
3. The same request sent twice changes nothing the second time.
4. An older `editedAt` does not replace a newer task, and the newer one is in the answer.
5. A field that STT does not know is still there after STT edits the task.
6. A deleted task is returned as `deleted`.
7. A command is returned until its result comes, and never after that.
8. After the server data is lost, an old cursor gives 410.
