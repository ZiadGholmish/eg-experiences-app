// The app's copy a flow has to match where the element has no test tag: a modal sheet (its own window on Android, where
// test tags are not resource ids) or a label set by the design system. LANG is the flow's `-e LANG=ar|en`.
//
// `keys` names each entry's string in core:localization (values/strings.xml, values-ar/strings.xml); run.sh checks every
// one against both files before a run (maestro/support/check-strings.mjs), so a changed copy fails at once, not mid-flow.
// `total` is not a resource: it is SeeroFormat.money of the server's total for the flows' 2 × 300 EGP.
var keys = {
  morePeople: 'booking_party_increase',
  later: 'auth_profile_later',
  profileTab: 'tab_profile',
  homeTab: 'tab_home',
  notNow: 'push_prompt_not_now',
  declined: 'error_payment_declined',
  tryAgain: 'error_generic',
};
var strings = {
  ar: {
    morePeople: 'زوّد العدد',
    later: 'بعدين',
    profileTab: 'حسابي',
    homeTab: 'الرئيسية',
    notNow: 'مش دلوقتي',
    declined: 'الدفع متمش. جرّب تاني أو ادفع بطريقة تانية.',
    tryAgain: 'حدث خطأ ما. حاول مرة أخرى.',
    total: '600 ج.م',
  },
  en: {
    morePeople: 'More people',
    later: 'Later',
    profileTab: 'Profile',
    homeTab: 'Home',
    notNow: 'Not now',
    declined: 'Your payment didn’t go through. Try again, or pay another way.',
    tryAgain: 'Something went wrong. Try again.',
    total: '600 EGP',
  },
};
// SHOWN (runScript env) is the language on screen now, when it is not yet LANG: a fresh install starts in Arabic.
var shown = typeof SHOWN === 'undefined' || !SHOWN ? LANG : SHOWN;
if (!strings[shown]) throw new Error('LANG must be ar or en, not ' + shown);
output.t = strings[shown];
output.keys = keys;
output.all = strings;
