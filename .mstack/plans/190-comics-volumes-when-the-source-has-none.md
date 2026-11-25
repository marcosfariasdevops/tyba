# Comics: volumes when the source has none, and volumes of your own

Issue: #190 (http://localhost:3000/marcosfariasdev/tyba/issues/190)
Branch: `feat/190-own-volumes`

## Goal

Every comic gets a shelf of volumes: the source's, the chapters' volume numbers, blocks of N chapters, or volumes the user made, which replace the others (ADR 0088).

## Approach

Core decides the volumes with one pure function, `volumesOf`, and stores own volumes in a `custom_volumes` table (DB 36) carried by backups. The UI's shelf draws a list of `Volume` instead of sections; for cases other than the source's sections it walks every chapter first. Selection mode on chapter rows moves chapters into a volume.

## Steps

- [x] ADR 0088 and plan
- [x] core tests: volumesOf, own volume storage, block size pref, backup round trip, walking every chapter
- [x] core: Volume, CustomVolume, DB 36, Library functions, backup
- [x] ui: the shelf draws volumes; walk every chapter; download and read counts per volume
- [x] ui: New volume, volume menu (rename, range, cover, delete), Restore source volumes, chapter selection and Move to volume, Chapters per group setting
- [x] strings en, pt, zh; screenshots; STATE
