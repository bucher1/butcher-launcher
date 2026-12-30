// Client-side vector-tile road-snapping (map matching) for heading-up car
// follow. Projects raw GPS fixes onto the nearest rendered road centerline
// segment within MAX_SNAP_DISTANCE_M whose tangent aligns with the vehicle's
// heading, eliminating right-lane lateral offsets and consumer GNSS drift so
// the chevron stays dead-center on the drawn road.
//
// Zero let/var declarations (enforced by vite.config.ts / no-let.js).

const METERS_PER_DEG_LAT = 111_320;
const DEG_TO_RAD = Math.PI / 180;
const RAD_TO_DEG = 180 / Math.PI;

// Maximum perpendicular distance (m) from a road centerline that still snaps.
// Covers multi-lane divided highways (right lane + GNSS drift) while leaving
// parking lots and off-road drives untouched.
export const MAX_SNAP_DISTANCE_M = 22;

// Maximum bidirectional angle difference (deg) between vehicle heading and road
// tangent for an aligned match; prevents cross-streets at intersections from
// hijacking the chevron.
export const MAX_HEADING_DIFF_DEG = 30;

// Wider mid-turn tolerance (deg) used only as a fallback when the vehicle is
// mid-corner (e.g. 31°–52° during a 90° turn) and within TURN_FALLBACK_DISTANCE_M
// of a road, preventing a mid-turn unsnap/resnap lateral jerk while still rejecting
// perpendicular cross-streets (90°).
const TURN_FALLBACK_HEADING_DIFF_DEG = 52;
const TURN_FALLBACK_DISTANCE_M = 14;

// Hysteresis bonus (m) favouring segments aligned with the previously snapped
// carriageway so dual-carriageway highways and red-light slip lanes stay locked.
export const HYSTERESIS_BONUS_M = 5.5;
const HEADING_PENALTY_M_PER_DEG = 0.25;
const HYSTERESIS_ANGLE_DEG = 20;

export interface RoadSegment {
    readonly lat1: number;
    readonly lon1: number;
    readonly lat2: number;
    readonly lon2: number;
}

export interface RoadSnapResult {
    readonly lat: number;
    readonly lon: number;
    readonly roadBearingDeg: number;
    readonly distanceMeters: number;
}

export interface GeoJsonLineFeature {
    readonly geometry?: {
        readonly type?: string;
        readonly coordinates?: unknown;
    } | null;
}

// Layer-id matcher for drivable road centerlines in OpenFreeMap / MapLibre
// vector styles: includes motorway, major, minor, and tunnel road lines while
// excluding casings, footpaths, railways, and piers.
export function isDrivableRoadLayerId(layerId: string): boolean {
    const id = layerId.toLowerCase();
    if (
        id.includes("casing") ||
        id.includes("path") ||
        id.includes("rail") ||
        id.includes("pier") ||
        id.includes("ferry") ||
        id.includes("boundary")
    ) {
        return false;
    }
    return (
        id.includes("highway") ||
        id.includes("road") ||
        id.includes("bridge") ||
        id.includes("tunnel_motorway")
    );
}

function isCoordPair(value: unknown): value is readonly [number, number] {
    return (
        Array.isArray(value) &&
        value.length >= 2 &&
        typeof value[0] === "number" &&
        typeof value[1] === "number" &&
        Number.isFinite(value[0]) &&
        Number.isFinite(value[1])
    );
}

function pushLineCoords(coords: readonly unknown[], out: RoadSegment[]): void {
    for (const [idx, pt] of coords.entries()) {
        if (idx === 0) continue;
        const prev = coords[idx - 1];
        if (!isCoordPair(prev) || !isCoordPair(pt)) continue;
        if (prev[0] === pt[0] && prev[1] === pt[1]) continue;
        out.push({
            lon1: prev[0],
            lat1: prev[1],
            lon2: pt[0],
            lat2: pt[1],
        });
    }
}

export function extractRoadSegments(features: readonly GeoJsonLineFeature[]): RoadSegment[] {
    const segments: RoadSegment[] = [];
    for (const feature of features) {
        const geom = feature.geometry;
        if (!geom || !Array.isArray(geom.coordinates)) continue;
        if (geom.type === "LineString") {
            pushLineCoords(geom.coordinates, segments);
        } else if (geom.type === "MultiLineString") {
            for (const line of geom.coordinates) {
                if (Array.isArray(line)) pushLineCoords(line, segments);
            }
        }
    }
    return segments;
}

