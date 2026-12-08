"""HTTP и JSON для локального стенда."""

import json
import time
from http import HTTPStatus
from typing import Any
from urllib.error import HTTPError
from urllib.request import Request, urlopen

from src.view import DemoOutput


def exchange(
    url: str,
    *,
    method: str = "GET",
    payload: object = None,
    headers: dict[str, str] | None = None,
    ui: DemoOutput | None = None,
) -> tuple[int, dict[str, Any]]:
    body = None if payload is None else json.dumps(payload, ensure_ascii=False).encode()
    fields = dict(headers or {})
    if body is not None:
        fields["Content-Type"] = "application/json"
    request = Request(url, data=body, headers=fields, method=method)  # noqa: S310 -- URL из локального Compose
    if ui:
        ui.request(method, url, fields, payload)
    started = time.monotonic()
    try:
        stream = urlopen(request, timeout=6)  # noqa: S310 -- локальный HTTP
    except HTTPError as error:
        stream = error
    with stream:
        status = stream.status
        if status is None:
            raise ValueError(f"Нет HTTP-статуса от {url}")
        raw = stream.read()
        decoded = json.loads(raw) if raw else {}
        if not isinstance(decoded, dict):
            raise ValueError(f"Ожидался объект JSON от {url}")  # noqa: TRY004 -- некорректный HTTP-ответ
        if ui:
            ui.response(status, (time.monotonic() - started) * 1000, dict(stream.headers), decoded)
        return status, decoded


def get_json(url: str) -> dict[str, Any]:
    status, reply = exchange(url)
    if status != HTTPStatus.OK:
        raise OSError(f"GET {url}: HTTP {status}")
    return reply
