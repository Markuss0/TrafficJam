/** A slow, visible driver as seen by the jam detection (exact position, server side only). */
export interface SlowDriver {
  userId: string;
  latitude: number;
  longitude: number;
  bearingDegrees: number | null;
  speedKmh: number;
}

export interface JamCluster {
  members: SlowDriver[];
  centerLatitude: number;
  centerLongitude: number;
  /** Largest distance between two members, in meters. */
  lengthMeters: number;
  averageSpeedKmh: number;
  /** Direction the jam is heading, null when no member has a direction. */
  bearingDegrees: number | null;
  /** Coarse member positions ordered along the jam, for drawing a line. */
  path: Array<[latitude: number, longitude: number]>;
}

export const MIN_JAM_MEMBERS = 3;
/** Two drivers belong together when they are this close (single linkage). */
const LINK_DISTANCE_METERS = 1_000;
/** No member may be further than this from the cluster center. */
const MAX_RADIUS_METERS = 1_000;
const MAX_BEARING_DIFFERENCE = 60;
/** About 100 m; used for every position that leaves the server. */
export const COARSE_GRID_DEGREES = 0.001;

export function distanceMeters(a: { latitude: number; longitude: number }, b: { latitude: number; longitude: number }) {
  const radians = Math.PI / 180;
  const dLat = (b.latitude - a.latitude) * radians;
  const dLng = (b.longitude - a.longitude) * radians;
  const h = Math.sin(dLat / 2) ** 2 +
    Math.cos(a.latitude * radians) * Math.cos(b.latitude * radians) * Math.sin(dLng / 2) ** 2;
  return 2 * 6_371_000 * Math.asin(Math.sqrt(h));
}

function similarDirection(a: SlowDriver, b: SlowDriver): boolean {
  if (a.bearingDegrees === null || b.bearingDegrees === null) return true;
  const difference = Math.abs(a.bearingDegrees - b.bearingDegrees);
  return Math.min(difference, 360 - difference) < MAX_BEARING_DIFFERENCE;
}

export function coarse(value: number): number {
  return Math.round(value / COARSE_GRID_DEGREES) * COARSE_GRID_DEGREES;
}

/** Groups slow drivers that are close together and head the same way. */
export function findJamClusters(drivers: SlowDriver[]): JamCluster[] {
  const groupOf = drivers.map((_, index) => index);
  const root = (index: number): number => {
    while (groupOf[index] !== index) index = groupOf[index]!;
    return index;
  };
  for (let i = 0; i < drivers.length; i++) {
    for (let j = i + 1; j < drivers.length; j++) {
      if (distanceMeters(drivers[i]!, drivers[j]!) <= LINK_DISTANCE_METERS && similarDirection(drivers[i]!, drivers[j]!)) {
        groupOf[root(i)] = root(j);
      }
    }
  }
  const groups = new Map<number, SlowDriver[]>();
  drivers.forEach((driver, index) => {
    const key = root(index);
    groups.set(key, [...(groups.get(key) ?? []), driver]);
  });

  const clusters: JamCluster[] = [];
  for (let members of groups.values()) {
    if (members.length < MIN_JAM_MEMBERS) continue;
    let center = centerOf(members);
    members = members.filter((member) => distanceMeters(member, center) <= MAX_RADIUS_METERS);
    if (members.length < MIN_JAM_MEMBERS) continue;
    center = centerOf(members);
    let lengthMeters = 0;
    for (const a of members) for (const b of members) lengthMeters = Math.max(lengthMeters, distanceMeters(a, b));
    clusters.push({
      members,
      centerLatitude: center.latitude,
      centerLongitude: center.longitude,
      lengthMeters: Math.round(lengthMeters / 100) * 100,
      averageSpeedKmh: Math.round(members.reduce((sum, member) => sum + member.speedKmh, 0) / members.length),
      bearingDegrees: averageBearing(members.map((member) => member.bearingDegrees)),
      path: orderedPath(members)
    });
  }
  return clusters;
}

/** Average of compass directions; plain averaging would turn 350 and 10 degrees into south. */
export function averageBearing(bearings: ReadonlyArray<number | null>): number | null {
  const known = bearings.filter((bearing): bearing is number => bearing !== null);
  if (known.length === 0) return null;
  const radians = Math.PI / 180;
  const x = known.reduce((sum, bearing) => sum + Math.sin(bearing * radians), 0);
  const y = known.reduce((sum, bearing) => sum + Math.cos(bearing * radians), 0);
  return (Math.atan2(x, y) / radians + 360) % 360;
}

function centerOf(members: SlowDriver[]) {
  return {
    latitude: members.reduce((sum, member) => sum + member.latitude, 0) / members.length,
    longitude: members.reduce((sum, member) => sum + member.longitude, 0) / members.length
  };
}

/** Sorts members along the main axis of the jam and removes duplicate coarse points. */
function orderedPath(members: SlowDriver[]): Array<[number, number]> {
  const center = centerOf(members);
  const scale = Math.cos(center.latitude * Math.PI / 180);
  let farthest = members[0]!;
  for (const member of members) if (distanceMeters(member, center) > distanceMeters(farthest, center)) farthest = member;
  const axis = [farthest.latitude - center.latitude, (farthest.longitude - center.longitude) * scale];
  const projected = members
    .map((member) => ({
      member,
      position: (member.latitude - center.latitude) * axis[0]! + (member.longitude - center.longitude) * scale * axis[1]!
    }))
    .sort((a, b) => a.position - b.position);
  const path: Array<[number, number]> = [];
  for (const { member } of projected) {
    const point: [number, number] = [coarse(member.latitude), coarse(member.longitude)];
    const last = path.at(-1);
    if (!last || last[0] !== point[0] || last[1] !== point[1]) path.push(point);
  }
  return path;
}
