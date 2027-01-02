import { describe, expect, it } from "vite-plus/test";
import {
    createRoadSnapper,
    extractRoadSegments,
    isDrivableRoadLayerId,
    type RoadSegment,
    snapPointToRoads,
} from "./road-snap";

describe("road-snap", () => {
    it("snaps a right-lane GPS fix back onto the highway centerline", () => {
        // North-south highway along lon = 50.64000, lat 26.250..26.260 (Arad Highway scale)
        const highway: RoadSegment = {
            lat1: 26.25,
            lon1: 50.64,
            lat2: 26.26,
            lon2: 50.64,
        };
        // Car driving north (heading 0°) shifted ~7 m to the right (east) of centerline
        const snapped = snapPointToRoads(26.255, 50.64007, 0, [highway]);
        expect(snapped).not.toBeNull();
        expect(snapped?.lon).toBeCloseTo(50.64, 6);
        expect(snapped?.lat).toBeCloseTo(26.255, 6);
    });

    it("ignores perpendicular cross-streets at intersections", () => {
        const crossStreet: RoadSegment = {
            lat1: 26.255,
            lon1: 50.638,
            lat2: 26.255,
            lon2: 50.642,
        };
        const highway: RoadSegment = {
            lat1: 26.25,
            lon1: 50.64,
            lat2: 26.26,
            lon2: 50.64,
        };
        // Vehicle heading north (0°), slightly closer to cross-street than highway centerline
        const snapped = snapPointToRoads(26.25501, 50.64006, 0, [crossStreet, highway]);
        expect(snapped).not.toBeNull();
        expect(snapped?.lon).toBeCloseTo(50.64, 6);
    });

    it("leaves off-road coordinates untouched beyond MAX_SNAP_DISTANCE_M", () => {
        const highway: RoadSegment = {
            lat1: 26.25,
            lon1: 50.64,
            lat2: 26.26,
            lon2: 50.64,
        };
        // ~50 m east of road (parking lot)
        const snapped = snapPointToRoads(26.255, 50.6405, 0, [highway]);
        expect(snapped).toBeNull();
    });

    it("extracts LineString and MultiLineString segments and filters drivable layers", () => {
        const segments = extractRoadSegments([
            {
                geometry: {
                    type: "LineString",
                    coordinates: [
                        [50.64, 26.25],
                        [50.64, 26.26],
                    ],
                },
            },
            {
                geometry: {
                    type: "MultiLineString",
                    coordinates: [
                        [
                            [50.641, 26.25],
                            [50.641, 26.26],
                        ],
                    ],
                },
            },
        ]);
        expect(segments).toHaveLength(2);
        expect(isDrivableRoadLayerId("highway_motorway_inner")).toBe(true);
        expect(isDrivableRoadLayerId("highway_major_inner")).toBe(true);
        expect(isDrivableRoadLayerId("highway_minor")).toBe(true);
        expect(isDrivableRoadLayerId("bridge_major_inner")).toBe(true);
        expect(isDrivableRoadLayerId("bridge_major_casing")).toBe(false);
        expect(isDrivableRoadLayerId("highway_motorway_casing")).toBe(false);
        expect(isDrivableRoadLayerId("highway_path")).toBe(false);
        expect(isDrivableRoadLayerId("railway_minor")).toBe(false);
    });

    it("stays on the straight main road instead of jumping onto a slight right-turn slip lane", () => {
        const snapper = createRoadSnapper();
        // Straight primary road running due north along lon = 50.64000
        const straightRoad: RoadSegment = {
            lat1: 26.25,
            lon1: 50.64,
            lat2: 26.26,
            lon2: 50.64,
            roadRank: 4,
            isRamp: false,
        };
        // Slight ~18° right-turn slip lane peeling off from the right side near lat 26.255
        const slightRightTurn: RoadSegment = {
            lat1: 26.2548,
            lon1: 50.64005,
            lat2: 26.2558,
            lon2: 50.64041,
            roadRank: 4,
            isRamp: false,
        };
        // Fix 1: establish lock on the straight road
        const first = snapper.snap(26.2545, 50.64004, 0, [straightRoad, slightRightTurn]);
        expect(first?.lon).toBeCloseTo(50.64, 5);

        // Fix 2: driving straight (0°) in the right lane right over the slip-lane gore point (~6 m east of main centerline, ~0 m from slip lane)
        const atFork = snapper.snap(26.2549, 50.64007, 0, [straightRoad, slightRightTurn]);
        expect(atFork?.lon).toBeCloseTo(50.64, 5);

        // Fix 3: continue straight past the fork — never twitches onto the right branch
        const pastFork = snapper.snap(26.2552, 50.64006, 0, [straightRoad, slightRightTurn]);
        expect(pastFork?.lon).toBeCloseTo(50.64, 5);
    });

    it("switches cleanly onto a slight right turn when the vehicle heading actually turns right", () => {
        const snapper = createRoadSnapper();
        const straightRoad: RoadSegment = {
            lat1: 26.25,
            lon1: 50.64,
            lat2: 26.26,
            lon2: 50.64,
            roadRank: 4,
            isRamp: false,
        };
        const slightRightTurn: RoadSegment = {
            lat1: 26.2548,
            lon1: 50.64005,
            lat2: 26.2558,
            lon2: 50.64041,
            roadRank: 4,
            isRamp: false,
        };
        // Establish lock on straight road
        snapper.snap(26.2545, 50.64004, 0, [straightRoad, slightRightTurn]);
        // Vehicle steers ~18° right onto the diverging road
        const turning = snapper.snap(26.2551, 50.64016, 18, [straightRoad, slightRightTurn]);
        expect(turning).not.toBeNull();
        expect(turning?.roadBearingDeg ?? 0).toBeGreaterThan(12);
    });

    it("absorbs a single noisy GPS glitch onto a diverging ramp without hijacking the straight road", () => {
        const snapper = createRoadSnapper();
        const straightHighway: RoadSegment = {
            lat1: 26.25,
            lon1: 50.64,
            lat2: 26.26,
            lon2: 50.64,
            roadRank: 5,
            isRamp: false,
        };
        const exitRamp: RoadSegment = {
            lat1: 26.2548,
            lon1: 50.64009,
            lat2: 26.2558,
            lon2: 50.64036,
            roadRank: 1,
            isRamp: true,
        };
        snapper.snap(26.2546, 50.64003, 0, [straightHighway, exitRamp]);
        // Single noisy fix 11 m east right on top of the ramp, heading still straight (2°)
        const glitch = snapper.snap(26.255, 50.64013, 2, [straightHighway, exitRamp]);
        expect(glitch?.lon).toBeCloseTo(50.64, 5);
        expect(glitch?.isRamp).toBe(false);
    });

    it("never snaps across a median onto the opposite one-way carriageway from a far-left U-turn lane", () => {
        const snapper = createRoadSnapper();
        // Northbound carriageway (oneway=1, heading 0°) along lon = 50.64000
        const northbound: RoadSegment = {
            lat1: 26.25,
            lon1: 50.64,
            lat2: 26.26,
            lon2: 50.64,
            roadRank: 4,
            isRamp: false,
            oneway: 1,
        };
        // Opposite southbound carriageway (oneway=1, heading 180°) ~10 m to the west across the median
        const southbound: RoadSegment = {
            lat1: 26.26,
            lon1: 50.6399,
            lat2: 26.25,
            lon2: 50.6399,
            roadRank: 4,
            isRamp: false,
            oneway: 1,
        };

        // Establish lock heading north (0°)
        const approaching = snapper.snap(26.2545, 50.64, 0, [northbound, southbound]);
        expect(approaching?.lon).toBeCloseTo(50.64, 5);

        // Pull into the far-left U-turn pocket right beside the median (~6.5 m west of northbound, ~3.5 m east of southbound!)
        const inLeftUturLane = snapper.snap(26.255, 50.639935, 355, [northbound, southbound]);
        expect(inLeftUturLane?.lon).toBeCloseTo(50.64, 5);

        // Stopped at the red light (heading unknown / null): must STILL stay on northbound, never flip 180°
        const stoppedAtLight = snapper.snap(26.255, 50.639935, null, [northbound, southbound]);
        expect(stoppedAtLight?.lon).toBeCloseTo(50.64, 5);

        // After actually completing the U-turn and facing south (176°): snaps cleanly onto southbound
        const afterUturn = snapper.snap(26.2549, 50.63991, 176, [northbound, southbound]);
        expect(afterUturn?.lon).toBeCloseTo(50.6399, 5);
    });

    it("holds the current carriageway against a lateral jump onto an untagged parallel road", () => {
        const snapper = createRoadSnapper();
        const myLane: RoadSegment = {
            lat1: 26.25,
            lon1: 50.64,
            lat2: 26.26,
            lon2: 50.64,
            roadRank: 4,
            oneway: 0,
        };
        const parallelLeft: RoadSegment = {
            lat1: 26.25,
            lon1: 50.6399,
            lat2: 26.26,
            lon2: 50.6399,
            roadRank: 4,
            oneway: 0,
        };
        const locked = snapper.snap(26.2545, 50.64, 0, [myLane, parallelLeft]);
        expect(locked?.lon).toBeCloseTo(50.64, 5);

        // Far-left lane position (~6 m west of myLane, ~4 m east of parallelLeft)
        const huggingLeft = snapper.snap(26.255, 50.63994, 0, [myLane, parallelLeft]);
        expect(huggingLeft?.lon).toBeCloseTo(50.64, 5);
    });

    it("extracts oneway metadata from vector tile properties", () => {
        const segs = extractRoadSegments([
            {
                geometry: {
                    type: "LineString",
                    coordinates: [
                        [50.64, 26.25],
                        [50.64, 26.26],
                    ],
                },
                properties: { class: "primary", oneway: 1 },
            },
            {
                geometry: {
                    type: "LineString",
                    coordinates: [
                        [50.6399, 26.25],
                        [50.6399, 26.26],
                    ],
                },
                properties: { class: "primary", oneway: -1 },
            },
        ]);
        expect(segs).toHaveLength(2);
        expect(segs[0]?.oneway).toBe(1);
        expect(segs[1]?.oneway).toBe(-1);
    });

    it("snaps onto a same-direction left-turn pocket after two consistent fixes when clearly closer", () => {
        const snapper = createRoadSnapper();
        const straightLane: RoadSegment = {
            lat1: 26.25,
            lon1: 50.64,
            lat2: 26.26,
            lon2: 50.64,
            roadRank: 4,
            oneway: 1,
        };
        const leftTurnPocket: RoadSegment = {
            lat1: 26.254,
            lon1: 50.63992,
            lat2: 26.256,
            lon2: 50.63992,
            roadRank: 4,
            oneway: 1,
        };
        const locked = snapper.snap(26.2542, 50.64, 0, [straightLane, leftTurnPocket]);
        expect(locked?.lon).toBeCloseTo(50.64, 5);

        // Car moves into left-turn pocket (~2 m from pocket, ~6 m from straight lane) while facing straight (0°)
        const firstPocketFix = snapper.snap(26.2548, 50.63994, 0, [straightLane, leftTurnPocket]);
        expect(firstPocketFix?.lon).toBeCloseTo(50.63992, 5);
        const secondPocketFix = snapper.snap(26.255, 50.63994, 0, [straightLane, leftTurnPocket]);
        expect(secondPocketFix?.lon).toBeCloseTo(50.63992, 5);

        // When stopped (speedMps = 0), reduced hysteresis still rejects opposite oncoming oneway lanes.
        const oncoming: RoadSegment = {
            lat1: 26.256,
            lon1: 50.63991,
            lat2: 26.254,
            lon2: 50.63991,
            roadRank: 4,
            oneway: 1,
        };
        const stoppedSafe = snapper.snap(26.255, 50.639915, null, [leftTurnPocket, oncoming], 0);
        expect(stoppedSafe?.lon).toBeCloseTo(50.63992, 5);
    });
});
