#!/usr/bin/env node
// ME-3: every copy selector in maestro/flows/scripts/strings.js still matches core:localization (both languages).
// The flows match some elements by their text; a changed string would otherwise surface only as a flow that cannot
// find its button. Runs the script as Maestro would (LANG and `output` as globals), then compares with strings.xml.
//
//   node maestro/support/check-strings.mjs        exit 0 when all match, 1 with the differences
import { readFileSync } from 'node:fs';
import { runInNewContext } from 'node:vm';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..', '..');
const resources = join(root, 'core/localization/src/commonMain/composeResources');
const files = { en: join(resources, 'values/strings.xml'), ar: join(resources, 'values-ar/strings.xml') };

const unescape = (text) =>
  text
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&quot;/g, '"')
    .replace(/&apos;/g, "'")
    .replace(/&amp;/g, '&');

function resourceStrings(file) {
  const found = new Map();
  for (const match of readFileSync(file, 'utf8').matchAll(/<string name="([^"]+)"[^>]*>([\s\S]*?)<\/string>/g)) {
    found.set(match[1], unescape(match[2]));
  }
  return found;
}

const context = { LANG: 'ar', output: {} };
runInNewContext(readFileSync(join(root, 'maestro/flows/scripts/strings.js'), 'utf8'), context);
const { keys, all } = context.output;

const problems = [];
for (const lang of ['ar', 'en']) {
  const xml = resourceStrings(files[lang]);
  for (const [name, key] of Object.entries(keys)) {
    const expected = xml.get(key);
    const used = all[lang][name];
    if (expected === undefined) problems.push(`${lang}: ${key} (${name}) is not in ${files[lang]}`);
    else if (expected !== used) problems.push(`${lang}: ${name} is "${used}", but ${key} is "${expected}"`);
  }
}
if (problems.length > 0) {
  console.error(`strings.js is out of step with core:localization:\n  ${problems.join('\n  ')}`);
  process.exit(1);
}
console.log(`strings.js matches core:localization (${Object.keys(keys).length} strings, ar and en)`);
