---
id: 003.1
title: Chat an extension declares but has switched off - ChatEndpoint.unavailable, no socket, a notice in the chat tab
wave: 003
depends_on: [002.1]
---

## Goal
Let an extension keep its chat code and the `chat` capability while chat does not work (Kick: its public Pusher key is dead and the new realtime credentials endpoint is not reachable anonymously), so the app shows the Chat tab with a clear notice instead of connecting, retrying and failing. Additive change inside API 1.9.0 (not released yet: no version bump).

Contract: `chat(id)` may return `{ unavailable: "<reason>" }` instead of a URL. The host then opens no socket, never calls `chatParse`, does not retry, and the Chat tab shows "Live chat is unavailable for now" plus the extension's reason.

## Scope
In: `ChatEndpoint` gets `unavailable: String? = null` and `url` becomes optional (`String? = null`; exactly one of them must be set, else the call fails as a malformed result); `ExtensionRuntime.chat` skips the URL allowlist check when `unavailable` is set; `chatSession` emits a new `ChatEvent.Unavailable(reason)` once and ends (no Connecting loop, no backoff); `ChatPanel` shows it; strings in en, pt, zh; harness `record-chat` records the endpoint and stops without connecting when `unavailable` is set (replay still compares the `chat` output); ADR 0010 and ADR 0002's `## API 1.9.0` section say so (one sentence each, with the TS shape `interface ChatEndpoint { url?: string; send?: string[]; unavailable?: string }`).
Out: tyba-extensions (a later batch there uses it), any other UI change, version bumps.

## Files
- `extension-api/src/commonMain/kotlin/Api.kt`
- `core/src/commonMain/kotlin/extension/Runtime.kt`
- `core/src/commonMain/kotlin/extension/Chat.kt`
- `core/src/commonTest/kotlin/extension/ChatTest.kt`
- `harness/src/main/kotlin/Harness.kt`
- `harness/src/test/kotlin/HarnessTest.kt`
- `ui/src/commonMain/kotlin/player/ChatPanel.kt`
- `ui/src/commonMain/composeResources/values/strings_chat.xml`
- `ui/src/commonMain/composeResources/values-pt/strings_chat.xml`
- `ui/src/commonMain/composeResources/values-zh/strings_chat.xml`
- `docs/adr/0010-live-chat.md`
- `docs/adr/0002-extension-format.md`

## Steps
Read `AGENTS.md`, `docs/adr/0010-live-chat.md`, and the files above first. Commit at each step.

1. `Api.kt` (line ~165): `data class ChatEndpoint(val url: String? = null, val send: List<String> = emptyList(), val unavailable: String? = null)`; update its KDoc.
2. `Runtime.kt` `chat()` (line ~115): if `ep.unavailable != null` return `ep` as is (no URL check; `url` ignored). If both are null, throw `ChatUrlRejected("${manifest.id}.chat: no url")`. Otherwise keep the current allowlist check.
3. `Chat.kt`: add `data class Unavailable(val reason: String) : ChatEvent`. In `chatSession`, after `rt.chat(itemId)`: if `ep.unavailable != null`, `send(ChatEvent.Unavailable(it))` and `return@channelFlow` before connecting. Fix the `ep.url` uses for the nullable type (`ep.url!!` is fine after the check in Runtime, or pass a non-null local).
4. `ChatTest.kt`: tests that an endpoint with `unavailable` emits `Connecting` then `Unavailable(reason)` only, never calls the connector and never calls `chatParse`; and that `{}` (neither field) ends in `Failed`. Use the existing in-memory connector and runtime fakes of this file.
5. `Harness.kt` `recordChat` (line ~86): when the endpoint has `unavailable`, record no frames and stop (the recording keeps the `chat` exchange output); replay must pass on it. Add a `HarnessTest` case.
6. `ChatPanel.kt`: `status is ChatEvent.Unavailable -> stringResource(Res.string.chat_unavailable) + ": " + status.reason` (or a two-line notice: title, then reason in `bodySmall`); no "latest" button, no list. Strings: en "Live chat is unavailable for now", pt "O chat ao vivo está indisponível por enquanto", zh "直播聊天暂时不可用".
7. ADR 0010 + ADR 0002 `## API 1.9.0`: one sentence each on `unavailable` and the TS shape above.

## Acceptance
```sh
ANDROID_HOME=${ANDROID_HOME:-$HOME/.local/opt/android-sdk} ./gradlew :extension-api:compileKotlinJvm :core:jvmTest :core:compileAndroidMain :harness:test :harness:installDist :ui:compileKotlinJvm :ui:compileAndroidMain :desktop:compileTestKotlinJvm
harness/build/install/tyba-harness/bin/tyba-harness replay harness/fixtures/fake-channel
grep -q 'val unavailable: String? = null' extension-api/src/commonMain/kotlin/Api.kt
grep -q 'class Unavailable' core/src/commonMain/kotlin/extension/Chat.kt
grep -q 'chat_unavailable' ui/src/commonMain/composeResources/values-pt/strings_chat.xml
grep -q 'unavailable?: string' docs/adr/0010-live-chat.md
```

## Risks
- Making `url` nullable touches every reader of `ChatEndpoint.url` (core, harness, tests): compile all modules listed in Acceptance.
- Gradle is slow: run long builds in the background; stop the daemons at the end.
