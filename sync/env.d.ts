declare namespace Cloudflare {
  interface Env {
    /** Durable Object qui garde toutes les données du site (SQLite). */
    TITI_STORE: DurableObjectNamespace<import("./src/store").TitiStore>;
    /** Secret : clé AES-256 (base64, 32 octets) qui chiffre les listes. */
    SEAL_KEY: string;
    /** Secret : poivre des empreintes HMAC (clés d'appareil, codes). */
    PEPPER: string;
    /** Secret : clé de signature des cookies de session. */
    SESSION_SECRET: string;
    /** Secret : jeton de publication des versions de l'appli. */
    RELEASE_TOKEN: string;
  }
}
