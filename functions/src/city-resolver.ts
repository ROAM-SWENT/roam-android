/*
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

import { DocumentReference, FieldValue, Firestore } from "firebase-admin/firestore";

/** Validated geographic coordinates with latitude in [-90, 90] and longitude in [-180, 180]. */
export interface ValidCoordinates {
  readonly latitude: number;
  readonly longitude: number;
}

/**
 * Reverse-geocoding function mapping coarsened coordinates to a raw city and country pair, or
 * `null` when resolution yields no usable result. May throw {@link TransientCityLookupError} on
 * temporary upstream/network failures.
 */
export type CityLookup = (
  coords: ValidCoordinates,
) => Promise<{ city: string; country: string } | null>;

/** Injectable clock and delay dependencies for {@link createRateLimitedLookup}. */
export interface RateLimiterDeps {
  readonly now?: () => number;
  readonly sleep?: (ms: number) => Promise<void>;
}

/**
 * Error indicating a temporary reverse-geocoding failure (HTTP 429, HTTP 5xx, network failure, or
 * request timeout/abort) that callers should retry rather than treating as an unresolvable
 * location.
 */
export class TransientCityLookupError extends Error {
  constructor(message: string, options?: ErrorOptions) {
    super(message, options);
    this.name = "TransientCityLookupError";
    Object.setPrototypeOf(this, new.target.prototype);
  }
}

const NOMINATIM_REVERSE_URL = "https://nominatim.openstreetmap.org/reverse";
const NOMINATIM_USER_AGENT = "RoamAndroid/1.0";
const LOOKUP_TIMEOUT_MS = 5000;
const COARSEN_SCALE = 1000;
const DEFAULT_LOOKUP_MIN_INTERVAL_MS = 1100;
const CITY_GEOCODE_CACHE_COLLECTION = "cityGeocodeCache";

interface NominatimAddress {
  readonly city?: unknown;
  readonly town?: unknown;
  readonly village?: unknown;
  readonly municipality?: unknown;
  readonly county?: unknown;
  readonly country?: unknown;
}

/**
 * Validates and extracts finite geographic coordinates from an untrusted `location` value.
 *
 * @param location Raw `location` field from a saved guide document.
 * @returns Validated coordinates, or `null` if missing, non-finite, or out of range.
 */
export function extractValidCoordinates(location: unknown): ValidCoordinates | null {
  if (typeof location !== "object" || location === null) {
    return null;
  }
  const { latitude, longitude } = location as { latitude?: unknown; longitude?: unknown };
  if (
    typeof latitude !== "number" ||
    typeof longitude !== "number" ||
    !Number.isFinite(latitude) ||
    !Number.isFinite(longitude) ||
    latitude < -90 ||
    latitude > 90 ||
    longitude < -180 ||
    longitude > 180
  ) {
    return null;
  }
  return { latitude, longitude };
}

function roundToThreeDecimals(value: number): number {
  return Math.round(value * COARSEN_SCALE) / COARSEN_SCALE || 0;
}

/**
 * Rounds coordinates to 3 decimal places (~110 m precision), matching Android's
 * `Coordinates.coarsened()`.
 *
 * @param coords Validated geographic coordinates.
 * @returns Coarsened coordinates rounded to 3 decimal places.
 */
export function coarsenCoordinates(coords: ValidCoordinates): ValidCoordinates {
  return {
    latitude: roundToThreeDecimals(coords.latitude),
    longitude: roundToThreeDecimals(coords.longitude),
  };
}

/**
 * Normalizes a city and country pair into a canonical city key (`"city|country"` or `"city"`).
 *
 * @param city Raw city or locality name.
 * @param country Raw country name (may be empty).
 * @returns Lowercased canonical key, or `null` when `city` is empty after trimming.
 */
export function normalizeCityKey(city: string, country: string): string | null {
  const normalizedCity = city.trim().toLowerCase();
  if (normalizedCity.length === 0) {
    return null;
  }
  const normalizedCountry = country.trim().toLowerCase();
  return normalizedCountry.length > 0 ? `${normalizedCity}|${normalizedCountry}` : normalizedCity;
}

function firstNonEmptyString(...candidates: readonly unknown[]): string {
  for (const candidate of candidates) {
    if (typeof candidate === "string" && candidate.trim().length > 0) {
      return candidate;
    }
  }
  return "";
}

function isAbortOrTimeoutError(error: unknown): boolean {
  if (typeof error !== "object" || error === null) {
    return false;
  }
  const name = (error as { name?: unknown }).name;
  return name === "AbortError" || name === "TimeoutError";
}

