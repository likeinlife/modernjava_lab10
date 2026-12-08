# Лабораторная № 10. Устойчивость службы назначений

`task-service` хранит проекты и задачи, `assignment-service` проверяет задачу по HTTP и сохраняет назначение. У каждой службы своя база PostgreSQL.

## Запуск

Из корня репозитория, с Java 21, Maven и Docker Compose:

```sh
mvn verify
docker compose up --build -d
```

Справочник слушает порт 8081, назначения 8082. На обоих доступны `/swagger-ui.html`, `/v3/api-docs` и `/actuator/health`. Профиль `prod` применяет миграции Flyway, `seed` создаёт в пустом справочнике 3 проекта и 12 задач.

## Управление TUI

```sh
docker compose -p lab10 -f dev/demo10/compose.yaml up -d --build
uv run --directory dev/demo10 main.py --step
```

В одной панели видны HTTP-запросы и ответы, в другой — попытки WireMock и состояние предохранителя.

`Enter` — следующий этап · `D` — подробности · `Tab` — сменить панель · `Q` или `Ctrl+C` — выход.

![Терминальный интерфейс демонстрации Retry и CircuitBreaker](static/TUI.png)

## Где что искать

| Что нужно | Где смотреть |
| --- | --- |
| Коды HTTP, снимок задачи, идемпотентность, расчёт таймаутов | [Контракт служб](CONTRACT.md) |
| Показ Retry и CircuitBreaker, ручная проверка для защиты | [Демонстрация](dev/demo10/README.md) |
| Запросы к API и проверки ответов | [Коллекция Bruno](dev/modernjava-lab6-bruno), окружение `local` |
| Условия лабораторных | [Задание № 10](tz/TZ_10.md) · [Все задания № 6–12](tz/) |

`mvn verify` запускает интеграционные тесты с PostgreSQL в Testcontainers и сбоями HTTP в WireMock. Отчёты службы назначений лежат в `assignment-service/target/failsafe-reports/`. Для сборки через mise выполните `mise exec -- mvn verify`.

Для проверки API на запущенном стенде:

```sh
cd dev/modernjava-lab6-bruno
npx @usebruno/cli run --env local -r
```
