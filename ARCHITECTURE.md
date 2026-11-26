# Architecture


## Module dependencies

<!-- mstack:begin dependencies -->
| module | stage | imports |
|---|---|---|
| `**` | alpha | - |
| `extension-api` | beta | - |
| `core` | beta | `extension-api` (beta), `testing` (beta) |
| `testing` | beta | `core` (beta), `extension-api` (beta) |
| `ui` | alpha | `core` (beta), `extension-api` (beta), `testing` (beta) |
| `androidApp` | alpha | `core` (beta), `extension-api` (beta), `ui` (alpha) |
| `desktopApp` | alpha | `core` (beta), `extension-api` (beta), `testing` (beta), `ui` (alpha) |
| `harness` | alpha | `core` (beta), `extension-api` (beta) |
<!-- mstack:end dependencies -->
