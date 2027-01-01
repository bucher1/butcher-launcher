// Client-side vector-tile road-snapping (map matching) for heading-up car
// follow. Projects raw GPS fixes onto the nearest rendered road centerline
// segment within MAX_SNAP_DISTANCE_M whose tangent aligns with the vehicle's
// heading, eliminating right-lane lateral offsets and consumer GNSS drift so
// the chevron stays dead-center on the drawn road.
//
// Six anti-hijack protections prevent opposite carriageways at red-light U-turn
// pockets, slight right turns, slip lanes, and exits from pulling the cursor
// off the active carriageway:
//  1. One-way direction enforcement from OpenMapTiles `oneway` (1 / -1 / 0):
//     opposite-direction one-way carriageways are strictly rejected so hugging
//     the far-left U-turn lane never snaps across the median into oncoming traffic.
//  2. Parallel dual-carriageway lateral-jump guard (even if `oneway` is absent).
//  3. Continuous bearing hysteresis (decays smoothly to 0 by 16°, no 20° cliff).
//  4. Stronger heading-alignment penalty (0.45 m/deg).
//  5. Road-class hierarchy & ramp awareness (from OpenMapTiles properties).
//  6. Forward-corridor cross-track continuity + two-fix branch confirmation.
//
// Zero let/var declarations (enforced by vite.config.ts / no-let.js).

const METERS_PER_DEG_LAT = 111_320;
const DEG_TO_RAD = Math.PI / 180;
const RAD_TO_DEG = 180 / Math.PI;

// Maximum perpendicular distance (m) from a road centerline that still snaps.
// Covers multi-lane divided highways (right lane + GNSS drift) while leaving
// parking lots and off-road drives untouched.
export const MAX_SNAP_DISTANCE_M = 22;

// Maximum angle difference (deg) between vehicle heading and road tangent for
// an aligned match; prevents cross-streets and opposite carriageways from
// hijacking the chevron.
export const MAX_HEADING_DIFF_DEG = 30;

// Wider mid-turn tolerance (deg) used only as a fallback when the vehicle is
// mid-corner (e.g. 31°–52° during a 90° turn) and within TURN_FALLBACK_DISTANCE_M
// of a road, preventing a mid-turn unsnap/resnap lateral jerk while still rejecting
// perpendicular cross-streets (90°) and opposite one-way carriageways (180°).
const TURN_FALLBACK_HEADING_DIFF_DEG = 52;
const TURN_FALLBACK_DISTANCE_M = 14;

// Smooth bearing hysteresis bonus (m) favouring segments aligned with the
// previously snapped carriageway; decays linearly from full bonus at 0° to 0 at
// HYSTERESIS_ANGLE_DEG so 15°–20° diverging right turns receive no loyalty bonus.
export const HYSTERESIS_BONUS_M = 6.5;
const STATIONARY_SPEED_MPS = 1.0;
const STATIONARY_HYSTERESIS_FACTOR = 0.5;
const HYSTERESIS_ANGLE_DEG = 16;
const HEADING_PENALTY_M_PER_DEG = 0.45;

// Forward-corridor continuity bonus (m) for candidates staying on the straight
// trajectory projected from the previously snapped point.
const CORRIDOR_MAX_STEP_M = 80;
const CORRIDOR_FULL_WIDTH_M = 3.5;
const CORRIDOR_ZERO_WIDTH_M = 9.0;
const CORRIDOR_BONUS_M = 3.5;

// Hierarchy & ramp penalties so slip lanes and minor side streets do not hijack
// a vehicle continuing straight along a main carriageway.
const RAMP_BASE_PENALTY_M = 2.0;
const RAMP_SWITCH_PENALTY_M = 3.5;
const DOWNGRADE_STEP_PENALTY_M = 2.0;
const MAX_DOWNGRADE_PENALTY_M = 6.0;

