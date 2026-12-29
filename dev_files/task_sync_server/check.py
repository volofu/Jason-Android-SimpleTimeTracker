#!/usr/bin/env python3
"""Runs the checks from dev_files/task_sync_api.md against a task app.

    python3 check.py                       checks server.py from this folder
    python3 check.py ADDRESS TOKEN         checks another server, leaves a deleted test task there
"""
import json
import sys
import threading
import urllib.error
import urllib.request
import uuid

from server import create_server


class Client:
    def __init__(self, address, token):
        self.address = address.rstrip("/")
        self.token = token

    def call(self, path, body=None, token=None):
        request = urllib.request.Request(
            self.address + path,
            data=None if body is None else json.dumps(body).encode(),
            headers={"Authorization": "Bearer " + (token or self.token), "Content-Type": "application/json"},
        )
        try:
            with urllib.request.urlopen(request, timeout=10) as response:
                return response.status, json.load(response)
        except urllib.error.HTTPError as error:
            return error.code, error.read()

    def sync(self, cursor, tasks=(), sessions=(), results=()):
        status, answer = self.call("/stt/v1/sync", {
            "cursor": cursor, "tasks": list(tasks), "sessions": list(sessions), "commandResults": list(results),
            "timer": {"state": "stopped", "taskId": None, "activityId": None, "startedAt": None},
        })
        assert status == 200, "sync answered %s %s" % (status, answer)
        return answer


def check(name, value):
    print(("ok    " if value else "FAIL  ") + name)
    return bool(value)


def run(client):
    results = []
    task_id = str(uuid.uuid4())

    def task(title, time, **other):
        return dict({"id": task_id, "title": title, "estimateMinutes": 10, "activityId": None, "done": False,
                     "deleted": False, "editedAt": "2026-01-31T%sZ" % time}, **other)

    def find(answer):
        return next((it for it in answer["tasks"] if it["id"] == task_id), None)

    results.append(check("wrong token gives 401", client.call("/stt/v1/info", token="wrong")[0] == 401))
    status, info = client.call("/stt/v1/info")
    results.append(check("info has a name and the version", status == 200 and info["name"] and info["apiVersion"] == 1))

    first = client.sync(None, [task("First", "10:00:00")])
    results.append(check("first sync returns all tasks", find(client.sync(None))["title"] == "First"))
    again = client.sync(first["cursor"])
    results.append(check("nothing new after the cursor", not again["tasks"]))
    session = {"id": str(uuid.uuid4()), "taskId": task_id, "activityId": 1, "startedAt": "2026-01-31T09:00:00Z",
               "endedAt": "2026-01-31T09:25:00Z", "minutes": 25.0, "pomodoros": 1, "deleted": False}
    client.sync(first["cursor"], [task("First", "10:00:00")], [session])
    results.append(check("same request twice is fine",
                         client.sync(first["cursor"], [task("First", "10:00:00")], [session]) is not None))
    newer = client.sync(first["cursor"], [task("Second", "11:00:00.500")])
    results.append(check("later edit wins", find(client.sync(None))["title"] == "Second"))
    older = client.sync(newer["cursor"], [task("Old", "10:30:00")])
    results.append(check("earlier edit is ignored and the saved task is returned",
                         find(older) and find(older)["title"] == "Second"))
    client.sync(newer["cursor"], results=[{"id": "unknown", "result": "started"}])
    client.sync(newer["cursor"], [task("Second", "12:00:00", deleted=True)], [dict(session, deleted=True)])
    results.append(check("deleted task is returned as deleted", find(client.sync(newer["cursor"]))["deleted"] is True))
    status, _ = client.call("/stt/v1/sync", {"cursor": "not-a-cursor", "timer": None})
    results.append(check("unknown cursor gives 410", status == 410))
    return results


def run_example_only(client):
    """Commands are created by the task app itself, so only the example can be checked."""
    cursor = client.sync(None)["cursor"]
    _, created = client.call("/ui/task", {"title": "Call", "notes": "number 5"})
    client.call("/ui/command", {"type": "start", "taskId": created["id"]})
    answer = client.sync(cursor)
    command = answer["commands"][0]
    results = [check("task and command from the page are returned",
                     answer["tasks"][0]["title"] == "Call" and command["type"] == "start")]
    results.append(check("command is returned until the result", len(client.sync(answer["cursor"])["commands"]) == 1))
    done = client.sync(answer["cursor"], results=[{"id": command["id"], "result": "started"}])
    results.append(check("and never after that", not done["commands"]))
    client.sync(done["cursor"], [dict(answer["tasks"][0], done=True, editedAt="2099-01-01T00:00:00Z")])
    saved = client.call("/ui/state")[1]["tasks"][created["id"]]
    results.append(check("unknown field is kept", saved["notes"] == "number 5" and saved["done"]))
    return results


def main():
    if len(sys.argv) == 3:
        results = run(Client(sys.argv[1], sys.argv[2]))
    else:
        server = create_server(port=0, is_quiet=True)
        threading.Thread(target=server.serve_forever, daemon=True).start()
        client = Client("http://127.0.0.1:%d" % server.server_address[1], "dev-token")
        results = run(client) + run_example_only(client)
        server.shutdown()
    sys.exit(0 if all(results) else 1)


if __name__ == "__main__":
    main()