/**
 * Wraps a {@link CityLookup} so consecutive invocations are serialized and spaced by at least
 * `minIntervalMs` milliseconds (default `1100` ms to stay within Nominatim's 1 req/s usage policy).
 * The first invocation executes immediately without delay.
 *
 * @param lookup Underlying reverse-geocoding lookup function.
 * @param minIntervalMs Minimum elapsed time in milliseconds between consecutive lookup starts.
 * @param deps Optional clock and sleep functions for deterministic testing.
 * @returns Rate-limited {@link CityLookup} wrapper.
 */
export function createRateLimitedLookup(
  lookup: CityLookup,
  minIntervalMs: number = DEFAULT_LOOKUP_MIN_INTERVAL_MS,
  deps: RateLimiterDeps = {},
): CityLookup {
  const now = deps.now ?? Date.now;
  const sleep =
    deps.sleep ?? ((ms: number) => new Promise<void>((resolve) => setTimeout(resolve, ms)));
  let queue: Promise<unknown> = Promise.resolve();
  let lastStartedAt: number | null = null;

  return (coords: ValidCoordinates) => {
    const run = async () => {
      if (lastStartedAt !== null && minIntervalMs > 0) {
        const elapsed = Math.max(0, now() - lastStartedAt);
        const remaining = minIntervalMs - elapsed;
        if (remaining > 0) {
          await sleep(remaining);
        }
      }
      lastStartedAt = now();
      return lookup(coords);
    };

    const result = queue.then(run, run);
    queue = result.then(
      () => undefined,
      () => undefined,
    );
    return result;
  };
}

/**
 * Unthrottled OpenStreetMap Nominatim reverse-geocoding lookup. Throws
 * {@link TransientCityLookupError} on HTTP 429, HTTP 5xx, network failures, and timeouts/aborts,
 * and returns `null` for permanent non-results (200 OK without a usable address, other 4xx
 * responses, or malformed JSON).
 *
 * @param coords Coarsened geographic coordinates to look up.
 * @returns Extracted `{ city, country }` object, or `null` when permanently unresolvable.
 */
export const nominatimCityLookup: CityLookup = async (coords: ValidCoordinates) => {
  const url = new URL(NOMINATIM_REVERSE_URL);
  url.searchParams.set("format", "jsonv2");
  url.searchParams.set("lat", String(coords.latitude));
  url.searchParams.set("lon", String(coords.longitude));
  url.searchParams.set("zoom", "10");
  url.searchParams.set("accept-language", "en");

  let response: Response;
  try {
    response = await fetch(url, {
      headers: { "User-Agent": NOMINATIM_USER_AGENT },
      signal: AbortSignal.timeout(LOOKUP_TIMEOUT_MS),
    });
  } catch (error) {
    throw new TransientCityLookupError("Nominatim reverse-geocoding request failed.", {
      cause: error,
    });
  }

  if (response.status === 429 || response.status >= 500) {
    throw new TransientCityLookupError(
      `Nominatim reverse-geocoding failed with HTTP ${response.status}.`,
    );
  }
  if (!response.ok) {
    return null;
  }

  let payload: unknown;
  try {
    payload = await response.json();
  } catch (error) {
    if (isAbortOrTimeoutError(error)) {
      throw new TransientCityLookupError("Nominatim reverse-geocoding response timed out.", {
        cause: error,
      });
    }
    return null;
  }

  if (typeof payload !== "object" || payload === null) {
    return null;
  }
  const address = (payload as { address?: unknown }).address;
  if (typeof address !== "object" || address === null) {
    return null;
  }
  const addr = address as NominatimAddress;
  const city = firstNonEmptyString(
    addr.city,
    addr.town,
    addr.village,
    addr.municipality,
    addr.county,
  );
  const country = typeof addr.country === "string" ? addr.country : "";
  return { city, country };
};

/**
 * Default reverse-geocoding lookup backed by OpenStreetMap Nominatim, rate-limited at the module
 * level to at most one request per 1100 ms. Throws {@link TransientCityLookupError} on HTTP 429,
 * HTTP 5xx, network errors, and timeouts/aborts; returns `null` on permanent non-results.
 */
export const defaultCityLookup: CityLookup = createRateLimitedLookup(
  nominatimCityLookup,
  DEFAULT_LOOKUP_MIN_INTERVAL_MS,
);

