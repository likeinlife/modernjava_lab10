"""Три этапа демонстрации Retry и Circuit Breaker."""

import time
from http import HTTPStatus
from uuid import uuid4

from src.scenario import CLOSED, CORRELATION, HALF_OPEN, OPEN, TASKS, Scenario, check
from src.stack import DemoStack
from src.transport import exchange
from src.view import DemoOutput

POLL_INTERVAL = 0.25
PROBE_TIMEOUT = 25
RECOVERY_TIMEOUT = 15
PREPARATION_LIMIT = 15
MAX_GET_ATTEMPTS = 3


def wait_for_probe(scenario: Scenario) -> str:
    deadline = time.monotonic() + PROBE_TIMEOUT
    while time.monotonic() < deadline:
        scenario.ui.check_cancelled()
        state = str(scenario.breaker()["state"])
        if state != OPEN:
            return state
        time.sleep(POLL_INTERVAL)
    raise RuntimeError("Предохранитель остался в OPEN")


def prepare(scenario: Scenario) -> None:
    for _ in range(PREPARATION_LIMIT):
        breaker = scenario.breaker()
        if breaker["state"] == CLOSED and not breaker["failedCalls"]:
            return
        if breaker["state"] == OPEN:
            wait_for_probe(scenario)
        scenario.assign()
        time.sleep(POLL_INTERVAL)
    raise RuntimeError("Не удалось подготовить окно предохранителя")


def show_retry(scenario: Scenario) -> None:
    scenario.ui.stage("Краткий сбой", "Первый GET получает 503, повторный запрос проходит.")
    with scenario.fault(once=True):
        check(scenario.assign(), (201, [503, 200]), "Повтор после краткого сбоя")
    check(scenario.state(), CLOSED, "После Retry")


def show_open_circuit(scenario: Scenario) -> None:
    scenario.ui.stage("Устойчивый сбой", "Каждый GET получает 503 до открытия предохранителя.")
    with scenario.fault():
        for _ in range(10):
            status, attempts = scenario.assign()
            check(status, HTTPStatus.ACCEPTED, "Отложенное назначение")
            if len(attempts) > MAX_GET_ATTEMPTS or any(
                code != HTTPStatus.SERVICE_UNAVAILABLE for code in attempts
            ):
                raise RuntimeError(f"Неожиданные ответы WireMock: {attempts}")
            state = scenario.state()
            if state == OPEN:
                break
            check(state, CLOSED, "Состояние до открытия")
            check(len(attempts), MAX_GET_ATTEMPTS, "Число GET при закрытом предохранителе")
        else:
            raise RuntimeError("После десяти назначений предохранитель не открылся")
        check(scenario.assign(), (202, []), "Блокировка GET в OPEN")


def show_recovery(scenario: Scenario) -> None:
    scenario.ui.stage("Восстановление", "Сбой снят. Ждём пробных GET и закрытия предохранителя.")
    state = wait_for_probe(scenario)
    scenario.ui.state(state)
    deadline = time.monotonic() + RECOVERY_TIMEOUT
    while state == HALF_OPEN and time.monotonic() < deadline:
        status, attempts = scenario.assign()
        check(attempts, [200] if status == HTTPStatus.CREATED else [], "Пробный GET")
        time.sleep(POLL_INTERVAL)
        state = scenario.state()
    check(state, CLOSED, "Состояние после восстановления")
    check(scenario.assign(), (201, [200]), "Назначение после восстановления")


def run_demo(stack: DemoStack, ui: DemoOutput) -> None:
    run_id = f"demo10-{uuid4().hex}"
    status, task = exchange(
        f"{stack.tasks}{TASKS}/one-time",
        method="POST",
        ui=ui,
        headers={CORRELATION: run_id},
        payload={"title": "Проверить Retry", "priority": "HIGH"},
    )
    check(status, HTTPStatus.CREATED, "Создание задачи")
    scenario = Scenario(stack, ui, task["id"], run_id)
    prepare(scenario)
    show_retry(scenario)
    show_open_circuit(scenario)
    show_recovery(scenario)
