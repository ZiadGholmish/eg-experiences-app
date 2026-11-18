#!/usr/bin/env node
// ME-3: the e2e stack seen from the Maestro runner, over HTTP only (no dependencies: Node's fetch and crypto).
//
//   node maestro/support/stack.mjs setup      seeds this suite's host, trip and date through the console's API
//   node maestro/support/stack.mjs provider   serves the fake payment provider's "customer paid" on 127.0.0.1
//
// The flows run against bahr-be's `make e2e KEEP=1 ONLY=SEED` (fixed clock: Mon 4 Jan 2027, 08:00 Cairo; no internet).
// Fixed names, so a stack this suite already ran on is refused: start a fresh one (README → End to end).
import { createHmac } from 'node:crypto';
import { execFileSync } from 'node:child_process';
import { createServer } from 'node:http';

const ADMIN = process.env.E2E_ADMIN_URL ?? 'http://127.0.0.1:18082';
const API = process.env.E2E_API_URL ?? 'http://127.0.0.1:18084';
const PROVIDER_PORT = Number(process.env.PROVIDER_PORT ?? 18090);

/** bahr-be stack/fixtures/V1__e2e_first_admin.sql (not a secret: the stack is local and fresh per run). */
const SEED_ADMIN = { email: 'admin@e2e.bahr.invalid', password: 'e2e-admin-password-not-secret' };
const XHR = { 'X-Requested-With': 'XMLHttpRequest' };

/**
 * What the flows read (maestro/flows/*.yaml use the same names). One trip of the suite's own, so the flows never
 * share seats or names with bahr-be's catalogue: Thu 7 Jan 2027, 06:00, 20 seats; each flow books 2.
 */
export const WORLD = {
  host: { slug: 'maestro-host-lagoon', name: { ar: 'مراكب البحيرة', en: 'Lagoon Boats' }, phone: '+201000000710' },
  trip: {
    slug: 'maestro-sunrise-sail',
    title: { ar: 'إبحار الشروق في البرلس', en: 'Sunrise sail on Burullus' },
  },
  date: '2027-01-07',
  pricePiastres: 30_000,
  capacity: 20,
  /** SEED-01's trip whose photo this trip reuses (photos never load here: the asset host is unreachable). */
  photoFrom: 'e2e-lake-dawn',
};

