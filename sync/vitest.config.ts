import { defineConfig } from "vitest/config";
import { randomBytes } from "node:crypto";
import { cloudflareTest, readD1Migrations } from "@cloudflare/vitest-plugin";

export default defineConfig(async () => {
  const migrations = await readD1Migrations("./migrations");
  return {
    plugins: [
      cloudflareTest({
        wrangler: { configPath: "./wrangler.toml" },
        miniflare: {
          d1Databases: ["DB"],
          bindings: {
            TEST_MIGRATIONS: migrations,
            // Secrets factices, tirés à chaque lancement.
            SEAL_KEY: randomBytes(32).toString("base64"),
            PEPPER: randomBytes(32).toString("base64url"),
            SESSION_SECRET: randomBytes(32).toString("base64url"),
            RELEASE_TOKEN: "jeton-de-publication-de-test",
          },
        },
      }),
    ],
    test: { setupFiles: ["./test/setup.ts"], include: ["test/**/*.test.ts"] },
  };
});
