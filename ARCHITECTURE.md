# Architecture


## Module dependencies

<!-- mstack:begin dependencies -->
| module | stage | imports |
|---|---|---|
| `**` | alpha | - |
| `extension-api` | beta | - |
| `core` | alpha | `extension-api` (beta), `testing` (alpha) |
| `testing` | alpha | `core` (alpha), `extension-api` (beta) |
| `ui` | alpha | `core` (alpha), `extension-api` (beta), `testing` (alpha) |
| `androidApp` | alpha | `core` (alpha), `extension-api` (beta), `ui` (alpha) |
| `desktopApp` | alpha | `core` (alpha), `extension-api` (beta), `testing` (alpha), `ui` (alpha) |
| `harness` | alpha | `core` (alpha), `extension-api` (beta) |
<!-- mstack:end dependencies -->