// Bidirectional angle difference in [0, 90]: a road segment is undirected so
// headings 0° and 180° both align with a north-south road.
export function bidirectionalAngleDiff(aDeg: number, bDeg: number): number {
    const raw = Math.abs(((((aDeg - bDeg) % 360) + 540) % 360) - 180);
    return raw > 90 ? 180 - raw : raw;
}

function projectOntoSegment(
    lat: number,
    lon: number,
    seg: RoadSegment,
    cosLat: number,
): { distM: number; lat: number; lon: number; bearingDeg: number } {
    const ax = (seg.lon1 - lon) * METERS_PER_DEG_LAT * cosLat;
    const ay = (seg.lat1 - lat) * METERS_PER_DEG_LAT;
    const bx = (seg.lon2 - lon) * METERS_PER_DEG_LAT * cosLat;
    const by = (seg.lat2 - lat) * METERS_PER_DEG_LAT;
    const dx = bx - ax;
    const dy = by - ay;
    const lenSq = dx * dx + dy * dy;
    const t = lenSq <= 1e-6 ? 0 : Math.max(0, Math.min(1, -(ax * dx + ay * dy) / lenSq));
    const px = ax + t * dx;
    const py = ay + t * dy;
    const distM = Math.hypot(px, py);
    const snappedLat = seg.lat1 + t * (seg.lat2 - seg.lat1);
    const snappedLon = seg.lon1 + t * (seg.lon2 - seg.lon1);
    const bearingDeg = (((Math.atan2(dx, dy) * RAD_TO_DEG) % 360) + 360) % 360;
    return { distM, lat: snappedLat, lon: snappedLon, bearingDeg };
}

export function snapPointToRoads(
    lat: number,
    lon: number,
    headingDeg: number | null,
    segments: readonly RoadSegment[],
    prevRoadBearingDeg: number | null = null,
): RoadSnapResult | null {
    if (segments.length === 0) return null;
    const cosLat = Math.max(0.1, Math.cos(lat * DEG_TO_RAD));

    const best = {
        aligned: null as { score: number; result: RoadSnapResult } | null,
        turnFallback: null as { score: number; result: RoadSnapResult } | null,
        any: null as { score: number; result: RoadSnapResult } | null,
    };

    for (const seg of segments) {
        const proj = projectOntoSegment(lat, lon, seg, cosLat);
        if (proj.distM > MAX_SNAP_DISTANCE_M) continue;

        const hysteresis =
            prevRoadBearingDeg !== null &&
            bidirectionalAngleDiff(prevRoadBearingDeg, proj.bearingDeg) <= HYSTERESIS_ANGLE_DEG
                ? HYSTERESIS_BONUS_M
                : 0;
        const score = proj.distM - hysteresis;

        if (!best.any || score < best.any.score) {
            best.any = {
                score,
                result: {
                    lat: proj.lat,
                    lon: proj.lon,
                    roadBearingDeg: proj.bearingDeg,
                    distanceMeters: proj.distM,
                },
            };
        }

        if (headingDeg !== null && Number.isFinite(headingDeg)) {
            const angleDiff = bidirectionalAngleDiff(headingDeg, proj.bearingDeg);
            if (angleDiff <= MAX_HEADING_DIFF_DEG) {
                const alignedScore = score + angleDiff * HEADING_PENALTY_M_PER_DEG;
                if (!best.aligned || alignedScore < best.aligned.score) {
                    best.aligned = {
                        score: alignedScore,
                        result: {
                            lat: proj.lat,
                            lon: proj.lon,
                            roadBearingDeg: proj.bearingDeg,
                            distanceMeters: proj.distM,
                        },
                    };
                }
            } else if (
                angleDiff <= TURN_FALLBACK_HEADING_DIFF_DEG &&
                proj.distM <= TURN_FALLBACK_DISTANCE_M
            ) {
                const turnScore = score + angleDiff * HEADING_PENALTY_M_PER_DEG;
                if (!best.turnFallback || turnScore < best.turnFallback.score) {
                    best.turnFallback = {
                        score: turnScore,
                        result: {
                            lat: proj.lat,
                            lon: proj.lon,
                            roadBearingDeg: proj.bearingDeg,
                            distanceMeters: proj.distM,
                        },
                    };
                }
            }
        }
    }

    if (best.aligned) return best.aligned.result;
    if (best.turnFallback) return best.turnFallback.result;
    // When heading is unknown (stationary/initial fix), allow snapping within a
    // tighter 14 m radius so parked cars on a road still sit on the centerline.
    if (headingDeg === null && best.any && best.any.result.distanceMeters <= 14) {
        return best.any.result;
    }
    return null;
}