/**
 * Resolves a raw saved-guide `location` field into a canonical city key (`"city|country"` or
 * `"city"`). Validates and coarsens the coordinates before invoking `lookup`. Rethrows
 * {@link TransientCityLookupError} to callers while treating other unexpected lookup errors as
 * `null`.
 *
 * @param location Raw `location` field from a saved guide document.
 * @param lookup Optional reverse-geocoding function (defaults to {@link defaultCityLookup}).
 * @returns Canonical city key, or `null` if coordinates are invalid or lookup yields no city.
 */
export async function resolveCityKey(
  location: unknown,
  lookup: CityLookup = defaultCityLookup,
): Promise<string | null> {
  const valid = extractValidCoordinates(location);
  if (!valid) {
    return null;
  }
  const coarsened = coarsenCoordinates(valid);
  try {
    const result = await lookup(coarsened);
    if (!result) {
      return null;
    }
    return normalizeCityKey(result.city, result.country);
  } catch (error) {
    if (error instanceof TransientCityLookupError) {
      throw error;
    }
    return null;
  }
}

/**
 * Resolves a raw `location` field into a canonical city key using an optional in-memory cache and
 * a shared Firestore cache (`cityGeocodeCache/{lat}_{lon}`) before falling back to `lookup`.
 * Transient failures ({@link TransientCityLookupError}) are never cached and are rethrown; cache
 * read/write errors are swallowed on a best-effort basis.
 *
 * @param location Raw `location` field from a saved guide document.
 * @param db Firestore instance used to read and write `cityGeocodeCache`.
 * @param lookup Optional reverse-geocoding function (defaults to {@link defaultCityLookup}).
 * @param memoryCache Optional per-request in-memory cache keyed by `${lat}_${lon}`.
 * @returns Canonical city key, or `null` if coordinates are invalid or permanently unresolvable.
 */
export async function resolveCityKeyWithCache(
  location: unknown,
  db: Firestore,
  lookup: CityLookup = defaultCityLookup,
  memoryCache?: Map<string, string | null>,
): Promise<string | null> {
  const valid = extractValidCoordinates(location);
  if (!valid) {
    return null;
  }
  const coarsened = coarsenCoordinates(valid);
  const cacheId = `${coarsened.latitude}_${coarsened.longitude}`;

  if (memoryCache?.has(cacheId)) {
    return memoryCache.get(cacheId) ?? null;
  }

  const cacheRef = db.collection(CITY_GEOCODE_CACHE_COLLECTION).doc(cacheId);
  try {
    const snap = await cacheRef.get();
    if (snap.exists) {
      const cachedValue = snap.get("resolvedCityKey");
      if (cachedValue === null || typeof cachedValue === "string") {
        memoryCache?.set(cacheId, cachedValue);
        return cachedValue;
      }
    }
  } catch {
    // Best-effort cache read; fall through to external lookup.
  }

  const resolvedCityKey = await resolveCityKey(coarsened, lookup);
  memoryCache?.set(cacheId, resolvedCityKey);
  await cacheRef
    .set({
      resolvedCityKey,
      updatedAt: FieldValue.serverTimestamp(),
    })
    .catch(() => undefined);

  return resolvedCityKey;
}

/**
 * Persists or clears `resolvedCityKey` on `guideRef` inside a Firestore transaction only if the
 * guide still exists and its current `location` still matches `expectedCoords`.
 *
 * @param guideRef Reference to the saved guide document.
 * @param expectedCoords Exact coordinates that were resolved.
 * @param resolvedCityKey Resolved canonical city key, or `null` to clear an existing key.
 * @param db Firestore instance used to run the transaction.
 * @returns `true` if `guideRef` was updated, or `false` if skipped due to missing doc, changed
 *   coordinates, or an already-matching `resolvedCityKey`.
 */
export async function persistResolvedCityKeyIfCoordsMatch(
  guideRef: DocumentReference,
  expectedCoords: ValidCoordinates,
  resolvedCityKey: string | null,
  db: Firestore,
): Promise<boolean> {
  return db.runTransaction(async (tx) => {
    const snap = await tx.get(guideRef);
    if (!snap.exists) {
      return false;
    }
    const currentCoords = extractValidCoordinates(snap.get("location"));
    if (
      currentCoords === null ||
      currentCoords.latitude !== expectedCoords.latitude ||
      currentCoords.longitude !== expectedCoords.longitude
    ) {
      return false;
    }

    const currentKey = snap.get("resolvedCityKey");
    if (resolvedCityKey !== null) {
      if (currentKey !== resolvedCityKey) {
        tx.update(guideRef, { resolvedCityKey });
        return true;
      }
      return false;
    }

    if (currentKey !== undefined) {
      tx.update(guideRef, { resolvedCityKey: FieldValue.delete() });
      return true;
    }
    return false;
  });
}