async function call(base, method, path, { token, body } = {}) {
  const response = await fetch(`${base}${path}`, {
    method,
    headers: {
      ...XHR,
      'Accept-Language': 'en',
      ...(body ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const text = await response.text();
  const json = text ? JSON.parse(text) : {};
  if (!response.ok) throw new Error(`${method} ${path}: HTTP ${response.status} ${text}`);
  return json.data;
}

async function staffToken() {
  const signedIn = await call(ADMIN, 'POST', '/admin/auth/sign-in', { body: SEED_ADMIN });
  const token = signedIn?.session?.accessToken;
  if (!token) throw new Error(`staff sign-in: ${signedIn?.outcome}`);
  return token;
}

async function setup() {
  const clock = await fetch(`${API}/e2e/clock`);
  if (!clock.ok) throw new Error(`${API}/e2e/clock: HTTP ${clock.status} (is the e2e stack up?)`);
  const token = await staffToken();
  const used = await call(ADMIN, 'GET', `/admin/hosts?q=${WORLD.host.slug}`, { token });
  if (used.items.length > 0) {
    throw new Error(
      "This e2e stack already holds the Maestro suite's data. Start a fresh one: in bahr-be, " +
        '`make e2e-down && make e2e KEEP=1 ONLY=SEED SKIP_BUILD=1`.',
    );
  }
  const lake = (await call(ADMIN, 'GET', `/admin/trips?q=${WORLD.photoFrom}`, { token })).items.find(
    (t) => t.slug === WORLD.photoFrom,
  );
  if (!lake) throw new Error(`SEED-01's ${WORLD.photoFrom} is missing: was the stack started with ONLY=SEED?`);
  const listing = (await call(ADMIN, 'GET', `/admin/trips/${lake.id}`, { token })).listing;
  const photos = listing.photos.map(({ assetKey, width, height, role, alt, lqip }) => ({
    assetKey,
    width,
    height,
    role,
    alt,
    lqip,
  }));

  const host = await call(ADMIN, 'POST', '/admin/hosts', {
    token,
    body: { ...WORLD.host, kind: 'COMPANY', tripsRun: 0, commissionPlan: { type: 'PERCENT_PER_SEAT', value: 10 } },
  });
  await call(ADMIN, 'POST', `/admin/hosts/${host.id}/approve`, { token });
  const trip = await call(ADMIN, 'POST', '/admin/trips', {
    token,
    body: {
      hostId: host.id,
      slug: WORLD.trip.slug,
      listing: {
        pricePiastres: WORLD.pricePiastres,
        defaultCapacity: WORLD.capacity,
        durationMinutes: 360,
        departTime: '06:00',
        departurePlaceId: listing.departurePlaceId,
        destinationPlaceId: listing.destinationPlaceId,
        categories: listing.categories,
        nights: 0,
        featured: false,
        itinerary: [],
        inclusions: [],
        tips: [],
        features: { familyFriendly: true, womenOnly: false, halfDay: false, returnTime: '12:00' },
        translations: [
          {
            locale: 'ar',
            title: WORLD.trip.title.ar,
            deck: 'نطلع مع أول نور على البحيرة',
            meetingInstructions: 'عند البوابة الشمالية لمحطة رمسيس',
          },
          {
            locale: 'en',
            title: WORLD.trip.title.en,
            deck: 'Out on the lake with the first light',
            meetingInstructions: 'At the north gate of Ramses station',
          },
        ],
        photos,
      },
    },
  });
  await call(ADMIN, 'POST', `/admin/trips/${trip.id}/publish`, { token });
  await call(ADMIN, 'POST', `/admin/trips/${trip.id}/departures`, {
    token,
    body: { date: WORLD.date, departTime: '06:00', capacity: WORLD.capacity, minPax: 1 },
  });
  console.log(`seeded ${WORLD.trip.slug} (${WORLD.date}, ${WORLD.capacity} seats) for host ${WORLD.host.slug}`);
}

// ---------- the fake payment provider ----------

let webhookSecret;

/** e2e.sh makes the secret fresh per run and keeps it in the api container (`E2E_WEBHOOK_SECRET` overrides). */
function fakeWebhookSecret() {
  webhookSecret ??=
    process.env.E2E_WEBHOOK_SECRET ??
    execFileSync('docker', ['compose', '-p', 'bahr-e2e', 'exec', '-T', 'api', 'printenv', 'PAYMENT_FAKE_WEBHOOK_SECRET'], {
      encoding: 'utf8',
    }).trim();
  if (!webhookSecret) throw new Error('no PAYMENT_FAKE_WEBHOOK_SECRET in the bahr-e2e api container');
  return webhookSecret;
}

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

/**
 * The provider tells the server the payer paid: the booking of [phone] that waits for its payment (PAYMENT_PENDING,
 * found through the console), its payment's provider reference and amount as the server recorded them, sent back in
 * the fake provider's signed callback (bahr-be FakePaymentGateway). Waits until the booking reads CONFIRMED.
 */
async function pay(phone) {
  const token = await staffToken();
  let booking;
  for (let tries = 0; tries < 30 && !booking; tries++) {
    const page = await call(
      ADMIN,
      'GET',
      `/admin/bookings?phone=${encodeURIComponent(phone)}&status=PAYMENT_PENDING`,
      { token },
    );
    booking = page.items[0];
    if (!booking) await sleep(500);
  }
  if (!booking) throw new Error(`no booking of ${phone} waits for a payment`);
  const detail = await call(ADMIN, 'GET', `/admin/bookings/${booking.id}`, { token });
  const payment = detail.payments.find((p) => p.status === 'INITIATED');
  if (!payment) throw new Error(`booking ${detail.ref} has no payment under way`);
  const body = JSON.stringify({
    eventId: `maestro-evt-${detail.ref}`,
    paymentRef: payment.providerRef,
    outcome: 'SUCCEEDED',
    amount: payment.amount.amountPiastres,
    currency: payment.amount.currency,
    transactionId: `maestro-txn-${detail.ref}`,
  });
  const signature = createHmac('sha256', fakeWebhookSecret()).update(body).digest('hex');
  const sent = await fetch(`${API}/webhooks/fake`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', 'X-Fake-Signature': signature },
    body,
  });
  if (!sent.ok) throw new Error(`fake callback for ${detail.ref}: HTTP ${sent.status} ${await sent.text()}`);
  for (let tries = 0; tries < 60; tries++) {
    const now = await call(ADMIN, 'GET', `/admin/bookings/${booking.id}`, { token });
    if (now.status === 'CONFIRMED') return { ref: now.ref };
    await sleep(500);
  }
  throw new Error(`booking ${detail.ref} did not turn CONFIRMED`);
}

/** POST /pay {"phone": "…"} → 200 {"ref": "…"} once paid and confirmed, 500 with the reason otherwise. */
function provider() {
  createServer((request, response) => {
    let raw = '';
    request.on('data', (chunk) => (raw += chunk));
    request.on('end', async () => {
      const answer = (status, payload) => {
        response.writeHead(status, { 'Content-Type': 'application/json' });
        response.end(JSON.stringify(payload));
      };
      if (request.method === 'GET' && request.url === '/health') return answer(200, { ok: true });
      if (request.method !== 'POST' || request.url !== '/pay') return answer(404, { error: 'POST /pay only' });
      try {
        const { phone } = JSON.parse(raw || '{}');
        if (!phone) return answer(400, { error: 'phone is required' });
        const paid = await pay(phone);
        console.log(`paid ${paid.ref} (${phone})`);
        answer(200, paid);
      } catch (failure) {
        console.error(String(failure));
        answer(500, { error: String(failure) });
      }
    });
  }).listen(PROVIDER_PORT, '127.0.0.1', () => console.log(`fake provider on 127.0.0.1:${PROVIDER_PORT}`));
}

const command = process.argv[2];
if (command === 'setup') {
  try {
    await setup();
  } catch (failure) {
    console.error(failure instanceof Error ? failure.message : String(failure));
    process.exit(1);
  }
} else if (command === 'provider') {
  provider();
} else {
  console.error('usage: stack.mjs setup|provider');
  process.exit(2);
}
