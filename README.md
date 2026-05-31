# Reservation System

동시 예약 요청에서 발생하는 오버부킹 문제를 재현하고, 여러 동시성 제어 전략을 비교하는 프로젝트입니다.

## 목표

- No Lock 환경에서 오버부킹이 발생하는 이유를 테스트로 재현
- Optimistic Lock, Pessimistic Lock, Redis Lua 방식의 정합성 비교
- Redis 선차감 이후 DB 저장 실패가 발생했을 때 보상 처리 설계
- k6 기반 부하 테스트로 처리량과 응답 시간을 비교할 수 있는 기반 마련

## 비교 전략

| 전략 | 목적 | 특징 |
| --- | --- | --- |
| `noLock` | 실패 기준선 | capacity 검증을 우회해 오버부킹을 의도적으로 재현 |
| `optimistic` | 낙관적 락 | `@Version` 충돌 감지 후 설정 기반 retry |
| `pessimistic` | 비관적 락 | DB row lock으로 순차 처리 |
| `redisLua` | Redis 원자적 재고 차감 | Lua script로 재고 확인과 차감을 한 번에 처리 |

## Redis Lua 보상 처리

Redis Lua 전략은 Redis 재고를 먼저 차감한 뒤 DB에 예약을 저장합니다.

```text
Redis 재고 차감 성공
-> DB 예약 저장 실패
-> Redis 재고 복구 시도
-> Redis 복구 실패
-> redis_stock_rollback_failures 테이블에 PENDING 저장
-> 스케줄러가 재시도
-> 성공 시 COMPLETED, 최대 횟수 초과 시 FAILED
```

보상 재시도 설정:

```yaml
reservation:
  redis:
    rollback-retry:
      enabled: true
      initial-delay-ms: 10000
      fixed-delay-ms: 30000
      max-attempts: 5
      batch-size: 50
```

## 실행

MySQL과 Redis만 Docker로 실행하고 애플리케이션은 로컬에서 실행:

```bash
docker compose up -d mysql redis
./gradlew bootRun
```

애플리케이션까지 Docker로 실행:

```bash
docker compose --profile app up --build
```

## 테스트

정합성 테스트:

```bash
./gradlew test --tests io.reservation.system.domain.reservation.ReservationConcurrencyTest
```

전체 테스트:

```bash
./gradlew test
```

## k6 부하 테스트

부하 테스트 파라미터의 의미:

| 파라미터 | 의미 |
| --- | --- |
| `CAPACITY` | 해당 슬롯이 성공시킬 수 있는 최대 예약 수 |
| `VUS` | 동시에 요청을 보내는 가상 사용자 수 |
| `DURATION` | 가상 사용자들이 반복 요청을 보내는 시간 |

예를 들어 `CAPACITY=1000`, `VUS=100`, `DURATION=30s`는 "30초 안에 100건을 성공시킨다"는 의미가 아닙니다. 100명의 가상 사용자가 30초 동안 계속 요청을 보내고, 그중 최대 1000건만 예약 성공해야 한다는 의미입니다. 1000건 이후의 요청은 재고 없음으로 거절되는 것이 정상입니다.

로컬에 k6가 설치되어 있으면:

```bash
k6 run \
  -e BASE_URL=http://localhost:8080 \
  -e STRATEGY=redisLua \
  -e CAPACITY=1000 \
  -e VUS=100 \
  -e DURATION=30s \
  k6/reservation-load-test.js
```

로컬에 k6가 없다면 Docker로 실행할 수 있습니다.

```bash
docker run --rm -i grafana/k6 run \
  -e BASE_URL=http://host.docker.internal:8080 \
  -e STRATEGY=redisLua \
  -e CAPACITY=1000 \
  -e VUS=100 \
  -e DURATION=30s \
  - < k6/reservation-load-test.js
```

전략별 비교:

```bash
for strategy in noLock optimistic pessimistic redisLua; do
  k6 run -e STRATEGY=$strategy -e CAPACITY=1000 -e VUS=100 -e DURATION=30s k6/reservation-load-test.js
done
```

주요 관찰 지표:

```text
success_reservations
rejected_reservations
unexpected_failures
http_req_duration p95/p99
http_req_failed
```

`noLock`은 성능 비교 우승 후보가 아니라 실패 기준선입니다. 처리량이 높더라도 오버부킹이 발생하면 예약 시스템에서는 사용할 수 없는 전략입니다.

## k6 실행 결과

실행 환경:

```text
Docker app + MySQL 8.0 + Redis 7.2
VUS=100
CAPACITY=1000
DURATION=10s
```

전략별 결과:

| 전략 | 성공 예약 | 거절 | p95 latency | http failed | 최종 상태 |
| --- | ---: | ---: | ---: | ---: | --- |
| `noLock` | 1,865 | 18,169 | 93.55ms | 0.00% | reservation=1,865, remaining=-865 |
| `optimistic` | 1,000 | 42,449 | 97.05ms | 0.00% | reservation=1,000, remaining=0 |
| `pessimistic` | 1,000 | 44,873 | 43.03ms | 0.00% | reservation=1,000, remaining=0 |
| `redisLua` | 1,000 | 255,800 | 8.2ms | 0.00% | reservation=1,000, redisStock=0 |

Redis Lua는 `DURATION=30s` 조건에서도 별도로 실행했습니다.

```text
VUS=100
CAPACITY=1000
DURATION=30s
success_reservations=1000
rejected_reservations=991350
http_req_duration p95=5.76ms
http_req_failed=0.00%
```

해석:

- `noLock`은 1000명을 초과한 1865건이 성공했고, `remainingCapacity=-865`가 되어 오버부킹이 재현되었습니다.
- `optimistic`, `pessimistic`, `redisLua`는 모두 성공 예약 수를 capacity인 1000건으로 제한했습니다.
- `redisLua`는 Redis 재고를 정합성 기준으로 사용하므로 DB의 `slots.remaining_capacity`를 직접 감소시키지 않습니다. 최종 재고는 Redis `stock:{slotId}` 값으로 확인합니다.
- 매진 이후의 409 응답은 예약 시스템에서 예상 가능한 거절 응답입니다. k6 스크립트는 200, 400, 409를 expected response로 처리합니다.
