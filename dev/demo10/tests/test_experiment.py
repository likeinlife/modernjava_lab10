"""Проверки сценария на границе открытия предохранителя."""

import unittest
from unittest.mock import create_autospec, patch

from src.console import Console
from src.experiment import show_open_circuit
from src.scenario import Scenario
from src.stack import DemoStack


class CircuitTests(unittest.TestCase):
    def test_short_retry_at_boundary_and_blocked_post(self) -> None:
        scenario = create_autospec(Scenario, instance=True)
        scenario.ui = create_autospec(Console, instance=True)
        scenario.state.side_effect = ["CLOSED", "OPEN"]
        blocked: list[int] = []
        scenario.assign.side_effect = [(202, [503, 503, 503]), (202, [503]), (202, blocked)]
        show_open_circuit(scenario)
        self.assertEqual(scenario.assign.call_count, 3)

    def test_closed_circuit_limits_posts(self) -> None:
        scenario = create_autospec(Scenario, instance=True)
        scenario.ui = create_autospec(Console, instance=True)
        scenario.state.return_value = "CLOSED"
        scenario.assign.return_value = (202, [503, 503, 503])
        with self.assertRaisesRegex(RuntimeError, "не открылся"):
            show_open_circuit(scenario)
        self.assertEqual(scenario.assign.call_count, 10)

    def test_interrupt_removes_only_current_fault(self) -> None:
        stack = DemoStack("lab10", "tasks", "ops", "catalog")
        scenario = Scenario(stack, Console(), 1, "demo10-test")
        with patch("src.scenario.exchange", side_effect=[(201, {}), (200, {})]) as exchange:
            with self.assertRaises(KeyboardInterrupt), scenario.fault(once=True):
                raise KeyboardInterrupt
            install, remove = exchange.call_args_list
        rule_id = install.kwargs["payload"]["id"]
        self.assertEqual(remove.args, (f"catalog/__admin/mappings/{rule_id}",))
        self.assertEqual(remove.kwargs, {"method": "DELETE"})
