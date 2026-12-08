# Демонстрация Retry и CircuitBreaker

## Стенд с WireMock

Из корня репозитория запустите отдельный стенд, затем показ. Нужны Docker Compose и `uv`.

```sh
docker compose -p lab10 -f dev/demo10/compose.yaml up -d --build
uv run --directory dev/demo10 main.py --step
```

[Клавиши и скриншот TUI](../../README.md#управление-tui)

<details>
<summary>Параметры запуска</summary>

Без `--step` этапы идут подряд. `--plain` включает обычную консоль, `--raw-logs` показывает полный префикс Spring, `--project` выбирает запущенный Compose-проект. Скрипт сам находит порты. При записи в файл обычная консоль включается автоматически.

</details>

| Этап | Что видно в терминале |
| --- | --- |
| Краткий сбой | WireMock отвечает 503, повторный GET получает 200, клиент получает 201 |
| Устойчивый сбой | Клиент получает 202. После открытия предохранителя следующий POST обходится без GET |
| Восстановление | Через 10 с предохранитель допускает две пробы. Обе успешны, он возвращается в CLOSED |

После показа контейнеры продолжают работать. Чтобы остановить их и сохранить данные, выполните `docker compose -p lab10 -f dev/demo10/compose.yaml stop`.

Из корня репозитория запустите тесты командой `uv run --directory dev/demo10 -m unittest discover -v`.

## Ручная проверка для защиты

Запустите [основной стенд](../../README.md) и выполняйте команды в одной оболочке. Нужны `curl`, `jq` и `uuidgen`.

**Повтор POST.** Создайте задачу и дважды отправьте назначение с одним ключом. Сравните `id` и `Location` в ответах 201 и 200. Найдите общий идентификатор в журналах обеих служб.

```sh
tasks=http://localhost:8081/api/v1/tasks
ops=http://localhost:8082
task=$(curl -fsS "$tasks/one-time" -H 'Content-Type: application/json' \
  -d '{"title":"Проверить сборку","priority":"HIGH"}' | jq -er '.id')
body=$(jq -nc --argjson id "$task" \
  '{taskId:$id,initiator:"Руководитель",assignee:"Исполнитель",assignmentDate:"2026-01-01",plannedEffort:3.5}')
trace=$(uuidgen)
create() {
  key=$1
  shift
  curl -sS "$ops/api/v1/assignments" -H 'Content-Type: application/json' \
    -H "Idempotency-Key: $key" -H "X-Correlation-Id: $key" -d "$body" "$@"
}
create "$trace" -i
create "$trace" -i
docker compose logs task-service assignment-service | grep "$trace"
```

**Остановка справочника.** Проверьте время ответа, статус 202 и состояние предохранителя. Служба назначений остаётся `UP`.

```sh
docker compose stop task-service
for n in 1 2 3 4 5 6 7; do
  create "$trace-offline-$n" -w '\nHTTP %{http_code}, %{time_total} s\n'
done
pending=$(create "$trace-offline-1" | jq -er '.id')
curl -sS "$ops/actuator/health" | jq '.status'
curl -sS "$ops/actuator/circuitbreakers" | jq '.circuitBreakers.catalog.state'
curl -sS "$ops/api/v1/assignments/$pending" | jq '{id,status,taskTitle,taskPriority}'
```

**Восстановление.** Дождитесь фоновой проверки. В назначении появятся статус `ASSIGNED` и снимок задачи.

```sh
docker compose start task-service
for n in $(seq 1 90); do
  assignment_state=$(curl -fsS "$ops/api/v1/assignments/$pending" | jq -r .status)
  [ "$assignment_state" = ASSIGNED ] && break
  sleep 2
done
curl -sS "$ops/api/v1/assignments/$pending" | jq '{id,status,taskTitle,taskPriority}'
curl -sS "$ops/actuator/circuitbreakerevents" | jq -r \
  '.circuitBreakerEvents[] | select(.type == "STATE_TRANSITION") | .stateTransition'
```

Для проверки задержек между попытками после `mvn verify`:

```sh
grep -h 'запроса к справочнику через' assignment-service/target/failsafe-reports/TEST-*.xml | head
```
