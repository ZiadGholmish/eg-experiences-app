#!/usr/bin/env node
// ME-3: the e2e stack seen from the Maestro runner, over HTTP only (no dependencies: Node's fetch).
//
//   node maestro/support/stack.mjs setup      seeds this suite's host, trip and date through the console's API
//
// Paying needs nothing from the runner (ME-3c): the stack serves the fake provider's checkout page, whose buttons post
// the provider's callback themselves.
//
// The flows run against seero-be's `make e2e KEEP=1 ONLY=SEED` (fixed clock: Mon 4 Jan 2027, 08:00 Cairo; no internet).
// Fixed names, so a stack this suite already ran on is refused: start a fresh one (README → End to end).

const ADMIN = process.env.E2E_ADMIN_URL ?? 'http://127.0.0.1:18082';
const API = process.env.E2E_API_URL ?? 'http://127.0.0.1:18084';

/** seero-be stack/fixtures/V1__e2e_first_admin.sql (not a secret: the stack is local and fresh per run). */
const SEED_ADMIN = { email: 'admin@e2e.seero.invalid', password: 'e2e-admin-password-not-secret' };
const XHR = { 'X-Requested-With': 'XMLHttpRequest' };

/**
 * What the flows read (maestro/flows/*.yaml use the same names). One trip of the suite's own, so the flows never
 * share seats or names with seero-be's catalogue: Thu 7 Jan 2027, 06:00, 40 seats. Each booking flow takes 2, and the
 * failure flows keep theirs held: 4 booking flows × 2 languages × 2 platforms = 32 seats in one run.
 */
export const WORLD = {
  host: { slug: 'maestro-host-lagoon', name: { ar: 'مراكب البحيرة', en: 'Lagoon Boats' }, phone: '+201000000710' },
  trip: {
    slug: 'maestro-sunrise-sail',
    title: { ar: 'إبحار الشروق في البرلس', en: 'Sunrise sail on Burullus' },
  },
  date: '2027-01-07',
  pricePiastres: 30_000,
  capacity: 40,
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
      "This e2e stack already holds the Maestro suite's data. Start a fresh one: in seero-be, " +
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

const command = process.argv[2];
if (command === 'setup') {
  try {
    await setup();
  } catch (failure) {
    console.error(failure instanceof Error ? failure.message : String(failure));
    process.exit(1);
  }
} else {
  console.error('usage: stack.mjs setup');
  process.exit(2);
}
