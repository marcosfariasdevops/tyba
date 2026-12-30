# 0033: Other apps' files are read and written, implemented from documentation and samples only

Status: accepted

## Context
A library takes years to build, and most people arrive with one in another app. They must be able to bring it, and to leave with it. The other apps publish no shared format: each has its own backup or list, some documented, most not, and several are licensed under the GPL or the AGPL. Their files come from outside the app, so they are untrusted input.

## Decision
- Tyba reads the backups and lists of the apps people come from, and writes the formats that other apps read.
- A format is implemented from its public documentation, from permissively licensed projects that describe it, and from sample files. The code of a GPL or AGPL app is never read for it. Test fixtures are made up or anonymized.
- The content says what a file is, not its name or a question to the person.
- An import merges, never replaces, and the same file twice changes nothing. It shows what the file holds before it writes, and reports each entry that stayed out with the reason.
- Nothing is guessed. A work whose source is not known waits in *To link* until the person or a catalogue id settles it, and what a format cannot say is left out and named in the docs.
- Reading a file asks no network service. Only the person's consent fetches a list that maps a file's sources, and only links go to the extensions that serve their host.
- Size limits hold while a file is read, and a version the reader does not know is refused with its number.
- Out of scope: settings, themes and extensions of other apps, their accounts and logins, and reading a library back from a tracker's account ([ADR 0005](0005-opt-in-integrations.md)).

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
