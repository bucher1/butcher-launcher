import { describe, expect, it } from "vite-plus/test";
import { resolveBackend } from "./backend-name";

describe("resolveBackend", () => {
    it("resolves the OSM backend", () => {
        expect(resolveBackend("?backend=osm")).toBe("osm");
    });

    it("falls back to osm for a missing parameter", () => {
        expect(resolveBackend("")).toBe("osm");
        expect(resolveBackend("?other=1")).toBe("osm");
    });

    it("falls back to osm for unknown or retired backends", () => {
        expect(resolveBackend("?backend=bing")).toBe("osm");
        expect(resolveBackend("?backend=mapbox")).toBe("osm");
        expect(resolveBackend("?backend=googlemaps")).toBe("osm");
        expect(resolveBackend("?backend=")).toBe("osm");
    });

    it("ignores unrelated parameters around the backend", () => {
        expect(resolveBackend("?a=1&backend=osm&b=2")).toBe("osm");
    });
});
