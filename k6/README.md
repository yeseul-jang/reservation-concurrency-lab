# k6 Reservation Load Test

Run one strategy at a time so the result is easy to compare.

If k6 is installed locally:

```bash
k6 run \
  -e BASE_URL=http://localhost:8080 \
  -e STRATEGY=redisLua \
  -e CAPACITY=1000 \
  -e VUS=100 \
  -e DURATION=30s \
  k6/reservation-load-test.js
```

If k6 is not installed locally:

```bash
docker run --rm -i grafana/k6 run \
  -e BASE_URL=http://host.docker.internal:8080 \
  -e STRATEGY=redisLua \
  -e CAPACITY=1000 \
  -e VUS=100 \
  -e DURATION=30s \
  - < k6/reservation-load-test.js
```

Supported strategies:

```text
noLock
optimistic
pessimistic
redisLua
```

Recommended comparison:

```bash
for strategy in noLock optimistic pessimistic redisLua; do
  k6 run -e STRATEGY=$strategy -e CAPACITY=1000 -e VUS=100 -e DURATION=30s k6/reservation-load-test.js
done
```

Read these metrics together:

```text
success_reservations
rejected_reservations
unexpected_failures
http_req_duration p95/p99
http_req_failed
```

`noLock` is a failure baseline. High throughput does not mean it is correct if it overbooks.
