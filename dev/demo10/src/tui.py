"""Интерактивный терминальный экран лабораторной № 10."""

from __future__ import annotations

import json
import threading
import time
from collections import deque
from http import HTTPStatus
from typing import TYPE_CHECKING, ClassVar
from urllib.parse import urlsplit

from rich.text import Text
from textual.app import App, ComposeResult
from textual.binding import Binding
from textual.containers import Horizontal, Vertical
from textual.widgets import Footer, RichLog, Static
from typing_extensions import override

from src.console import SPRING_LOG, safe_text

if TYPE_CHECKING:
    from collections.abc import Callable

    from textual.geometry import Size

HISTORY_LIMIT = 1500
TICK_INTERVAL = 0.08
INTERRUPTED = 130

MINT = "#83dfc3"
BLUE = "#95c7ff"
AMBER = "#ffd58a"
PINK = "#ff9b9e"
MUTED = "#a0b0c1"
PAPER = "#e6edf3"


def _http(code: int) -> str:
    try:
        return f"{code} {HTTPStatus(code).phrase}"
    except ValueError:
        return str(code)


def _status_color(code: int) -> str:
    if code >= HTTPStatus.BAD_REQUEST:
        return PINK
    return AMBER if code == HTTPStatus.ACCEPTED else MINT


class DemoView:
    def __init__(self, app: DemoApp, *, step: bool) -> None:
        self.app = app
        self.step = step

    def check_cancelled(self) -> None:
        if self.app.cancelled.is_set():
            raise InterruptedError("Демонстрация прервана.")

    def stage(self, title: str, description: str) -> None:
        self.check_cancelled()
        gate = threading.Event() if self.step else None
        self.app.call_from_thread(self.app.show_stage, title, description, gate)
        if gate:
            while not gate.wait(0.1):
                self.check_cancelled()
        self.check_cancelled()

    def note(self, message: str) -> None:
        self.app.call_from_thread(self.app.show_note, message)

    def no_attempts(self, message: str) -> None:
        self.app.call_from_thread(self.app.show_no_attempts, message)

    def request(self, method: str, path: str, headers: dict[str, str], body: object) -> None:
        self.check_cancelled()
        self.app.call_from_thread(self.app.show_request, method, urlsplit(path).path, headers, body)

    def response(
        self, status: int, elapsed_ms: float, headers: dict[str, str], body: object
    ) -> None:
        self.app.call_from_thread(self.app.show_response, status, elapsed_ms, headers, body)

    def attempt(
        self,
        number: int,
        request_line: str,
        status: int,
        *,
        timestamp: str,
        elapsed_ms: float | None,
    ) -> None:
        self.app.call_from_thread(
            self.app.show_attempt, number, request_line, status, timestamp, elapsed_ms
        )

    def log(self, line: str) -> None:
        self.app.call_from_thread(self.app.show_log, line)

    def state(self, name: str, details: str = "") -> None:
        self.app.call_from_thread(self.app.show_breaker, name, details)


class EventPane(RichLog):
    def __init__(self, pane_id: str) -> None:
        super().__init__(max_lines=HISTORY_LIMIT, min_width=1, wrap=True, id=pane_id)
        self.history: deque[tuple[Text, bool]] = deque(maxlen=HISTORY_LIMIT)
        self.previous_size: Size | None = None
        self.details = False

    def record(self, entry: Text, *, detail: bool = False) -> None:
        self.history.append((entry, detail))
        if self.details or not detail:
            self.write(entry)

    def redraw(self, previous_height: int | None = None) -> None:
        # RichLog caches wrapped lines at their original width. Replay the
        # retained observations and keep a reader near the same part of the run.
        old_height = previous_height or self.scrollable_content_region.height
        position = self.scroll_y / max(1, len(self.lines) - old_height)
        self.clear()
        lines = [line for line, detail in self.history if self.details or not detail]
        if lines:
            self.write(Text("\n").join(lines), scroll_end=self.auto_scroll)
            if not self.auto_scroll:
                self.scroll_to(y=round(position * self.max_scroll_y), animate=False)

    def sync_scroll(self) -> None:
        size = self.scrollable_content_region.size
        previous = self.previous_size
        if previous and previous.width != size.width and size.width > 0:
            self.redraw(previous.height)
        elif previous and previous.height != size.height and self.auto_scroll:
            self.scroll_end(animate=False)
        else:
            # Page Up lets the presenter read earlier lines while the run continues.
            self.auto_scroll = self.is_vertical_scroll_end
        self.previous_size = size


