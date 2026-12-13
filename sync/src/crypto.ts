// Aléa, empreintes HMAC et chiffrement AES-256-GCM des listes.
import type { Env } from "./env";

/** Alphabet des codes télé : 32 symboles sans 0, 1, I ni O (pas de confusion à la lecture). */
export const CODE_ALPHABET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";

const enc = new TextEncoder();
const dec = new TextDecoder();

export function b64u(bytes: Uint8Array): string {
  let s = "";
  for (const b of bytes) s += String.fromCodePoint(b);
  return btoa(s).replaceAll("+", "-").replaceAll("/", "_").replace(/=+$/, "");
}

export function fromB64u(s: string): Uint8Array {
  const bin = atob(s.replaceAll("-", "+").replaceAll("_", "/"));
  return Uint8Array.from(bin, (c) => c.codePointAt(0) ?? 0);
}

/** Code de `len` caractères de CODE_ALPHABET (32 symboles : 5 bits par octet, sans biais). */
export function randomCode(len: number): string {
  return [...crypto.getRandomValues(new Uint8Array(len))].map((b) => CODE_ALPHABET[b & 31]).join("");
}

/** 32 octets aléatoires en base64url. */
export function randomToken(): string {
  return b64u(crypto.getRandomValues(new Uint8Array(32)));
}

export function randomHex(bytes: number): string {
  return [...crypto.getRandomValues(new Uint8Array(bytes))].map((b) => b.toString(16).padStart(2, "0")).join("");
}

export async function hmacHex(secret: string, data: string): Promise<string> {
  const key = await crypto.subtle.importKey("raw", enc.encode(secret), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  const sig = new Uint8Array(await crypto.subtle.sign("HMAC", key, enc.encode(data)));
  return [...sig].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** Comparaison en temps constant (longueurs différentes : faux tout de suite, la longueur n'est pas secrète). */
export function timingSafeEqual(a: string, b: string): boolean {
  if (a.length !== b.length) return false;
  let diff = 0;
  for (let i = 0; i < a.length; i++) diff |= (a.codePointAt(i) ?? 0) ^ (b.codePointAt(i) ?? 0);
  return diff === 0;
}

async function sealKey(env: Pick<Env, "SEAL_KEY">): Promise<CryptoKey> {
  const raw = Uint8Array.from(atob(env.SEAL_KEY), (c) => c.codePointAt(0) ?? 0);
  if (raw.length !== 32) throw new Error("SEAL_KEY doit faire 32 octets");
  return crypto.subtle.importKey("raw", raw, "AES-GCM", false, ["encrypt", "decrypt"]);
}

/** Chiffre `value` (JSON) ; l'AAD lie le chiffré à son contexte (ex. list:<appareil>:<liste>). */
export async function seal(env: Pick<Env, "SEAL_KEY">, value: unknown, aad: string): Promise<string> {
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ct = new Uint8Array(
    await crypto.subtle.encrypt({ name: "AES-GCM", iv, additionalData: enc.encode(aad) }, await sealKey(env), enc.encode(JSON.stringify(value))),
  );
  const out = new Uint8Array(iv.length + ct.length);
  out.set(iv);
  out.set(ct, iv.length);
  return b64u(out);
}

export async function unseal<T>(env: Pick<Env, "SEAL_KEY">, blob: string, aad: string): Promise<T> {
  const raw = fromB64u(blob);
  const pt = await crypto.subtle.decrypt(
    { name: "AES-GCM", iv: raw.slice(0, 12), additionalData: enc.encode(aad) },
    await sealKey(env),
    raw.slice(12),
  );
  return JSON.parse(dec.decode(pt)) as T;
}
