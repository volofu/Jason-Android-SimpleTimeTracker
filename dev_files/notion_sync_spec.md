# Notion task sync: design and handoff

Status: proposal, nothing here is built. Part A changes the UduTech Notion workspace and can be done by
the UduTech Claude account, which has the Notion connection. Part B is the Android app in this repository.

## What it should do

- Start and stop a pomodoro from a task page in the Notion To-do database.
- Time can be logged on a task. A task always has an activity. An activity does not need a task.
- The activity is chosen from `Estimate (Mins.)`, and can be changed to any activity on the Notion page:
  - more than 25: `🪨☁️ UduTech - Desk Time: Rocks`
  - 25 or less: `⏳☁️ UduTech - Desk Time: Pebbles`
  - empty: does not start, asks for a value
- A task can be created in Notion from an activity that was started without one. It takes that activity.
- Every session length and the total are visible on the task in both places.

## How it connects

```
Notion button "Start"
  1. sets `Timer request` = Start        (always works, the app reads it on its next sync)
  2. sends a webhook to MacroDroid       (makes it immediate)
       -> MacroDroid on the phone sends a broadcast to the app
            -> the app syncs now, starts the activity and the pomodoro, writes the result to Notion
```

The app talks to the Notion API directly with an internal integration token. There is no server.
It works from desktop Notion as well, the phone only has to be online.

Without the webhook the app still sees the request: within about 15 seconds while the pomodoro screen is opened, and
about every 15 minutes in the background (the Android minimum for periodic work). Requests older than 20 minutes are
cleared without being executed.

## Part A: Notion (UduTech account)

Exact steps, property names and the report to send back are in the separate file "Notion setup (Part A)"
(`notion_setup_part_a.md`). In short: databases STT Activities and STT Sessions, a few new properties and two buttons in
the To-do database, and an internal integration. All of it is tried in a test copy first.

**The token is entered in the app settings by hand, not sent in a chat.**

## Part B: Android app

Built, in the module `features/feature_notion` (client and sync) and `domain/task` (tasks and timer). Checked against
a fake Notion only, not against the real one yet.

- Storage: `tasks` table (notion page id, title, estimate, activity id, status, last edited) and a link from records
  to a task. Database migration, backup and restore include both.
- Settings: Notion token (encrypted, excluded from backup), database link, "Sync now", last sync result.
- Network permission. **The app has none today.** Nothing is sent before a token is entered.
- Client: query only pages edited since the last sync, follow pagination, respect rate limits and `Retry-After`.
- Outgoing changes go through a queue in the database, so sessions that end offline are sent later. Session `STT id`
  is checked before creating to not have duplicates after a retry.
- Conflicts: Notion owns the title, estimate, chosen activity and completion. The app owns time and sessions.
  Neither side overwrites what the other one owns.
- Pomodoro screen: current task under the activity name, a list of tasks with search, "Create a Notion task" for an
  activity without one.
- Desk mode rule stays: if there is an unexplained delay, start from Notion opens the question first.
- Switching tasks during a pomodoro ends one session and starts another, timer is not reset.

- If more than 5 tracked records disappear at once (data was cleared), sessions in Notion are kept. Otherwise a deleted
  record deletes its session.
- Connecting to another To-do database removes the tasks of the previous one from the app, tracked time stays.

## Part C: MacroDroid (phone)

Webhook trigger, then a broadcast `com.razeeman.util.simpletimetracker.ACTION_SYNC_NOTION` to the app. The webhook URL
works as a password: anyone who has it can ask the app to sync, so it carries no task data and the app reads
everything from Notion itself.

## Order of work

1. Part A in a test copy of the database.
2. App: token, reading of tasks and activities, starting a task from the app, writing sessions.
3. Start and stop from Notion, first by sync, then with the webhook.
4. Creating a task from an activity.
5. Move to the real database.

## To check before building

- Workspace admin allows internal integrations, and the plan includes webhook actions in buttons.
- Names above are assumptions except of `Estimate (Mins.)`, real ones should be read from the database.
- Whether titles of company tasks may be stored on a personal phone, and in the app backups.
