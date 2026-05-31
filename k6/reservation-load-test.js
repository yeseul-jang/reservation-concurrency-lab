import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter, Rate } from 'k6/metrics';

http.setResponseCallback(http.expectedStatuses(200, 400, 409));

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8080';
const STRATEGY = __ENV.STRATEGY || 'pessimistic';
const CAPACITY = Number(__ENV.CAPACITY || 1000);

export const successReservations = new Counter('success_reservations');
export const rejectedReservations = new Counter('rejected_reservations');
export const unexpectedFailures = new Counter('unexpected_failures');
export const reservationSuccessRate = new Rate('reservation_success_rate');

export const options = {
  scenarios: {
    reservations: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 100),
      duration: __ENV.DURATION || '30s',
    },
  },
  thresholds: {
    http_req_failed: ['rate<0.50'],
    http_req_duration: ['p(95)<1000'],
  },
};

function futureLocalDateTime(daysFromNow) {
  const date = new Date(Date.now() + daysFromNow * 24 * 60 * 60 * 1000);
  return date.toISOString().slice(0, 19);
}

export function setup() {
  const payload = JSON.stringify({
    name: `k6-${STRATEGY}-${Date.now()}`,
    totalCapacity: CAPACITY,
    startAt: futureLocalDateTime(1),
    endAt: futureLocalDateTime(2),
  });

  const response = http.post(`${BASE_URL}/api/v1/slots`, payload, {
    headers: { 'Content-Type': 'application/json' },
  });

  check(response, {
    'slot created': (res) => res.status === 200,
  });

  if (response.status !== 200) {
    throw new Error(`Failed to create slot: status=${response.status}, body=${response.body}`);
  }

  const slot = response.json();
  return { slotId: slot.id };
}

export default function (data) {
  const userId = (__VU * 1_000_000) + __ITER + 1;
  const payload = JSON.stringify({
    userId,
    strategy: STRATEGY,
  });

  const response = http.post(`${BASE_URL}/api/v1/slots/${data.slotId}/reservations`, payload, {
    headers: { 'Content-Type': 'application/json' },
  });

  const accepted = response.status === 200;
  const rejected = response.status === 409 || response.status === 400;

  if (accepted) {
    successReservations.add(1);
  } else if (rejected) {
    rejectedReservations.add(1);
  } else {
    unexpectedFailures.add(1);
  }

  reservationSuccessRate.add(accepted);

  check(response, {
    'reservation response is expected': () => accepted || rejected,
  });

  sleep(Number(__ENV.SLEEP_SECONDS || 0));
}

export function teardown(data) {
  const response = http.get(`${BASE_URL}/api/v1/slots/${data.slotId}`);
  if (response.status === 200) {
    const slot = response.json();
    console.log(`slotId=${data.slotId}, remainingCapacity=${slot.remainingCapacity}, strategy=${STRATEGY}`);
  }
}
