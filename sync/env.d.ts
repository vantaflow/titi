declare namespace Cloudflare {
  interface Env {
    DB: D1Database;
    /** Secret : clé AES-256 (base64, 32 octets) qui chiffre les listes. */
    SEAL_KEY: string;
    /** Secret : poivre des empreintes HMAC (clés d'appareil, codes). */
    PEPPER: string;
    /** Secret : clé de signature des cookies de session. */
    SESSION_SECRET: string;
    /** Secret : jeton de publication des versions de l'appli. */
    RELEASE_TOKEN: string;
    // Tests uniquement
    TEST_MIGRATIONS: import("@cloudflare/vitest-plugin").D1Migration[];
  }
}
