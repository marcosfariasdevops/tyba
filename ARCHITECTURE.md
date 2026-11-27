# Architecture


## Module dependencies

<!-- mstack:begin dependencies -->
| module | stage | imports |
|---|---|---|
| `**` | alpha | - |
| `extension-api` | beta | - |
| `sharedLogic` | beta | `extension-api` (beta), `testing` (beta) |
| `testing` | beta | `extension-api` (beta), `sharedLogic` (beta) |
| `sharedUI` | alpha | `extension-api` (beta), `sharedLogic` (beta), `testing` (beta) |
| `androidApp` | alpha | `extension-api` (beta), `sharedLogic` (beta), `sharedUI` (alpha) |
| `desktopApp` | alpha | `extension-api` (beta), `sharedLogic` (beta), `sharedUI` (alpha), `testing` (beta) |
| `harness` | alpha | `extension-api` (beta), `sharedLogic` (beta) |
<!-- mstack:end dependencies -->
