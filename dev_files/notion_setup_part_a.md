# Notion setup for the time tracker (Part A)

This is the work for the UduTech Claude account. It prepares the Notion side so that a personal Android time tracker app can start, stop and log time on to-do tasks. The app side is built separately, later. The second file in this folder, "Full design", is background only.

## Goal

From a task page in the To-do database, a person can press Start or Stop, choose which activity the time belongs to, and see every session and the total time on the task.

The activity is decided by the app like this:

- `STT Activity` is filled in on the task: use that one.
- Otherwise `Estimate (Mins.)` is more than 25: `🪨☁️ UduTech - Desk Time: Rocks`
- Otherwise `Estimate (Mins.)` is 25 or less: `⏳☁️ UduTech - Desk Time: Pebbles`
- Both are empty: the timer must not start, and the person is told an estimate is needed.

## Rules

- Do not rename, change or delete existing properties, views, automations or pages. Only add.
- Work in a test copy first (step 2). Do not touch the real To-do database until the person has checked the copy and said yes.
- Never write the integration token or a webhook URL into these files, a Notion page or a chat. This folder is readable by anyone with the link.
- If a step is not possible with the tools or permissions available, say so and give the person exact clicks for it. Do not replace it with something different without asking.

## Steps

### 1. Read, change nothing

Find the To-do database. If more than one could be meant, ask. Write down its exact property names and types, the exact name of `Estimate (Mins.)` and its type, and the property and value that mark a task as done. Check for names that clash with the new ones below.

### 2. Make the test copy

Make a new, empty database named "To-do (STT test)" with the same properties that matter here: title, `Estimate (Mins.)` and the status or done property. Add three made-up tasks: estimate 60, estimate 15, and no estimate. Do not duplicate the real database: that would copy company tasks and could trigger automations.

### 3. Create "STT Activities"

| Property | Type |
|---|---|
| `Name` | title |
| `STT id` | number |
| `Archived` | checkbox |

Add two rows now, copied exactly, with `STT id` empty: `🪨☁️ UduTech - Desk Time: Rocks` and `⏳☁️ UduTech - Desk Time: Pebbles`. The app fills in the ids and adds the rest.

### 4. Create "STT Sessions"

| Property | Type |
|---|---|
| `Name` | title |
| `Task` | two-way relation to the To-do database, limit 1 page |
| `Activity` | relation to STT Activities, limit 1 page |
| `Start` | date with time |
| `End` | date with time |
| `Minutes` | number |
| `Pomodoros` | number |
| `STT id` | text |

A relation can only point to one database. In the test, `Task` points to "To-do (STT test)". It is pointed to the real one in step 8.

### 5. Add to the test To-do database

| Property | Type | Filled in by |
|---|---|---|
| `STT Activity` | relation to STT Activities, limit 1 page | person or app, empty means by estimate |
| `Timer request` | select: Start, Stop | buttons, cleared by the app |
| `Timer status` | select: Running, Paused, Stopped, Needs estimate | app |
| `Sessions` | relation, the other side of `Task` in STT Sessions | app |
| `Time spent (mins.)` | rollup of `Sessions`, sum of `Minutes` | Notion |
| `Pomodoros done` | rollup of `Sessions`, sum of `Pomodoros` | Notion |

### 6. Add the buttons

These most likely have to be made in Notion itself, in a browser, not through the API or a connector.

- `Start timer`: edit property `Timer request` to Start. If Notion allows a condition, with both `Estimate (Mins.)` and `STT Activity` empty it should set `Timer status` to Needs estimate instead.
- `Stop timer`: edit property `Timer request` to Stop.

Do **not** add the "Send webhook" action yet. The person creates the webhook URL later, on their phone, and pastes it into the button. Do check whether the action is offered on this plan, and report it.

### 7. Internal integration

This needs the person, and possibly a workspace admin. Guide them to create an internal integration named "Simple Time Tracker" with read, update and insert content rights and no user information. For now connect it only to "To-do (STT test)", STT Activities and STT Sessions. The person keeps the token in a password manager and later types it into the app. Do not ask to see it.

### 8. Real database, only after the person says yes

Repeat steps 5 and 6 on the real To-do database, point `Task` to it, delete the test sessions, and connect the integration to it. Do this only when the app has been tried with the test copy.

## Check it

- Add one session of 25 minutes and 1 pomodoro to a test task by hand. `Time spent (mins.)` shows 25 and `Pomodoros done` shows 1. Then delete it.
- Press both buttons on a test task and check `Timer request`.
- Press `Start timer` on the task without an estimate and report what happens.

## Report back

Reply in the chat with this, so that the person can paste it to the app side:

1. Id and data source id of: real To-do database, To-do (STT test), STT Activities, STT Sessions.
2. Exact name and type of every property the app uses, including title, estimate and done.
3. Which value or values mean that a task is done.
4. Is the "Send webhook" action available in buttons? Can buttons have conditions?
5. Can the person create an internal integration, or does an admin have to approve it?
6. Anything skipped or done differently, and why.

No token and no webhook URL in the report.
