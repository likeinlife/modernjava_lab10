"""Назначения, сбои WireMock и наблюдения Actuator."""

from collections.abc import Generator
from contextlib import contextmanager
from dataclasses import dataclass
from datetime import UTC, datetime
from http import HTTPStatus
from typing import Any
from uuid import uuid4

from src.stack import DemoStack
from src.transport import exchange, get_json
from src.view import DemoOutput

TASKS = "/api/v1/tasks"
ASSIGNMENTS = "/api/v1/assignments"
CORRELATION = "X-Correlation-Id"
MAPPINGS = "/__admin/mappings"
CLOSED = "CLOSED"
OPEN = "OPEN"
HALF_OPEN = "HALF_OPEN"


def check(observed: object, expected: object, label: str) -> None:
    if observed != expected:
        raise RuntimeError(f"{label}: ожидалось {expected!r}, получено {observed!r}")


def journal_events(catalog: str, trace: str) -> list[dict[str, Any]]:
    journal = get_json(f"{catalog}/__admin/requests")
    if journal.get("requestJournalDisabled"):
        raise RuntimeError("Журнал WireMock отключён")
    events = []
    for event in journal["requests"]:
        headers = event["request"]["headers"]
        if any(
            key.lower() == CORRELATION.lower() and header in (trace, [trace])
            for key, header in headers.items()
        ):
            events.append(event)
    return sorted(events, key=lambda entry: entry["request"]["loggedDate"])


@dataclass(frozen=True)
class Scenario:
    stack: DemoStack
    ui: DemoOutput
    task_id: int
    run_id: str

    def breaker(self) -> dict[str, Any]:
        ops = self.stack.ops
        url = f"{ops}/actuator/circuitbreakers"
        return get_json(url)["circuitBreakers"]["catalog"]

    def state(self) -> str:
        breaker = self.breaker()
        state = str(breaker["state"])
        self.ui.state(state, f"В окне {breaker['bufferedCalls']} · ошибок {breaker['failedCalls']}")
        return state

    @contextmanager
    def fault(self, *, once: bool = False) -> Generator[None, None, None]:
        rule_id = str(uuid4())
        mapping = {
            "id": rule_id,
            "priority": 1,
            "request": {
                "method": "GET",
                "url": f"{TASKS}/{self.task_id}",
                "headers": {CORRELATION: {"matches": f"{self.run_id}-.*"}},
            },
            "response": {"status": 503, "jsonBody": {"error": "catalog temporarily unavailable"}},
        }
        if once:
            mapping.update(
                scenarioName=self.run_id, requiredScenarioState="Started", newScenarioState="up"
            )
        url = self.stack.catalog + MAPPINGS
        # Удаляем правило и при прерывании POST до получения ответа.
        try:  # noqa: WPS229 -- правило снимается и при прерывании POST
            status, _ = exchange(url, method="POST", payload=mapping)
            check(status, HTTPStatus.CREATED, "Установка сбоя WireMock")
            yield
        finally:
            status, _ = exchange(f"{url}/{rule_id}", method="DELETE")
            if status not in {HTTPStatus.OK, HTTPStatus.NOT_FOUND}:
                raise RuntimeError(f"WireMock не удалил правило {rule_id}: HTTP {status}")

    def attempts(self, trace: str) -> list[int]:
        codes = []
        for number, event in enumerate(journal_events(self.stack.catalog, trace), 1):
            request = event["request"]
            code = event["response"]["status"]
            received = datetime.fromtimestamp(request["loggedDate"] / 1000, tz=UTC)
            self.ui.attempt(
                number,
                f"{request['method']} {request['url']}",
                code,
                timestamp=received.isoformat(timespec="milliseconds"),
                elapsed_ms=event["timing"]["totalTime"],
            )
            codes.append(code)
        if not codes:
            self.ui.no_attempts("WireMock · 0 запросов к справочнику с этим X-Correlation-Id")
        return codes

    def assign(self) -> tuple[int, list[int]]:
        suffix = uuid4().hex
        trace = f"{self.run_id}-{suffix}"
        status, assignment = exchange(
            self.stack.ops + ASSIGNMENTS,
            method="POST",
            ui=self.ui,
            headers={CORRELATION: trace, "Idempotency-Key": str(uuid4())},
            payload={
                "taskId": self.task_id,
                "initiator": "Демо",
                "assignee": "Команда",
                "assignmentDate": datetime.now(UTC).date().isoformat(),
                "plannedEffort": 1,
            },
        )
        if status not in {HTTPStatus.CREATED, HTTPStatus.ACCEPTED}:
            raise RuntimeError(f"Ошибка создания назначения: HTTP {status}, {assignment}")
        check(
            assignment["status"],
            "ASSIGNED" if status == HTTPStatus.CREATED else "PENDING_TASK_CHECK",
            "Состояние назначения",
        )
        attempts = self.attempts(trace)
        for line in self.stack.logs(trace):
            self.ui.log(line)
        return status, attempts
