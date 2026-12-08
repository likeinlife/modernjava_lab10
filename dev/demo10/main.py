"""Показ Retry и Circuit Breaker на запущенном стенде лабораторной № 10."""

import argparse
import sys
from functools import partial

from src.console import Console
from src.experiment import run_demo
from src.stack import DemoStack
from src.tui import DemoApp, DemoView

INTERRUPTED = 130


def show(project: str, ui: Console) -> None:
    ui.title()
    ui.note(f"Проверяю готовность стенда {project}")
    run_demo(DemoStack.connect(project), ui)
    ui.finish()


def show_screen(project: str, ui: DemoView) -> None:
    ui.note(f"Проверяю готовность стенда {project}")
    stack = DemoStack.connect(project, ui.app.cancelled)
    ui.check_cancelled()
    run_demo(stack, ui)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--project", default="lab10", help="имя запущенного Compose-проекта")
    parser.add_argument("--step", action="store_true", help="ждать Enter перед каждым этапом")
    parser.add_argument("--raw-logs", action="store_true", help="показывать полный префикс Spring")
    parser.add_argument("--plain", action="store_true", help="вывести показ в обычную консоль")
    args = parser.parse_args()
    interactive = sys.stdin.isatty() and sys.stdout.isatty()
    if args.step and not interactive:
        parser.error("для --step нужен интерактивный терминал")
    if interactive and not args.plain:
        app = DemoApp(
            partial(show_screen, args.project),
            project=args.project,
            step=args.step,
            raw_logs=args.raw_logs,
        )
        app.run()
        return app.return_code or 0
    ui = Console(step=args.step, raw_logs=args.raw_logs)
    try:
        show(args.project, ui)
    except (KeyboardInterrupt, EOFError):
        print("\nДемонстрация прервана.", file=sys.stderr)
        return INTERRUPTED
    except (RuntimeError, OSError, ValueError) as error:
        print(f"Ошибка демонстрации: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
