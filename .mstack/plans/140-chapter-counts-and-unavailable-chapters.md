# Chapter counts and unavailable chapters (API 1.29.0)

Issue: #140 (http://localhost:3000/marcosfariasdev/tyba/issues/140)
Branch: `feat/140-chapter-availability`

## Goal

A source can show counts (views, likes, comments) for an entry and list one it cannot open, with a reason (API 1.29.0).

## Approach

Additive `Item.stats` and `Item.unavailable`, carried on `PlayItem`. `Opening.Unavailable` is the single refusal point for reader and player taps. SectionWalk skips unavailable entries; the followed-series feed drops them; the series page shows stats and marks them.

## Steps

- [x] Fix the failing jvm checks of the WIP
- [x] Cover any scope the WIP misses (next/previous, feed, tap, fixture)
- [x] Tests: ApiV29Test, ChapterAvailabilityTest, EntryStatusTest, ReaderRoutingTest
- [x] Full gate and mstack check