// Branch-switch & parallel-carriageway confirmation thresholds: when a straight
// continuation still fits the vehicle's heading, require either a clear heading
// turn onto the branch or two consecutive fixes confirming the switch.
const CONTINUATION_BEARING_DEG = 12;
const CONTINUATION_HEADING_DEG = 14;
const CONTINUATION_MAX_DIST_M = 16;
const BRANCH_DIVERGENCE_DEG = 10;
const BRANCH_LATERAL_SHIFT_M = 3.5;
const PARALLEL_JUMP_LATERAL_M = 6.5;
const PARALLEL_JUMP_CORRIDOR_M = 4.5;
const PARALLEL_JUMP_DIST_MARGIN_M = 4.5;
const TURN_POCKET_MAX_DIST_M = 4.5;
const TURN_POCKET_DIST_ADVANTAGE_M = 3.0;
const TURN_POCKET_MAX_ANGLE_DEG = 25;
const BRANCH_CLEAR_HEADING_ADVANTAGE_DEG = 8;
const BRANCH_CONFIRM_FIXES = 2;

export type OnewayDirection = 1 | -1 | 0;

export interface RoadSegment {
    readonly lat1: number;
    readonly lon1: number;
    readonly lat2: number;
    readonly lon2: number;
    readonly roadRank?: number;
    readonly isRamp?: boolean;
    readonly oneway?: OnewayDirection;
}

export interface RoadSnapResult {
    readonly lat: number;
    readonly lon: number;
    readonly roadBearingDeg: number;
    readonly distanceMeters: number;
    readonly roadRank: number;
    readonly isRamp: boolean;
    readonly oneway: OnewayDirection;
}

export interface RoadSnapContext {
    readonly prevRoadBearingDeg: number | null;
    readonly prevSnappedLat: number | null;
    readonly prevSnappedLon: number | null;
    readonly prevRoadRank: number | null;
    readonly prevIsRamp: boolean;
    readonly speedMps?: number | null;
}

export interface RoadSnapper {
    snap(
        lat: number,
        lon: number,
        headingDeg: number | null,
        segments: readonly RoadSegment[],
        speedMps?: number | null,
    ): RoadSnapResult | null;
    reset(): void;
}

export interface GeoJsonLineFeature {
    readonly geometry?: {
        readonly type?: string;
        readonly coordinates?: unknown;
    } | null;
    readonly layer?: {
        readonly id?: string;
    } | null;
    readonly properties?: Readonly<Record<string, unknown>> | null;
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

function roadRankFor(
    layerId: string | undefined,
    properties: Readonly<Record<string, unknown>> | null | undefined,
): number {
    const rawClass = properties?.class;
    const roadClass = typeof rawClass === "string" ? rawClass.toLowerCase() : "";
    switch (roadClass) {
        case "motorway":
            return 6;
        case "trunk":
            return 5;
        case "primary":
            return 4;
        case "secondary":
            return 3;
        case "tertiary":
            return 2;
        case "minor":
            return 1;
        case "service":
        case "track":
            return 0;
        default: {
            const id = (layerId ?? "").toLowerCase();
            if (id.includes("motorway")) return 6;
            if (id.includes("major")) return 3;
            if (id.includes("minor")) return 1;
            return 2;
        }
    }
}

function isRampFeature(properties: Readonly<Record<string, unknown>> | null | undefined): boolean {
    const rawRamp = properties?.ramp;
    return rawRamp === 1 || rawRamp === true || rawRamp === "1" || rawRamp === "yes";
}

function parseOneway(
    properties: Readonly<Record<string, unknown>> | null | undefined,
): OnewayDirection {
    const raw = properties?.oneway;
    if (raw === 1 || raw === true || raw === "1" || raw === "yes") return 1;
    if (raw === -1 || raw === "-1") return -1;
    return 0;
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

function pushLineCoords(
    coords: readonly unknown[],
    roadRank: number,
    isRamp: boolean,
    oneway: OnewayDirection,
    out: RoadSegment[],
): void {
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
            roadRank,
            isRamp,
            oneway,
        });
    }
}

