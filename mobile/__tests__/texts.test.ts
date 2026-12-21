import { ApiError } from "../src/api/client";
import { failureText, waitText } from "../src/texts";

describe("waitText", () => {
    it("says minutes and hours, never thousands of minutes", () => {
        expect(waitText(30)).toBe("σε ένα λεπτό");
        expect(waitText(600)).toBe("σε 10 λεπτά");
        expect(waitText(3600)).toBe("σε μία ώρα");
        expect(waitText(86401)).toBe("σε 25 ώρες");
    });
});

describe("failureText", () => {
    it("tells a missing connection from a fault of the server", () => {
        expect(failureText(new ApiError(0))).toContain("internet");
        expect(failureText(new ApiError(500))).toContain("δική μας πλευρά");
        expect(failureText(new TypeError())).toContain("εφαρμογή");
    });
});
