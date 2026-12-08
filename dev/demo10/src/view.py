from typing import Protocol


class DemoOutput(Protocol):
    def check_cancelled(self) -> None: ...

    def stage(self, title: str, description: str) -> None: ...

    def no_attempts(self, message: str) -> None: ...

    def note(self, message: str) -> None: ...

    def request(self, method: str, path: str, headers: dict[str, str], body: object) -> None: ...

    def response(
        self, status: int, elapsed_ms: float, headers: dict[str, str], body: object
    ) -> None: ...

    def attempt(
        self,
        number: int,
        request_line: str,
        status: int,
        *,
        timestamp: str,
        elapsed_ms: float | None,
    ) -> None: ...

    def log(self, line: str) -> None: ...

    def state(self, name: str, details: str = "") -> None: ...
