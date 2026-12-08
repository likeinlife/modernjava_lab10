"""Потоковый вывод демонстрации. В файл попадает обычный текст без ANSI."""

import json
import os
import re
import shutil
import sys
import textwrap
from http import HTTPStatus

# Удаляем управляющие последовательности, пришедшие в тексте или логах контейнера.
_CONTROL = re.compile(r"\x1b\[[0-?]*[ -/]*[@-~]|[\x00-\x1f\x7f-\x9f]")
SPRING_LOG = re.compile(
    r"^(?P<service>assignment-service|task-service)(?:-\d+)?\s*\|\s*"
    r"\d{4}-\d{2}-\d{2}T(?P<time>\d{2}:\d{2}:\d{2}\.\d{3})\S*\s+"
    r"(?P<level>TRACE|DEBUG|INFO|WARN|ERROR)\s+\[correlationId=[^\]]*\]\s+\d+\s+---\s+"
    r".*?\s+:\s(?P<message>.*)$",
)


def safe_text(text_block: object) -> str:
    return _CONTROL.sub("", str(text_block))


def _write(line: str = "") -> None:
    print(line, flush=True)


MIN_BODY_WIDTH = 30
MAX_BODY_WIDTH = 110


class Console:
    def __init__(self, *, step: bool = False, raw_logs: bool = False) -> None:
        self.color = (
            sys.stdout.isatty()
            and "NO_COLOR" not in os.environ
            and os.environ.get("TERM") != "dumb"
        )
        self.step = step and sys.stdin.isatty() and sys.stdout.isatty()
        self.raw_logs = raw_logs

    def title(self) -> None:
        _write(self._paint("Retry и Circuit Breaker", "1;36"))
        _write("Клиент → assignment-service → WireMock → task-service")

    def check_cancelled(self) -> None:
        """В консоли Ctrl+C прерывает главный поток напрямую."""

    def stage(self, title: str, description: str) -> None:
        _write()
        _write(self._paint(f"━━ {safe_text(title)}", "1;36"))
        if description:
            _write(safe_text(description))
        if self.step:
            input("Enter — запустить этап ")

    def no_attempts(self, message: str) -> None:
        self.note(message)

    def note(self, message: str) -> None:
        for line in message.splitlines():
            _write(f"  {safe_text(line)}")

    def request(self, method: str, path: str, headers: dict[str, str], body: object) -> None:
        _write(self._paint(f"  → {safe_text(method)} {safe_text(path)}", "1;34"))
        self._headers(headers)
        self._body(body)

    def response(
        self, status: int, elapsed_ms: float, headers: dict[str, str], body: object
    ) -> None:
        _write(f"  ← HTTP {self._http(status)}   ·   {elapsed_ms:.1f} мс")
        self._headers(headers, response=True)
        self._body(body)

    def attempt(
        self,
        number: int,
        request_line: str,
        status: int,
        *,
        timestamp: str,
        elapsed_ms: float | None,
    ) -> None:
        duration = "" if elapsed_ms is None else f"   ·   {elapsed_ms:.1f} мс"
        _write(
            f"    ↳ WireMock #{number}   {safe_text(timestamp)}   {safe_text(request_line)}"
            f"   →   {self._http(status)}{duration}",
        )

    def log(self, line: str) -> None:
        for part in line.splitlines():
            entry = safe_text(part)
            match = None if self.raw_logs else SPRING_LOG.match(entry)
            if match:
                entry = (
                    f"{match['service']:<18} {match['time']}  {match['level']:<5} "
                    f"{match['message']}"
                )
            _write(self._paint("    │ ", "36") + entry)

    def state(self, name: str, details: str = "") -> None:
        name = safe_text(name).upper()
        style = {"OPEN": "1;31", "HALF_OPEN": "1;33", "CLOSED": "1;32"}.get(name, "1")
        suffix = f"   ·   {safe_text(details)}" if details else ""
        _write(f"  Предохранитель  {self._paint(name, style)}{suffix}")

    def finish(self) -> None:
        _write()
        _write(self._paint("✓ Демонстрация завершена", "1;32"))

    def _paint(self, text: str, style: str) -> str:
        return f"\033[{style}m{text}\033[0m" if self.color else text

    def _http(self, status: int) -> str:
        style = "32"
        if status == HTTPStatus.ACCEPTED:
            style = "33"
        elif status >= HTTPStatus.BAD_REQUEST:
            style = "31"
        try:
            phrase = HTTPStatus(status).phrase
        except ValueError:
            phrase = ""
        return self._paint(f"{status} {phrase}".rstrip(), style)

    def _headers(self, headers: dict[str, str], *, response: bool = False) -> None:
        visible = {"location", "x-correlation-id", "retry-after", "content-type"}
        for name, header in headers.items():
            if not response or name.lower() in visible:
                _write(f"    {safe_text(name)}: {safe_text(header)}")

    def _body(self, body: object) -> None:
        if body is None:
            return
        text_block = body if isinstance(body, str) else json.dumps(body, ensure_ascii=False)
        width = max(MIN_BODY_WIDTH, min(shutil.get_terminal_size().columns - 4, MAX_BODY_WIDTH))
        for line in textwrap.wrap(safe_text(text_block), width=width, break_on_hyphens=False):
            _write(f"    {line}")
