# 0033: Other apps' files are read and written, implemented from documentation and samples only

Status: accepted

## Context
A library takes years to build, and most people arrive with one elsewhere. They must be able to bring it and to leave with it. The other apps publish no shared format: each has its own backup or list, some documented, most not, and several are licensed under the GPL or the AGPL. Their files are untrusted input.

## Decision
- Tyba reads the backups and lists of the apps people come from, and writes the formats that other apps read.
- A format is implemented from its public documentation, from permissively licensed projects that describe it, and from sample files. The code of a GPL or AGPL app is never read for it. Test fixtures are made up or anonymized.
- The content says what a file is; its name helps only where the content does not, and the person is not asked.
- An import merges, never replaces, and the same file twice adds nothing that is still there. It shows what the file holds before it writes, and reports what stayed out and why.
- A work is never linked by a guess: with no known source it waits in *To link* until the person picks one. What a format cannot say is left out and named in the docs.
- Reading a file asks no network service. Only the person's consent fetches a list that maps a file's sources, and an extension gets only the links that it serves or that the person gave it.
- Size limits hold while a file is read, and a version the reader does not know is refused with its number.
- The lists of a signed-in tracker account come in like a file, once and only when asked ([ADR 0005](0005-opt-in-integrations.md)).
- Out of scope: other apps' settings, themes and extension code, and any other account.

What each format maps to and loses is in [docs/backup.md](../backup.md#importing-other-apps-files).

## Alternatives
- **Port the other apps' own readers:** exact, but their licences would bind Tyba's.
- **One interchange format:** no other app reads it.
- **A converter on the web:** the library would leave the device.
- **Match works by title:** two works share a name often enough to mark the wrong one as read.

## Consequences
- An app can change its format without notice, and a reader breaks until a new sample shows how.
- Some marks are estimates, as in Kotatsu, and the app says so before it writes.
- Each format costs a reader, fixtures and a section in the docs, kept for as long as the app is used.
