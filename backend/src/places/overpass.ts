/** Public Overpass API server for OpenStreetMap data (OVERPASS_URL chooses another one). */
export const OVERPASS_URL = process.env.OVERPASS_URL?.trim() || "https://overpass-api.de/api/interpreter";
