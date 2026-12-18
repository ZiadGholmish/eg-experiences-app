// What the server says of this flow's booking: the one booking of PHONE (the guest's mobile, unique per platform,
// language and flow), read through the console's API as the stack's fixture staff account (seero-be
// stack/fixtures/V1__e2e_first_admin.sql; not a secret: the stack is local and fresh per run). Retries while the
// booking is not yet in STATUS, since the app shows a result as soon as it reads it, and the console reads the same row.
//
// Env: PHONE, STATUS (e.g. HELD, CONFIRMED), ADMIN_URL (the stack's admin, http://127.0.0.1:18082 by default).
// Leaves output.booking = { ref, status }; throws when the booking does not reach STATUS.
var admin = typeof ADMIN_URL === 'undefined' || !ADMIN_URL ? 'http://127.0.0.1:18082' : ADMIN_URL;
var xhr = { 'X-Requested-With': 'XMLHttpRequest', 'Content-Type': 'application/json' };

var signIn = http.post(admin + '/admin/auth/sign-in', {
  headers: xhr,
  body: JSON.stringify({ email: 'admin@e2e.seero.invalid', password: 'e2e-admin-password-not-secret' }),
});
if (signIn.status !== 200) throw new Error('staff sign-in: HTTP ' + signIn.status);
var token = json(signIn.body).data.session.accessToken;
var asStaff = { 'X-Requested-With': 'XMLHttpRequest', Authorization: 'Bearer ' + token };

// GraalJS in Maestro has no timers: each try is one round trip to the stack, so 40 tries cover a few seconds.
var found = null;
for (var tries = 0; tries < 40; tries++) {
  var page = http.get(admin + '/admin/bookings?phone=' + encodeURIComponent(PHONE), { headers: asStaff });
  if (page.status !== 200) throw new Error('bookings of ' + PHONE + ': HTTP ' + page.status);
  var items = json(page.body).data.items;
  if (items.length > 1) throw new Error(items.length + ' bookings of ' + PHONE + ': the flow expects one');
  found = items.length === 1 ? items[0] : null;
  if (found && found.status === STATUS) break;
}
if (!found) throw new Error('no booking of ' + PHONE);
if (found.status !== STATUS) throw new Error('booking ' + found.ref + ' is ' + found.status + ', not ' + STATUS);
output.booking = { ref: found.ref, status: found.status };
console.log('booking ' + found.ref + ' of ' + PHONE + ': ' + found.status);