export function extractRoadSegments(features: readonly GeoJsonLineFeature[]): RoadSegment[] {
    const segments: RoadSegment[] = [];
    for (const feature of features) {
        const geom = feature.geometry;
        if (!geom || !Array.isArray(geom.coordinates)) continue;
        const rank = roadRankFor(feature.layer?.id, feature.properties);
        const ramp = isRampFeature(feature.properties);
        const oneway = parseOneway(feature.properties);
        if (geom.type === "LineString") {
            pushLineCoords(geom.coordinates, rank, ramp, oneway, segments);
        } else if (geom.type === "MultiLineString") {
            for (const line of geom.coordinates) {
                if (Array.isArray(line)) pushLineCoords(line, rank, ramp, oneway, segments);
            }
        }
    }
    return segments;
}

// Directed angle difference in [0, 180]: distinguishes forward travel (0°) from
// opposite-direction oncoming traffic (180°) on one-way carriageways.
export function directedAngleDiff(aDeg: number, bDeg: number): number {
    return Math.abs(((((aDeg - bDeg) % 360) + 540) % 360) - 180);
}

// Bidirectional angle difference in [0, 90]: a two-way road segment is
// undirected so headings 0° and 180° both align with a north-south road.
export function bidirectionalAngleDiff(aDeg: number, bDeg: number): number {
    const raw = directedAngleDiff(aDeg, bDeg);
    return raw > 90 ? 180 - raw : raw;
}

function resolveTravelBearing(
    geomBearingDeg: number,
    oneway: OnewayDirection,
    referenceBearingDeg: number | null,
): number {
    if (oneway === 1) return geomBearingDeg;
    if (oneway === -1) return (geomBearingDeg + 180) % 360;
    if (referenceBearingDeg !== null && Number.isFinite(referenceBearingDeg)) {
        const forwardDiff = directedAngleDiff(referenceBearingDeg, geomBearingDeg);
        if (forwardDiff > 90) return (geomBearingDeg + 180) % 360;
    }
    return geomBearingDeg;
}

function segmentAngleDiff(
    refDeg: number,
    travelBearingDeg: number,
    oneway: OnewayDirection,
): number {
    return oneway !== 0
        ? directedAngleDiff(refDeg, travelBearingDeg)
        : bidirectionalAngleDiff(refDeg, travelBearingDeg);
}

function metersBetween(
    lat1: number,
    lon1: number,
    lat2: number,
    lon2: number,
    cosLat: number,
): number {
    const dx = (lon2 - lon1) * METERS_PER_DEG_LAT * cosLat;
    const dy = (lat2 - lat1) * METERS_PER_DEG_LAT;
    return Math.hypot(dx, dy);
}

