import assert from "node:assert/strict";
import { test } from "node:test";
import { type Lang, languages, texts } from "../src/i18n.ts";

const shape = (value: unknown): unknown => {
  if (Array.isArray(value)) return value.map(shape);
  if (value && typeof value === "object") return Object.fromEntries(Object.entries(value).sort().map(([k, v]) => [k, shape(v)]));
  return typeof value === "string" ? [...value.matchAll(/\{\w+\}/g)].map((m) => m[0]).sort().join() : typeof value;
};

for (const lang of Object.keys(languages) as Lang[]) {
  test(`${lang} has every text of the page, with the same values to fill in`, () => {
    assert.deepEqual(shape(texts[lang]), shape(texts.en));
  });

  test(`${lang} has no empty text`, () => {
    assert.doesNotMatch(JSON.stringify(texts[lang]), /"\s*"/);
  });
}
