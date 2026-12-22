# Design in Penpot

Tyba's screens are planned in one Penpot file, on [penpot.app](https://design.penpot.app). Agents read and edit it through Penpot's official MCP server, [`@penpot/mcp`](https://www.npmjs.com/package/@penpot/mcp), with no wrapper of our own.

The frames are drawn by the code in `design/`, which makes the whole file at once and an image of each frame in `design/frames`. Work from those images: they need no Penpot, no open tab and no key.

## Change the frames

- **A new screen or a big change** goes in `design/screens`, drawn with the pieces of `design/kit.mjs`. `cd design && npm ci && node build.mjs` writes the images and the `.penpot` file (not committed) in seconds; `CHROMIUM` names the browser when Playwright finds none. The owner imports that file from the project's menu in Penpot, where it arrives as a new file: the last one imported is the current one.
- **Reading or a small edit** of the open file can go through the MCP server, below. Do not draw whole frames through it: a frame is hundreds of calls, and the tab stops answering while Penpot works through them.
- An approved change made by hand in Penpot goes back into `design/screens`, or the next build loses it.

## Limits

- The server works on a file open in the Penpot editor: the browser tab and the plugin's panel must stay open for the whole session. It is no headless API.
- CI cannot use it, so no check compares the app with a frame.
- Its `execute_code` tool runs any code against the open file, writes included. Open only the Tyba file, or a copy to try something out.

## Connect

1. Start the server, on Node 20 or later (tested by Penpot on 22), and leave it running:

   ```sh
   npx -y @penpot/mcp@2.20.0
   ```

   The version is pinned: Penpot asks for the release that matches the Penpot it talks to, and choosing between sessions (below) needs this one, while npm's `latest` tag is still 2.15.4. Raise it here when penpot.app moves on.
2. In Penpot, open the Tyba file, load the plugin from `http://localhost:4400/manifest.json` in the Plugins menu, open it and press "Connect to MCP server". A Chromium browser asks for permission to reach the local network; allow it.
3. Add the server to the agent, in the person's own configuration, not the repository's:

   ```sh
   claude mcp add --transport http penpot http://localhost:4401/mcp
   codex mcp add penpot --url http://localhost:4401/mcp
   ```

The server listens on `localhost` only, so an agent in a cloud session cannot reach it.

### From a cloud session

Use Penpot's hosted server ([Penpot's guide](https://help.penpot.app/mcp/)):

1. Turn on the MCP server in the Penpot account, which gives an address with a personal key.
2. Add that address as a custom connector in the agent's account ([claude.ai connectors](https://claude.ai/customize/connectors)). Never put it in this repository, an issue, a pull request or a chat, and the same goes for a share link that opens the file.
3. Open the Tyba file in Penpot and connect it to the MCP server from its menu. Until then every call answers "No Penpot sessions are connected".

## Work in a session

- **Pick the session.** With one tab connected the server uses it. With several it lists their ids and refuses to guess: the person copies the id from the plugin's panel of the right tab and gives it to the agent.
- **Read first.** The first call of a session is read-only: `high_level_overview`, then an `execute_code` that only lists the file's name, pages and components. Check the name before any write, since another file may be the one open.
- **Export to compare.** `export_shape` gives a frame as an image, to set beside a screenshot of the same size and theme.
- **After a timeout read the page first.** A call has about 60 seconds, and one that ran out may still have saved its changes, so repeating it can draw them twice.
- **"Tab appears to be suspended"** means the browser put the Penpot tab to sleep: bring it to the front and keep it visible while the agent draws.
