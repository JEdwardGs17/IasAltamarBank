import http from 'k6/http';
import { check } from 'k6';

const BASE_URL = __ENV.BASE_URL || 'http://localhost:8081';
const TRANSFERS_URL = `${BASE_URL}/v1/transferencias`;

const SENDERS = [
  { clientId: 'E-9001', sourceAccount: '8800004417', destinationAccount: '4570033307' },
  { clientId: 'E-9002', sourceAccount: '8800009263', destinationAccount: '4570018821' },
  { clientId: 'C-1001', sourceAccount: '4570018821', destinationAccount: '4570033307' },
  { clientId: 'C-2002', sourceAccount: '4570033307', destinationAccount: '4570026134' },
];

export const options = {
  scenarios: {
    history: {
      executor: 'constant-vus',
      exec: 'getHistory',
      vus: 50,
      duration: '30s',
      tags: { endpoint: 'get' },
    },
    transfers: {
      executor: 'constant-vus',
      exec: 'createTransfer',
      vus: 50,
      duration: '30s',
      startTime: '35s',
      tags: { endpoint: 'post' },
    },
  },
  thresholds: {
    'http_req_duration{endpoint:get}': ['p(95)<200'],
    'http_req_duration{endpoint:post}': ['p(95)<300'],
  },
};

export function getHistory() {
  const headers = { 'X-Cliente-Id': 'E-9001' };
  const firstPage = http.get(`${TRANSFERS_URL}?sourceAccount=8800004417&limit=20`, { headers });
  check(firstPage, { 'history page is 200': (response) => response.status === 200 });

  const nextCursor = firstPage.json('nextCursor');
  const nextPage = http.get(`${TRANSFERS_URL}?sourceAccount=8800004417&limit=20&cursor=${nextCursor}`, { headers });
  check(nextPage, { 'next page is 200': (response) => response.status === 200 });
}

export function createTransfer() {
  const sender = SENDERS[__VU % SENDERS.length];
  const response = http.post(
    TRANSFERS_URL,
    JSON.stringify({
      sourceAccount: sender.sourceAccount,
      destinationAccount: sender.destinationAccount,
      amount: 1000,
    }),
    {
      headers: {
        'Content-Type': 'application/json',
        'X-Cliente-Id': sender.clientId,
        'Idempotency-Key': randomUuid(),
      },
    },
  );
  check(response, { 'transfer is processed': (r) => r.status === 201 || r.status === 422 });
}

function randomUuid() {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (character) => {
    const random = (Math.random() * 16) | 0;
    return (character === 'x' ? random : (random & 0x3) | 0x8).toString(16);
  });
}
