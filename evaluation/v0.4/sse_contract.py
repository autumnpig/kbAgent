#!/usr/bin/env python3
"""Dependency-free kbAgent v0.4 SSE black-box contract checker.

The checker can validate an already-created chat session against a running
backend, or run deterministic parser/state-machine self-tests without a server.
It never requires private corpus files or model credentials.
"""

from __future__ import annotations

import argparse
import codecs
import http.client
import json
import socket
import sys
import time
from dataclasses import dataclass
from typing import BinaryIO, Iterator
from urllib.parse import urlsplit


TERMINAL = {"done", "error", "cancelled"}


@dataclass(frozen=True)
class Event:
    name: str
    data: dict
    event_id: str | None = None


def parse_sse(stream: BinaryIO) -> Iterator[Event]:
    """Parse UTF-8 SSE, including CRLF, comments, split code points and multi-line data."""
    decoder = codecs.getincrementaldecoder("utf-8")()
    buffer = ""
    fields: list[str] = []
    while True:
        raw = stream.read(1)
        if not raw:
            buffer += decoder.decode(b"", final=True)
            if buffer:
                fields.append(buffer.rstrip("\r"))
            if fields:
                event = _make_event(fields)
                if event:
                    yield event
            return
        buffer += decoder.decode(raw)
        while "\n" in buffer:
            line, buffer = buffer.split("\n", 1)
            line = line.rstrip("\r")
            if line == "":
                event = _make_event(fields)
                fields = []
                if event:
                    yield event
            else:
                fields.append(line)


def _make_event(lines: list[str]) -> Event | None:
    name = "message"
    event_id = None
    data: list[str] = []
    for line in lines:
        if line.startswith(":"):
            continue
        field, _, value = line.partition(":")
        if value.startswith(" "):
            value = value[1:]
        if field == "event":
            name = value
        elif field == "id":
            event_id = value
        elif field == "data":
            data.append(value)
    if not data:
        return None
    payload = json.loads("\n".join(data))
    if not isinstance(payload, dict):
        raise AssertionError("SSE data must be a JSON object")
    return Event(name, payload, event_id)


def validate(events: list[Event], first_token_ms: float | None = None) -> dict:
    if not events:
        raise AssertionError("no SSE events received")
    if events[-1].name not in TERMINAL:
        raise AssertionError("stream must end with exactly one done or error event")
    if sum(event.name in TERMINAL for event in events) != 1:
        raise AssertionError("stream must contain exactly one terminal event")

    allowed = {"start", "status", "delta", "citations", "done", "error", "cancelled"}
    unknown = [event.name for event in events if event.name not in allowed]
    if unknown:
        raise AssertionError(f"unknown events: {unknown}")

    message_ids = {str(event.data.get("assistantMessageId", event.data.get("messageId"))) for event in events
                   if event.data.get("assistantMessageId", event.data.get("messageId")) is not None}
    if len(message_ids) != 1:
        raise AssertionError(f"all events must share one messageId, got {message_ids}")

    tokens = [event for event in events if event.name == "delta"]
    event_ids = [int(event.event_id) for event in events if event.event_id is not None]
    if event_ids != list(range(1, len(event_ids) + 1)):
        raise AssertionError(f"SSE ids must be contiguous from 1, got {event_ids}")

    status_phases = [event.data.get("status", event.data.get("phase")) for event in events if event.name == "status"]
    if tokens and "GENERATING" not in status_phases:
        raise AssertionError("token events require a preceding GENERATING status")
    generating_at = next((i for i, e in enumerate(events) if e.name == "status"
                          and e.data.get("status", e.data.get("phase")) == "GENERATING"), None)
    token_at = next((i for i, e in enumerate(events) if e.name == "delta"), None)
    if token_at is not None and (generating_at is None or generating_at > token_at):
        raise AssertionError("GENERATING status must precede the first token")

    usage = [event.data.get("metrics") for event in events if event.name == "done" and event.data.get("metrics")]
    if usage:
        item = usage[0]
        for field in ("promptTokens", "completionTokens", "totalTokens", "totalDurationMs"):
            if int(item[field]) < 0:
                raise AssertionError(f"{field} must be non-negative")
        if int(item["totalTokens"]) != int(item["promptTokens"]) + int(item["completionTokens"]):
            raise AssertionError("totalTokens must equal promptTokens + completionTokens")

    return {
        "eventCount": len(events),
        "tokenCount": len(tokens),
        "content": "".join(str(event.data.get("delta", "")) for event in tokens),
        "terminal": events[-1].name,
        "firstTokenMs": first_token_ms,
    }


def request(base_url: str, method: str, path: str, payload: dict | None, timeout: float):
    parsed = urlsplit(base_url)
    connection_class = http.client.HTTPSConnection if parsed.scheme == "https" else http.client.HTTPConnection
    connection = connection_class(parsed.hostname, parsed.port, timeout=timeout)
    body = None if payload is None else json.dumps(payload, ensure_ascii=False).encode("utf-8")
    headers = {"Accept": "*/*", "Content-Type": "application/json", "Cache-Control": "no-cache"}
    connection.request(method, (parsed.path.rstrip("/") + path) or "/", body=body, headers=headers)
    return connection, connection.getresponse()