class DemoApp(App[None]):
    """Экран показа Retry и Circuit Breaker."""

    TITLE = "Лабораторная № 10 · Retry и Circuit Breaker"
    CSS_PATH = "tui.tcss"
    ENABLE_COMMAND_PALETTE = False
    HORIZONTAL_BREAKPOINTS = [(0, "compact"), (76, "wide")]  # noqa: RUF012 -- настройка Textual
    BINDINGS: ClassVar = [
        Binding("enter", "next_stage", "Запустить этап", priority=True),
        Binding("d", "details", "Подробности", priority=True),
        Binding("q", "quit", "Выход", priority=True),
        Binding("ctrl+c", "quit", "Выход", show=False, priority=True),
    ]

    def __init__(
        self,
        runner: Callable[[DemoView], None],
        *,
        step: bool = False,
        raw_logs: bool = False,
        project: str = "lab10",
    ) -> None:
        super().__init__()
        self._runner = runner
        self._project = project
        self.cancelled = threading.Event()
        self._view = DemoView(self, step=step)
        self._raw_logs = raw_logs
        self._details = raw_logs
        self._gate: threading.Event | None = None
        self._done = False
        self._elapsed = -1
        self._started = time.monotonic()
        self._stage_number = 0
        self._request_line = ""
        self._destination = ""
        self._attempt_codes: list[int] = []
        self.exit_code = 0

    @override
    def compose(self) -> ComposeResult:
        with Horizontal(id="masthead"):
            yield Static(
                Text.assemble(("ЛАБ / 10", f"bold {MINT}"), "   Retry и Circuit Breaker"),
                id="brand",
            )
            yield Static(id="clock")
        with Vertical(id="stage"):
            yield Static("Подключение к стенду", id="stage-title")
            yield Static(id="description")
            yield Static(id="route")
        with Horizontal(id="workspace"):
            with Vertical(id="client-pane"):
                yield Static("Ожидание запроса", id="exchange")
                yield EventPane("client-events")
            with Vertical(id="monitor-pane"):
                with Horizontal(id="observations"):
                    yield Static("Ожидание GET", id="attempts")
                    yield Static("Ожидание Actuator", id="breaker")
                yield EventPane("monitor-events")
        yield Static("Подключаю Docker Compose", id="operation")
        yield Footer()

    def on_mount(self) -> None:
        self.client = self.query_one("#client-events", EventPane)
        self.monitor = self.query_one("#monitor-events", EventPane)
        self.query_one("#client-pane").border_title = "Клиент · HTTP"
        self.query_one("#monitor-pane").border_title = "WireMock · Circuit Breaker"
        self.client.details = self._details
        self.monitor.details = self._details
        self.client.focus()
        self.query_one("#description").display = False
        self._route()
        self._tick()
        self.set_interval(TICK_INTERVAL, self._tick)
        threading.Thread(target=self._run_demo, name="demo10-runner").start()

    def _run_demo(self) -> None:
        try:
            self._runner(self._view)
        except (KeyboardInterrupt, InterruptedError) as error:
            self.call_from_thread(
                self._show_finished,
                INTERRUPTED if self.cancelled.is_set() else 1,
                str(error) or type(error).__name__,
            )
        except Exception as error:  # noqa: BLE001 -- отобразить сбой рабочего потока
            self.call_from_thread(self._show_finished, 1, str(error) or type(error).__name__)
        else:
            self.call_from_thread(
                self._show_finished, INTERRUPTED if self.cancelled.is_set() else 0, ""
            )

    def on_unmount(self) -> None:
        self.cancelled.set()
        if self._gate is not None:
            self._gate.set()

    @override
    def check_action(self, action: str, parameters: tuple[object, ...]) -> bool | None:  # noqa: WPS110
        if action == "next_stage":
            return self._gate is not None and not self.cancelled.is_set()
        return super().check_action(action, parameters)

    def action_next_stage(self) -> None:
        if self._gate is not None:
            self._gate.set()
            self._gate = None
            self._operation("Этап выполняется", MINT)
            self.refresh_bindings()

    @override
    async def action_quit(self) -> None:
        if self._done:
            self.exit(return_code=self.exit_code)
            return
        self.cancelled.set()
        if self._gate is not None:
            self._gate.set()
            self._gate = None
        self._operation(f"Завершаю показ · проект {self._project}", AMBER)
        self.refresh_bindings()

    def _operation(self, message: str, color: str) -> None:
        self.query_one("#operation", Static).update(
            Text.assemble(("●  ", color), safe_text(message))
        )

    def action_details(self) -> None:
        self._details = not self._details
        for pane in (self.client, self.monitor):
            pane.details = self._details
            pane.redraw()

    def _tick(self) -> None:
        for pane in (self.client, self.monitor):
            pane.sync_scroll()
        elapsed = int(time.monotonic() - self._started)
        if not self._done and elapsed != self._elapsed:
            self._elapsed = elapsed
            mode = "По шагам" if self._view.step else "Авто"
            minutes, seconds = divmod(elapsed, 60)
            clock = ":".join((str(minutes).zfill(2), str(seconds).zfill(2)))
            self.query_one("#clock", Static).update(f"{mode}  ·  {clock}")

    def _write(
        self,
        label: str,
        message: str,
        color: str = MUTED,
        *,
        detail: bool = False,
        monitor: bool = False,
    ) -> None:
        pane = self.monitor if monitor else self.client
        for line in message.splitlines():
            entry = Text.assemble((label, f"bold {color}"), safe_text(line))
            pane.record(entry, detail=detail)

    def show_stage(self, title: str, description: str, gate: threading.Event | None) -> None:
        self._stage_number += 1
        title = safe_text(title)
        self.query_one("#stage-title", Static).update(
            Text.assemble(
                (f"ЭТАП {self._stage_number}   ", f"bold {MINT}"), (title, f"bold {PAPER}")
            )
        )
        description_label = self.query_one("#description", Static)
        description_label.display = bool(description)
        description_label.update(Text(safe_text(description)))
        self._write("━━  ", title, MINT)
        self._write("━━  ", title, MINT, monitor=True)
        self._write("    ", description)
        if self.cancelled.is_set():
            if gate is not None:
                gate.set()
            return
        self._gate = gate
        self._operation(
            "Нажмите Enter для запуска этапа" if gate else "Этап выполняется",
            AMBER if gate else MINT,
        )
        self.refresh_bindings()

    def show_note(self, message: str) -> None:
        self._write("•  ", message)

    def show_no_attempts(self, message: str) -> None:
        self.query_one("#attempts", Static).update(Text("0 запросов", style=AMBER))
        self._route(blocked=True)
        self._write("•  ", message, monitor=True)

    def _route(
        self,
        *,
        wire_status: int | None = None,
        blocked: bool = False,
        direct_status: int | None = None,
    ) -> None:
        assignment = self._destination == "assignment"
        path = Text("Клиент", style=f"bold {BLUE}" if self._destination else MUTED)
        route = self.query_one("#route", Static)
        if self._destination == "task":
            path.append(" → task-service", style=f"bold {BLUE}")
            if direct_status is not None:
                path.append(f" {direct_status}", style=_status_color(direct_status))
            route.update(path)
            return

        path.append(" → ", style=BLUE if assignment else MUTED)
        path.append("assignment-service", style=f"bold {BLUE}" if assignment else MUTED)
        path.append(" ⊣ " if blocked else " → ", style=AMBER if blocked else MUTED)
        path.append(
            "WireMock", style=f"bold {_status_color(wire_status)}" if wire_status else MUTED
        )
        if wire_status:
            path.append(f" {wire_status}", style=_status_color(wire_status))
        elif blocked:
            path.append(" 0 GET", style=AMBER)
        path.append(" → task-service", style=MUTED)
        route.update(path)

    def _payload(self, headers: dict[str, str], body: object) -> None:
        for name, header in headers.items():
            self._write("   ", f"{name}: {header}", detail=True)
        if body is not None:
            rendered = body if isinstance(body, str) else json.dumps(body, ensure_ascii=False)
            self._write("   ", rendered, detail=True)

    def show_request(self, method: str, path: str, headers: dict[str, str], body: object) -> None:
        self._request_line = f"{safe_text(method)} {safe_text(path)}"
        if path.startswith("/api/v1/tasks"):
            self._destination = "task"
        elif path.startswith("/api/v1/assignments"):
            self._destination = "assignment"
        else:
            self._destination = ""
        self._attempt_codes = []
        self._route()
        self.query_one("#attempts", Static).update(Text("—", style=MUTED))
        self.query_one("#exchange", Static).update(
            Text.assemble(("Выполняется\n", f"bold {BLUE}"), self._request_line)
        )
        self._write("→  ", self._request_line, BLUE)
        self._payload(headers, body)

    def show_response(
        self, status: int, elapsed_ms: float, headers: dict[str, str], body: object
    ) -> None:
        if self._destination == "task":
            self._route(direct_status=status)
        status_line = f"{_http(status)}  ·  {elapsed_ms:.1f} мс"
        self.query_one("#exchange", Static).update(
            Text.assemble((f"{status_line}\n", f"bold {_status_color(status)}"), self._request_line)
        )
        self._write("←  ", f"HTTP {status_line}", _status_color(status))
        self._payload(headers, body)

    def show_attempt(
        self, number: int, request_line: str, status: int, timestamp: str, elapsed_ms: float | None
    ) -> None:
        self._attempt_codes.append(status)
        self._route(wire_status=status)
        summary = Text(f"Попыток: {number}\n", style=PAPER)
        for index, code in enumerate(self._attempt_codes):
            if index:
                summary.append(" → ", style=MUTED)
            summary.append(str(code), style=f"bold {_status_color(code)}")
        self.query_one("#attempts", Static).update(summary)
        elapsed = "" if elapsed_ms is None else f"  ·  {elapsed_ms:.1f} мс"
        self._write(
            f"↳ {number}  ",
            f"{timestamp}  {request_line} → {_http(status)}{elapsed}",
            _status_color(status),
            monitor=True,
        )

    def show_log(self, message: str) -> None:
        for part in message.splitlines():
            line = safe_text(part)
            parsed = None if self._raw_logs else SPRING_LOG.match(line)
            if parsed:
                line = (
                    f"{parsed['service']}  {parsed['time']}  {parsed['level']}  {parsed['message']}"
                )
            main_event = "запроса к справочнику через" in line or "State transition from " in line
            self._write("│  ", line, detail=not main_event, monitor=True)

    def show_breaker(self, name: str, details: str) -> None:
        name = safe_text(name).upper()
        color = {"CLOSED": MINT, "OPEN": PINK, "HALF_OPEN": AMBER}.get(name, PAPER)
        self.query_one("#breaker", Static).update(
            Text.assemble((name, f"bold {color}"), (f"\n{safe_text(details)}", MUTED))
        )
        self._write("◆  ", f"Circuit Breaker  {name}  {details}", color, monitor=True)

    def _show_finished(self, code: int, detail: str) -> None:
        self._done = True
        self.exit_code = code
        if self.cancelled.is_set() and code in (0, INTERRUPTED):
            self.exit(return_code=code)
            return
        label, color = ("Ошибка демонстрации", PINK) if code else ("Демонстрация завершена", MINT)
        self._write("■  ", label, color)
        if detail:
            self._write("   ", detail, color)
            summary = detail.splitlines()[0]
        else:
            summary = f"стенд {self._project} сохранён для повторного запуска"
        self._operation(f"{label} · {summary}", color)
