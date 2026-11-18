// The fake payment provider's "the payer paid" (maestro/support/stack.mjs provider): finds the booking of PHONE that
// waits for its payment and sends the provider's signed callback, then answers once the server reads it CONFIRMED.
var port = typeof PROVIDER_PORT === 'undefined' ? '18090' : PROVIDER_PORT;
var response = http.post('http://127.0.0.1:' + port + '/pay', {
  headers: { 'Content-Type': 'application/json' },
  body: JSON.stringify({ phone: PHONE }),
});
if (response.status !== 200) throw new Error('fake provider: HTTP ' + response.status + ' ' + response.body);
output.ref = json(response.body).ref;
console.log('paid ' + output.ref);
