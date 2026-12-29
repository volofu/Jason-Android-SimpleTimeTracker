#!/usr/bin/env python3
"""Example of a task app for Simple Time Tracker, see dev_files/task_sync_api.md.

For tests only: one user, no https. Needs nothing except Python 3.8 or later.

    python3 server.py                 http://localhost:8787, http://10.0.2.2:8787 from an emulator
    python3 server.py --file my.json  keeps the data between runs
"""
import argparse
import hmac
import json
import os
import threading
import uuid
from datetime import datetime, timezone
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

DEFAULT_TOKEN = "dev-token"
TASK_FIELDS = ("title", "estimateMinutes", "activityId", "done", "deleted", "editedAt")
MAX_BODY = 10 * 1024 * 1024


class ApiError(Exception):
    def __init__(self, status, text):
        super().__init__(text)
        self.status = status
        self.text = text


def now_text():
    return datetime.now(timezone.utc).isoformat(timespec="milliseconds").replace("+00:00", "Z")


def parse_time(text):
    # Older Python versions read only 3 or 6 digits of a fraction.
    try:
        clean = text.replace("Z", "+00:00")
        head, dot, tail = clean.partition(".")
        if dot:
            digits = tail.split("+")[0].split("-")[0]
            clean = head + "." + digits[:6].ljust(6, "0") + tail[len(digits):]
        result = datetime.fromisoformat(clean)
    except (AttributeError, ValueError):
        raise ApiError(400, "Wrong time: %s" % text)
    if result.tzinfo is None:
        raise ApiError(400, "Time without a zone: %s" % text)
    return result


class Store:
    def __init__(self, path=None):
        self.lock = threading.Lock()
        self.path = path
        self.data = {
            # Cursor of other data is rejected.
            "storeId": uuid.uuid4().hex[:8],
            "version": 0,
            "tasks": {},
            "sessions": {},
            "activities": [],
            "activityRule": None,
            "timer": None,
            "commands": [],
        }
        if path and os.path.exists(path):
            with open(path, encoding="utf-8") as file:
                self.data = json.load(file)

    def save(self):
        if not self.path:
            return
        temp = self.path + ".tmp"
        with open(temp, "w", encoding="utf-8") as file:
            json.dump(self.data, file, ensure_ascii=False, indent=1)
        os.replace(temp, self.path)

    def put_task(self, task_id, fields):
        self.data["version"] += 1
        task = self.data["tasks"].setdefault(
            task_id,
            {"id": task_id, "title": "", "estimateMinutes": None, "activityId": None, "done": False, "deleted": False},
        )
        task.update(fields)
        task["version"] = self.data["version"]
        return task

    # For the phone.

    def sync(self, body):
        with self.lock:
            since = self.parse_cursor(body.get("cursor"))
            # Everything is checked first: either the whole request is saved or nothing.
            for task in body.get("tasks", []):
                parse_time(task["editedAt"])

            returned = set()
            for task in body.get("tasks", []):
                saved = self.data["tasks"].get(task["id"])
                if saved and parse_time(task["editedAt"]) < parse_time(saved["editedAt"]):
                    returned.add(task["id"])
                    continue
                fields = {key: task[key] for key in TASK_FIELDS if key in task}
                if not saved or any(saved.get(key) != value for key, value in fields.items()):
                    self.put_task(task["id"], fields)
            for session in body.get("sessions", []):
                if session.get("deleted"):
                    self.data["sessions"].pop(session["id"], None)
                else:
                    self.data["sessions"][session["id"]] = session
            for key in ("activities", "activityRule", "timer"):
                if key in body:
                    self.data[key] = body[key]
            for item in body.get("commandResults", []):
                for command in self.data["commands"]:
                    if command["id"] == item["id"]:
                        command["result"] = item["result"]
            self.data["commands"] = self.data["commands"][-100:]
            self.data["lastSync"] = now_text()
            self.save()

            return {
                "cursor": "%s:%d" % (self.data["storeId"], self.data["version"]),
                "now": now_text(),
                "tasks": [
                    {key: task.get(key) for key in ("id",) + TASK_FIELDS}
                    for task in self.data["tasks"].values()
                    if task["version"] > since or task["id"] in returned
                ],
                "commands": [
                    {key: command[key] for key in ("id", "type", "taskId", "createdAt")}
                    for command in self.data["commands"]
                    if "result" not in command
                ],
                "hasMore": False,
            }

    def parse_cursor(self, cursor):
        if cursor is None:
            return 0
        store_id, _, version = str(cursor).partition(":")
        if store_id != self.data["storeId"] or not version.isdigit() or int(version) > self.data["version"]:
            raise ApiError(410, "Unknown cursor")
        return int(version)

    # For the web page.

    def get_state(self):
        with self.lock:
            return json.loads(json.dumps(self.data))

    def edit_task(self, body):
        with self.lock:
            task_id = body.get("id") or str(uuid.uuid4())
            fields = {key: body[key] for key in TASK_FIELDS + ("notes",) if key in body}
            if task_id not in self.data["tasks"] and not str(fields.get("title", "")).strip():
                raise ApiError(400, "Title is needed")
            # Notes are not known to the phone, so it is not an edit for it.
            if set(fields) != {"notes"} or task_id not in self.data["tasks"]:
                fields["editedAt"] = now_text()
            self.put_task(task_id, fields)
            self.save()
            return {"id": task_id}

    def add_command(self, body):
        with self.lock:
            command = {
                "id": str(uuid.uuid4()),
                "type": body["type"],
                "taskId": body["taskId"],
                "createdAt": now_text(),
            }
            self.data["commands"].append(command)
            self.save()
            return {"id": command["id"]}


