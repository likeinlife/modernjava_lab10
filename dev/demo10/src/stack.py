"""Подключение к уже запущенному Compose-проекту."""

import subprocess
import time
from dataclasses import dataclass
from pathlib import Path
from threading import Event

from src.transport import get_json

COMPOSE_FILE = Path(__file__).resolve().parents[1] / "compose.yaml"


COMMAND_TIMEOUT = 15
READY_TIMEOUT = 120


def compose(project: str, *arguments: str) -> str:
    command = ["docker", "compose", "-p", project, "-f", str(COMPOSE_FILE), *arguments]
    try:
        process = subprocess.run(  # noqa: S603 -- argv без shell
            command,
            capture_output=True,
            text=True,
            timeout=COMMAND_TIMEOUT,
            check=True,
        )
    except subprocess.CalledProcessError as error:
        raise RuntimeError(error.stderr.strip() or "Ошибка Docker Compose") from error
    except subprocess.TimeoutExpired as error:
        raise RuntimeError("Истекло время ожидания Docker Compose") from error
    return process.stdout.strip()


def address(project: str, service: str) -> str:
    binding = compose(project, "port", service, "8080")
    if not binding.startswith("127.0.0.1:"):
        raise RuntimeError(f"Сервис {service} не опубликовал порт на 127.0.0.1")
    return f"http://{binding}"


def service_ready(url: str, *, catalog: bool) -> bool:
    try:
        reply = get_json(url)
    except (OSError, ValueError):
        return False
    if catalog:
        return isinstance(reply.get("mappings"), list)
    return reply.get("status") == "UP"


def wait_ready(url: str, *, catalog: bool = False, cancelled: Event | None = None) -> None:
    deadline = time.monotonic() + READY_TIMEOUT
    stop = cancelled or Event()
    while time.monotonic() < deadline:
        if service_ready(url, catalog=catalog):
            return
        if stop.wait(0.5):
            raise InterruptedError("Демонстрация прервана.")
    raise RuntimeError(f"Сервис не готов: {url}")


@dataclass(frozen=True)
class DemoStack:
    project: str
    tasks: str
    ops: str
    catalog: str

    @classmethod
    def connect(cls, project: str, cancelled: Event | None = None) -> "DemoStack":
        stack = cls(
            project,
            tasks=address(project, "task-service"),
            ops=address(project, "assignment-service"),
            catalog=address(project, "catalog"),
        )
        for base in (stack.tasks, stack.ops):
            wait_ready(f"{base}/actuator/health", cancelled=cancelled)
        wait_ready(f"{stack.catalog}/__admin/mappings", catalog=True, cancelled=cancelled)
        return stack

    def logs(self, trace: str) -> list[str]:
        output = compose(self.project, "logs", "--no-color", "assignment-service", "task-service")
        marker = f"[correlationId={trace}]"
        return sorted(
            (line for line in output.splitlines() if marker in line),
            key=lambda line: line.partition("|")[2].lstrip().split(" ", 1)[0],
        )
