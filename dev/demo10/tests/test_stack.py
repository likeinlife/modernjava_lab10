"""Проверки подключения к стенду без Docker."""

import unittest
from unittest.mock import call, patch

from src.stack import COMPOSE_FILE, DemoStack


class ConnectTests(unittest.TestCase):
    def test_connect_only_reads_compose_ports(self) -> None:
        with (
            patch("src.stack.subprocess.run") as run,
            patch(
                "src.stack.get_json",
                side_effect=[{"status": "UP"}, {"status": "UP"}, {"mappings": []}],
            ) as get,
        ):
            run.return_value.stdout = "127.0.0.1:12345\n"
            stack = DemoStack.connect("lab10")
            commands = run.call_args_list
            probes = get.call_args_list
        base = "http://127.0.0.1:12345"
        self.assertEqual(stack.catalog, base)
        self.assertEqual(
            [entry.args[0] for entry in commands],
            [
                [
                    "docker",
                    "compose",
                    "-p",
                    "lab10",
                    "-f",
                    str(COMPOSE_FILE),
                    "port",
                    service,
                    "8080",
                ]
                for service in ("task-service", "assignment-service", "catalog")
            ],
        )
        self.assertEqual(
            probes,
            [
                call(f"{base}/actuator/health"),
                call(f"{base}/actuator/health"),
                call(f"{base}/__admin/mappings"),
            ],
        )