def stream_check(args) -> dict:
    path = args.stream_path.format(session_id=args.session_id)
    started = time.perf_counter()
    connection, response = request(args.base_url, "POST", path, {
        "question": args.question,
        "clientRequestId": args.client_request_id,
    }, args.timeout)
    if response.status != 200:
        raise AssertionError(f"stream HTTP {response.status}: {response.read(1000)!r}")
    content_type = response.getheader("Content-Type", "")
    if "text/event-stream" not in content_type.lower():
        raise AssertionError(f"unexpected Content-Type: {content_type}")
    events: list[Event] = []
    first_token_ms = None
    try:
        for event in parse_sse(response):
            events.append(event)
            if event.name == "delta" and first_token_ms is None:
                first_token_ms = (time.perf_counter() - started) * 1000
            if args.disconnect_after_token and event.name == "delta":
                connection.close()
                return {"disconnected": True,
                        "messageId": event.data.get("assistantMessageId", event.data.get("messageId")),
                        "firstTokenMs": first_token_ms}
    finally:
        connection.close()
    result = validate(events, first_token_ms)
    if result["tokenCount"] and first_token_ms is None:
        raise AssertionError("first token timing was not captured")
    return result


def cancel_check(args) -> dict:
    result = stream_check(argparse.Namespace(**{**vars(args), "disconnect_after_token": True}))
    message_id = result.get("messageId")
    if not message_id:
        raise AssertionError("cannot cancel without assistant messageId")
    path = args.cancel_path.format(message_id=message_id)
    connection, response = request(args.base_url, "POST", path, None, args.timeout)
    body = response.read().decode("utf-8", "replace")
    connection.close()
    if response.status not in (200, 204):
        raise AssertionError(f"cancel HTTP {response.status}: {body[:1000]}")
    time.sleep(args.settle_seconds)
    recovery_path = args.session_path.format(session_id=args.session_id)
    connection, response = request(args.base_url, "GET", recovery_path, None, args.timeout)
    recovered = json.loads(response.read().decode("utf-8"))
    connection.close()
    if response.status != 200:
        raise AssertionError(f"recovery HTTP {response.status}")
    serialized = json.dumps(recovered, ensure_ascii=False)
    if message_id not in serialized or "CANCELLED" not in serialized:
        raise AssertionError("recovered session must contain the cancelled message and CANCELLED status")
    return {**result, "cancelStatus": response.status, "recoveredCancelled": True}


def self_test() -> dict:
    fixture = (
        b": heartbeat\r\n\r\n"
        b"event: start\nid: 1\ndata: {\"assistantMessageId\":\"m1\"}\r\n\r\n"
        b"event: status\nid: 2\ndata: {\"assistantMessageId\":\"m1\",\"status\":\"RETRIEVING\"}\r\n\r\n"
        b"event: status\nid: 3\ndata: {\"assistantMessageId\":\"m1\",\"status\":\"GENERATING\"}\n\n"
        b"event: delta\nid: 4\ndata: {\"assistantMessageId\":\"m1\",\"delta\":\"\xe9\x9d\x92\"}\n\n"
        b"event: delta\nid: 5\ndata: {\"assistantMessageId\":\"m1\",\"delta\":\"\xe5\xb2\x9a\"}\n\n"
        b"event: citations\nid: 6\ndata: {\"assistantMessageId\":\"m1\",\"citations\":[]}\n\n"
        b"event: done\nid: 7\ndata: {\"assistantMessageId\":\"m1\",\"metrics\":{\"promptTokens\":8,\"completionTokens\":2,\"totalTokens\":10,\"totalDurationMs\":12}}\n\n"
    )

    class OneByteStream:
        def __init__(self, value: bytes): self.value, self.index = value, 0
        def read(self, size=-1):
            if self.index >= len(self.value): return b""
            value = self.value[self.index:self.index + 1]
            self.index += 1
            return value

    result = validate(list(parse_sse(OneByteStream(fixture))), 7.5)
    if result["content"] != "青岚":
        raise AssertionError("UTF-8 incremental parsing failed")
    return result


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=("self-test", "stream", "disconnect", "cancel"))
    parser.add_argument("--base-url", default="http://127.0.0.1:58081")
    parser.add_argument("--session-id")
    parser.add_argument("--question", default="橙色响应的自动位移计采样周期是多少？")
    parser.add_argument("--client-request-id", default="v04-sse-contract-001")
    parser.add_argument("--stream-path", default="/api/v1/sessions/{session_id}/questions/stream")
    parser.add_argument("--cancel-path", default="/api/v1/messages/{message_id}/cancel")
    parser.add_argument("--session-path", default="/api/v1/sessions/{session_id}")
    parser.add_argument("--timeout", type=float, default=90.0)
    parser.add_argument("--settle-seconds", type=float, default=0.5)
    args = parser.parse_args()
    try:
        if args.mode == "self-test":
            result = self_test()
        else:
            if not args.session_id:
                parser.error("--session-id is required for live modes")
            args.disconnect_after_token = args.mode in ("disconnect", "cancel")
            result = cancel_check(args) if args.mode == "cancel" else stream_check(args)
        print(json.dumps({"status": "PASS", **result}, ensure_ascii=False, indent=2))
        return 0
    except (AssertionError, json.JSONDecodeError, OSError, socket.timeout) as exception:
        print(json.dumps({"status": "FAIL", "error": str(exception)}, ensure_ascii=False, indent=2), file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