class Handler(BaseHTTPRequestHandler):
    store = None
    token = DEFAULT_TOKEN
    is_quiet = False

    def do_GET(self):
        self.handle_request({"/stt/v1/info": lambda _: {"name": "Test task app", "apiVersion": 1},
                             "/ui/state": lambda _: self.store.get_state()})

    def do_POST(self):
        self.handle_request({"/stt/v1/sync": self.store.sync,
                             "/ui/task": self.store.edit_task,
                             "/ui/command": self.store.add_command})

    def handle_request(self, routes):
        # Is always read, otherwise the next request on this connection is broken.
        length = int(self.headers.get("Content-Length") or 0)
        if length > MAX_BODY:
            self.close_connection = True
            return self.answer(413, {"error": "Too much data"})
        raw = self.rfile.read(length)
        if self.command == "GET" and self.path == "/":
            path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "index.html")
            with open(path, "rb") as file:
                return self.answer(200, file.read(), "text/html; charset=utf-8")
        try:
            if self.path not in routes:
                raise ApiError(404, "Not found")
            expected = ("Bearer " + self.token).encode()
            if not hmac.compare_digest(self.headers.get("Authorization", "").encode(), expected):
                raise ApiError(401, "Wrong token")
            body = json.loads(raw) if raw else {}
            if not isinstance(body, dict):
                raise ApiError(400, "Body should be an object")
            return self.answer(200, routes[self.path](body))
        except ApiError as error:
            return self.answer(error.status, {"error": error.text})
        except (KeyError, TypeError, ValueError) as error:
            return self.answer(400, {"error": "Wrong request: %r" % error})

    def answer(self, status, body, content_type="application/json"):
        data = body if isinstance(body, bytes) else json.dumps(body, ensure_ascii=False).encode()
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, *args):
        if not self.is_quiet and self.path != "/ui/state":
            super().log_message(*args)


def create_server(host="127.0.0.1", port=8787, token=DEFAULT_TOKEN, path=None, is_quiet=False):
    handler = type("TaskHandler", (Handler,), {"store": Store(path), "token": token, "is_quiet": is_quiet})
    return ThreadingHTTPServer((host, port), handler)


def main():
    parser = argparse.ArgumentParser(description="Test task app for Simple Time Tracker")
    parser.add_argument("--port", type=int, default=8787)
    parser.add_argument("--host", default="127.0.0.1", help="0.0.0.0 to use a real phone in the same network")
    parser.add_argument("--token", default=DEFAULT_TOKEN)
    parser.add_argument("--file", help="keep the data in this file")
    args = parser.parse_args()
    if args.host not in ("127.0.0.1", "localhost") and args.token == DEFAULT_TOKEN:
        parser.error("others can connect too, set your own --token")

    server = create_server(args.host, args.port, args.token, args.file)
    print("Web page: http://localhost:%d (token: %s)" % (args.port, args.token))
    print("Address in the app on an emulator: http://10.0.2.2:%d" % args.port, flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass


if __name__ == "__main__":
    main()
