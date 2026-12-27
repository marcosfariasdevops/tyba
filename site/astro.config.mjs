import { defineConfig } from "astro/config";

export default defineConfig({
  site: "https://marcosfariasdevops.github.io",
  base: "/tyba",
  trailingSlash: "always",
  // why: a telemetry-free page needs no client runtime; Astro ships only the inline scripts of the components
  devToolbar: { enabled: false },
});
