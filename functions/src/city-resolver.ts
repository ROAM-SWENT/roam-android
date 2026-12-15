/*
 * Co-authored-by: Gemini 4 Neon <noreply@google.com>
 */

/** Validated geographic coordinates with latitude in [-90, 90] and longitude in [-180, 180]. */
export interface ValidCoordinates {
  readonly latitude: number;
  readonly longitude: number;
}

/**
 * Reverse-geocoding function mapping coarsened coordinates to a raw city and country pair, or
 * `null` when resolution fails or yields no usable result.
 */
export type CityLookup = (
  coords: ValidCoordinates,
) => Promise<{ city: string; country: string } | null>;

const NOMINATIM_REVERSE_URL = "https://nominatim.openstreetmap.org/reverse";
const NOMINATIM_USER_AGENT = "RoamAndroid/1.0";
const LOOKUP_TIMEOUT_MS = 5000;
const COARSEN_SCALE = 1000;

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

/**
 * Default reverse-geocoding lookup backed by OpenStreetMap Nominatim. Never throws on network,
 * timeout, HTTP status, or JSON parsing errors.
 *
 * @param coords Coarsened geographic coordinates to look up.
 * @returns Extracted `{ city, country }` object, or `null` on failure.
 */
export const defaultCityLookup: CityLookup = async (coords: ValidCoordinates) => {
  const url = new URL(NOMINATIM_REVERSE_URL);
  url.searchParams.set("format", "jsonv2");
  url.searchParams.set("lat", String(coords.latitude));
  url.searchParams.set("lon", String(coords.longitude));
  url.searchParams.set("zoom", "10");
  url.searchParams.set("accept-language", "en");

  try {
    const response = await fetch(url, {
      headers: { "User-Agent": NOMINATIM_USER_AGENT },
      signal: AbortSignal.timeout(LOOKUP_TIMEOUT_MS),
    });
    if (!response.ok) {
      return null;
    }
    const payload: unknown = await response.json();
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
  } catch {
    return null;
  }
};

/**
 * Resolves a raw saved-guide `location` field into a canonical city key (`"city|country"` or
 * `"city"`). Validates and coarsens the coordinates before invoking `lookup`.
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
  } catch {
    return null;
  }
}
