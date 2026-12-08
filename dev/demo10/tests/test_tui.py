"""Клавиатура, разделение событий и компоновка экрана."""

import asyncio
import threading
import unittest
from collections.abc import Callable

from textual.widgets import RichLog, Static

from src.tui import DemoApp, DemoView


async def wait_until(condition: Callable[[], bool]) -> None:
    async with asyncio.timeout(5):
        while not condition():  # noqa: ASYNC110 -- ждём изменения состояния виджета
            await asyncio.sleep(0.02)


def label(app: DemoApp, selector: str) -> str:
    return str(app.query_one(selector, Static).content)


class DemoAppTests(unittest.IsolatedAsyncioTestCase):
    async def test_quit_waits_for_cleanup(self) -> None:
        await self.check_quit("q")
        await self.check_quit("ctrl+c")

    async def check_quit(self, key: str) -> None:
        stages: list[str] = []
        cleaning = threading.Event()
        release = threading.Event()

        def runner(ui: DemoView) -> None:
            try:
                for title in ("Первый", "Второй"):
                    ui.stage(title, "")
                    stages.append(title)
            finally:
                cleaning.set()
                release.wait(5)

        app = DemoApp(runner, step=True)
        async with app.run_test() as pilot:
            await wait_until(lambda: "Enter" in label(app, "#operation"))
            self.assertEqual(stages, [])
            await pilot.press("enter")
            await wait_until(lambda: "Второй" in label(app, "#stage-title"))
            try:
                await pilot.press(key)
                await wait_until(cleaning.is_set)
                self.assertIsNone(app.return_code)
                self.assertEqual(stages, ["Первый"])
            finally:
                release.set()
            await wait_until(lambda: app.return_code is not None)
            self.assertEqual(app.return_code, 130)

    async def test_event_panes_and_layout(self) -> None:
        def runner(ui: DemoView) -> None:
            ui.request("POST", "http://localhost/api/v1/assignments", {"Detail": "test"}, None)
            ui.response(202, 33, {}, None)
            ui.attempt(1, "GET /api/v1/tasks/1", 503, timestamp="10:00:00", elapsed_ms=20)
            ui.state("OPEN")

        app = DemoApp(runner)
        async with app.run_test(size=(130, 42)) as pilot:
            await wait_until(lambda: "стенд lab10 сохранён" in label(app, "#operation"))
            self.assertIn("202 Accepted", label(app, "#exchange"))
            self.assertIn("503", label(app, "#attempts"))
            self.assertIn("OPEN", label(app, "#breaker"))
            client = app.query_one("#client-events", RichLog)
            monitor = app.query_one("#monitor-events", RichLog)
            self.assertTrue(any("POST /api" in line.text for line in client.lines))
            self.assertTrue(any("GET /api" in line.text for line in monitor.lines))
            self.assertFalse(any("Detail: test" in line.text for line in client.lines))
            await pilot.press("d")
            self.assertTrue(any("Detail: test" in line.text for line in client.lines))
            self.assertLessEqual(client.region.right, monitor.region.x)
            await pilot.press("tab")
            self.assertIs(app.focused, monitor)
            await pilot.resize_terminal(65, 28)
            await pilot.pause()
            self.assertLessEqual(client.region.bottom, monitor.region.y)
            await pilot.press("q")
            self.assertEqual(app.return_code, 0)
