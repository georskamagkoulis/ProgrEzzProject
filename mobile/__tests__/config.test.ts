import { apiUrl } from "../src/config";

describe("apiUrl", () => {
    it("uses the configured address, without a trailing slash", () => {
        expect(apiUrl("https://api.example.gr/", undefined, false)).toBe("https://api.example.gr");
    });

    it("finds the developer's computer from Expo when nothing is configured", () => {
        expect(apiUrl(undefined, "192.168.1.20:8081", true)).toBe("http://192.168.1.20:8080");
    });

    it("refuses plain http in a release build: every request carries the token", () => {
        expect(() => apiUrl("http://api.example.gr", undefined, false)).toThrow("https");
    });

    it("takes an empty address as not set", () => {
        expect(apiUrl("", "192.168.1.20:8081", true)).toBe("http://192.168.1.20:8080");
    });

    it("refuses to guess in a release build", () => {
        expect(() => apiUrl(undefined, "192.168.1.20:8081", false)).toThrow();
    });
});