// Perpendicular distance (m) from (lat, lon) to the infinite line passing through
// (originLat, originLon) along bearingDeg.
function crossTrackMeters(
    originLat: number,
    originLon: number,
    bearingDeg: number,
    lat: number,
    lon: number,
    cosLat: number,
): number {
    const dx = (lon - originLon) * METERS_PER_DEG_LAT * cosLat;
    const dy = (lat - originLat) * METERS_PER_DEG_LAT;
    const rad = bearingDeg * DEG_TO_RAD;
    return Math.abs(dx * Math.cos(rad) - dy * Math.sin(rad));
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

interface SnapEvaluation {
    readonly winner: RoadSnapResult | null;
    readonly continuation: RoadSnapResult | null;
}

function evaluateCandidates(
    lat: number,
    lon: number,
    headingDeg: number | null,
    segments: readonly RoadSegment[],
    ctx: RoadSnapContext,
): SnapEvaluation {
    if (segments.length === 0) return { winner: null, continuation: null };
    const cosLat = Math.max(0.1, Math.cos(lat * DEG_TO_RAD));
    const hasHeading = headingDeg !== null && Number.isFinite(headingDeg);
    const refBearing = hasHeading ? headingDeg : ctx.prevRoadBearingDeg;
    const hasCorridor =
        ctx.prevRoadBearingDeg !== null &&
        ctx.prevSnappedLat !== null &&
        ctx.prevSnappedLon !== null &&
        metersBetween(ctx.prevSnappedLat, ctx.prevSnappedLon, lat, lon, cosLat) <=
            CORRIDOR_MAX_STEP_M;

    const best = {
        aligned: null as { score: number; result: RoadSnapResult } | null,
        turnFallback: null as { score: number; result: RoadSnapResult } | null,
        any: null as { score: number; result: RoadSnapResult } | null,
        continuation: null as { score: number; result: RoadSnapResult } | null,
    };

    for (const seg of segments) {
        const proj = projectOntoSegment(lat, lon, seg, cosLat);
        if (proj.distM > MAX_SNAP_DISTANCE_M) continue;

        const oneway: OnewayDirection = seg.oneway ?? 0;
        const travelBearingDeg = resolveTravelBearing(proj.bearingDeg, oneway, refBearing);

        // Hard opposite-direction guard on one-way carriageways: when stopped
        // at a red light (heading unknown) with a prior forward lock, never flip
        // 180° onto the oncoming carriageway across the median.
        if (
            oneway !== 0 &&
            !hasHeading &&
            ctx.prevRoadBearingDeg !== null &&
            directedAngleDiff(ctx.prevRoadBearingDeg, travelBearingDeg) > 90
        ) {
            continue;
        }

        const roadRank = seg.roadRank ?? ctx.prevRoadRank ?? 2;
        const isRamp = Boolean(seg.isRamp);

        const prevBearingDiff =
            ctx.prevRoadBearingDeg !== null
                ? segmentAngleDiff(ctx.prevRoadBearingDeg, travelBearingDeg, oneway)
                : null;
        const isStopped =
            ctx.speedMps !== undefined &&
            ctx.speedMps !== null &&
            Number.isFinite(ctx.speedMps) &&
            ctx.speedMps <= STATIONARY_SPEED_MPS;
        const hysteresisMax = isStopped
            ? HYSTERESIS_BONUS_M * STATIONARY_HYSTERESIS_FACTOR
            : HYSTERESIS_BONUS_M;
        const hysteresis =
            prevBearingDiff !== null && prevBearingDiff < HYSTERESIS_ANGLE_DEG
                ? hysteresisMax * (1 - prevBearingDiff / HYSTERESIS_ANGLE_DEG)
                : 0;

        const corridorBonus =
            hasCorridor &&
            ctx.prevRoadBearingDeg !== null &&
            ctx.prevSnappedLat !== null &&
            ctx.prevSnappedLon !== null
                ? (() => {
                      const crossM = crossTrackMeters(
                          ctx.prevSnappedLat,
                          ctx.prevSnappedLon,
                          ctx.prevRoadBearingDeg,
                          proj.lat,
                          proj.lon,
                          cosLat,
                      );
                      if (crossM <= CORRIDOR_FULL_WIDTH_M) return CORRIDOR_BONUS_M;
                      if (crossM >= CORRIDOR_ZERO_WIDTH_M) return 0;
                      return (
                          CORRIDOR_BONUS_M *
                          (1 -
                              (crossM - CORRIDOR_FULL_WIDTH_M) /
                                  (CORRIDOR_ZERO_WIDTH_M - CORRIDOR_FULL_WIDTH_M))
                      );
                  })()
                : 0;

        const rampPenalty =
            isRamp && !ctx.prevIsRamp
                ? RAMP_BASE_PENALTY_M +
                  (ctx.prevRoadBearingDeg !== null ? RAMP_SWITCH_PENALTY_M : 0)
                : 0;
        const downgradePenalty =
            ctx.prevRoadRank !== null && roadRank < ctx.prevRoadRank
                ? Math.min(
                      MAX_DOWNGRADE_PENALTY_M,
                      (ctx.prevRoadRank - roadRank) * DOWNGRADE_STEP_PENALTY_M,
                  )
                : 0;

        const score = proj.distM - hysteresis - corridorBonus + rampPenalty + downgradePenalty;
        const candidate: RoadSnapResult = {
            lat: proj.lat,
            lon: proj.lon,
            roadBearingDeg: travelBearingDeg,
            distanceMeters: proj.distM,
            roadRank,
            isRamp,
            oneway,
        };

        if (!best.any || score < best.any.score) {
            best.any = { score, result: candidate };
        }

        if (hasHeading) {
            const angleDiff = segmentAngleDiff(headingDeg, travelBearingDeg, oneway);
            if (angleDiff <= MAX_HEADING_DIFF_DEG) {
                const alignedScore = score + angleDiff * HEADING_PENALTY_M_PER_DEG;
                if (!best.aligned || alignedScore < best.aligned.score) {
                    best.aligned = { score: alignedScore, result: candidate };
                }
            } else if (
                angleDiff <= TURN_FALLBACK_HEADING_DIFF_DEG &&
                proj.distM <= TURN_FALLBACK_DISTANCE_M
            ) {
                const turnScore = score + angleDiff * HEADING_PENALTY_M_PER_DEG;
                if (!best.turnFallback || turnScore < best.turnFallback.score) {
                    best.turnFallback = { score: turnScore, result: candidate };
                }
            }

            if (
                prevBearingDiff !== null &&
                prevBearingDiff <= CONTINUATION_BEARING_DEG &&
                angleDiff <= CONTINUATION_HEADING_DEG &&
                proj.distM <= CONTINUATION_MAX_DIST_M &&
                !(isRamp && !ctx.prevIsRamp) &&
                (ctx.prevRoadRank === null || roadRank >= ctx.prevRoadRank)
            ) {
                const contScore =
                    proj.distM - corridorBonus + angleDiff * HEADING_PENALTY_M_PER_DEG;
                if (!best.continuation || contScore < best.continuation.score) {
                    best.continuation = { score: contScore, result: candidate };
                }
            }
        }
    }

    const winner =
        best.aligned?.result ??
        best.turnFallback?.result ??
        (!hasHeading && best.any && best.any.result.distanceMeters <= 14 ? best.any.result : null);

    return {
        winner,
        continuation: best.continuation?.result ?? null,
    };
}

export function snapPointToRoads(
    lat: number,
    lon: number,
    headingDeg: number | null,
    segments: readonly RoadSegment[],
    prevRoadBearingDeg: number | null = null,
): RoadSnapResult | null {
    return evaluateCandidates(lat, lon, headingDeg, segments, {
        prevRoadBearingDeg,
        prevSnappedLat: null,
        prevSnappedLon: null,
        prevRoadRank: null,
        prevIsRamp: false,
    }).winner;
}

export function createRoadSnapper(): RoadSnapper {
    const state = {
        prevRoadBearingDeg: null as number | null,
        prevSnappedLat: null as number | null,
        prevSnappedLon: null as number | null,
        prevRoadRank: null as number | null,
        prevIsRamp: false,
        pendingBranchBearingDeg: null as number | null,
        pendingBranchFixes: 0,
    };

    function reset(): void {
        state.prevRoadBearingDeg = null;
        state.prevSnappedLat = null;
        state.prevSnappedLon = null;
        state.prevRoadRank = null;
        state.prevIsRamp = false;
        state.pendingBranchBearingDeg = null;
        state.pendingBranchFixes = 0;
    }

    function commit(result: RoadSnapResult, clearPending: boolean): RoadSnapResult {
        state.prevRoadBearingDeg = result.roadBearingDeg;
        state.prevSnappedLat = result.lat;
        state.prevSnappedLon = result.lon;
        state.prevRoadRank = result.roadRank;
        state.prevIsRamp = result.isRamp;
        if (clearPending) {
            state.pendingBranchBearingDeg = null;
            state.pendingBranchFixes = 0;
        }
        return result;
    }

    return {
        reset,
        snap(lat, lon, headingDeg, segments, speedMps = null): RoadSnapResult | null {
            const { winner, continuation } = evaluateCandidates(lat, lon, headingDeg, segments, {
                prevRoadBearingDeg: state.prevRoadBearingDeg,
                prevSnappedLat: state.prevSnappedLat,
                prevSnappedLon: state.prevSnappedLon,
                prevRoadRank: state.prevRoadRank,
                prevIsRamp: state.prevIsRamp,
                speedMps,
            });
            if (!winner) {
                reset();
                return null;
            }
            if (
                continuation &&
                state.prevRoadBearingDeg !== null &&
                headingDeg !== null &&
                Number.isFinite(headingDeg)
            ) {
                const cosLat = Math.max(0.1, Math.cos(lat * DEG_TO_RAD));
                const bearingShift = segmentAngleDiff(
                    state.prevRoadBearingDeg,
                    winner.roadBearingDeg,
                    winner.oneway,
                );
                const lateralShift = metersBetween(
                    continuation.lat,
                    continuation.lon,
                    winner.lat,
                    winner.lon,
                    cosLat,
                );
                const contCrossTrack =
                    state.prevSnappedLat !== null && state.prevSnappedLon !== null
                        ? crossTrackMeters(
                              state.prevSnappedLat,
                              state.prevSnappedLon,
                              state.prevRoadBearingDeg,
                              continuation.lat,
                              continuation.lon,
                              cosLat,
                          )
                        : Number.POSITIVE_INFINITY;
                const isClearSameDirectionLaneShift =
                    (!winner.isRamp || state.prevIsRamp) &&
                    winner.distanceMeters <= TURN_POCKET_MAX_DIST_M &&
                    continuation.distanceMeters - winner.distanceMeters >=
                        TURN_POCKET_DIST_ADVANTAGE_M &&
                    directedAngleDiff(state.prevRoadBearingDeg, winner.roadBearingDeg) <=
                        TURN_POCKET_MAX_ANGLE_DEG;
                const isParallelCarriagewayJump =
                    lateralShift >= PARALLEL_JUMP_LATERAL_M &&
                    contCrossTrack <= PARALLEL_JUMP_CORRIDOR_M &&
                    winner.distanceMeters + PARALLEL_JUMP_DIST_MARGIN_M >=
                        continuation.distanceMeters;
                const isDiverging =
                    bearingShift >= BRANCH_DIVERGENCE_DEG ||
                    (winner.isRamp && !state.prevIsRamp) ||
                    (state.prevRoadRank !== null &&
                        winner.roadRank < state.prevRoadRank &&
                        lateralShift >= BRANCH_LATERAL_SHIFT_M) ||
                    isParallelCarriagewayJump;

                if (isDiverging) {
                    const winnerHeadingDiff = segmentAngleDiff(
                        headingDeg,
                        winner.roadBearingDeg,
                        winner.oneway,
                    );
                    const contHeadingDiff = segmentAngleDiff(
                        headingDeg,
                        continuation.roadBearingDeg,
                        continuation.oneway,
                    );
                    const headingClearlyFavorsBranch =
                        !isParallelCarriagewayJump &&
                        winnerHeadingDiff + BRANCH_CLEAR_HEADING_ADVANTAGE_DEG < contHeadingDiff;

                    if (!headingClearlyFavorsBranch) {
                        if (isParallelCarriagewayJump && !isClearSameDirectionLaneShift) {
                            return commit(continuation, true);
                        }
                        const samePendingBranch =
                            state.pendingBranchBearingDeg !== null &&
                            segmentAngleDiff(
                                state.pendingBranchBearingDeg,
                                winner.roadBearingDeg,
                                winner.oneway,
                            ) <= CONTINUATION_BEARING_DEG;
                        state.pendingBranchFixes = samePendingBranch
                            ? state.pendingBranchFixes + 1
                            : 1;
                        state.pendingBranchBearingDeg = winner.roadBearingDeg;
                        if (state.pendingBranchFixes < BRANCH_CONFIRM_FIXES) {
                            return commit(continuation, false);
                        }
                    }
                }
            }
            return commit(winner, true);
        },
    };
}
