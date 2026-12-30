import { describe, expect, it } from "vite-plus/test";
import {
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
});
