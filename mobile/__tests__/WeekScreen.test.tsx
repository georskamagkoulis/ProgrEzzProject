import { fireEvent, screen } from "@testing-library/react-native";

import WeekScreen from "../src/screens/WeekScreen";
import { answer, bodiesSentTo, serverRoutes } from "../testing/fakeFetch";
import { router } from "../testing/router";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));
jest.mock("expo-router", () => jest.requireActual("../testing/router").expoRouter);

const WEEK = {
    work: [{ day: "TUESDAY", start: "16:00:00", end: "20:00:00" }],
    blocked: [],
    makeup: [],
    schoolRegionId: null,
};
const REGIONS = [{ id: 1, name: "Γαλάτσι" }, { id: 2, name: "Νέο Ηράκλειο" }];

async function showWeek(saveAnswer = answer(204)) {
    const fake = serverRoutes({
        "GET /api/week": answer(200, WEEK),
        "GET /api/regions": answer(200, REGIONS),
        "PUT /api/week": saveAnswer,
    });
    await renderSignedIn(<WeekScreen />);
    await screen.findByText("Τρίτη 16:00–20:00");
    return fake;
}

describe("WeekScreen", () => {
    it("adds a window and saves the whole week, without seconds", async () => {
        const fake = await showWeek();

        // The first list's form: Monday, 16:00 to 18:00 as it starts.
        await fireEvent.press(screen.getAllByText("Πρόσθεσε αυτή την ώρα")[0]!);
        await fireEvent.press(screen.getByText("Αποθήκευση"));

        expect(bodiesSentTo(fake, "PUT /api/week")).toEqual([{
            work: [
                { day: "TUESDAY", start: "16:00", end: "20:00" },
                { day: "MONDAY", start: "16:00", end: "18:00" },
            ],
            blocked: [],
            makeup: [],
            schoolRegionId: null,
        }]);
        expect(router.back).toHaveBeenCalled();
    });

    it("shows the server's problem next to the window it is about, and stays", async () => {
        await showWeek(answer(400, {
            code: "INVALID_DATA",
            problems: [{ field: "work[0]", code: "OVERLAPPING" }],
        }));

        await fireEvent.press(screen.getByText("Αποθήκευση"));

        expect(await screen.findByText("Πέφτει πάνω σε άλλη ώρα της ίδιας λίστας."))
            .toBeTruthy();
        expect(router.back).not.toHaveBeenCalled();

        // Once the window is taken out, the message would be about another row: it goes.
        await fireEvent.press(screen.getByLabelText("Βγάλε: Τρίτη 16:00–20:00"));
        expect(screen.queryByText("Πέφτει πάνω σε άλλη ώρα της ίδιας λίστας.")).toBeNull();
    });

    it("asks for the school's region once there are school hours", async () => {
        await showWeek();
        expect(screen.queryByText("Περιοχή: δεν έχει διαλεχτεί")).toBeNull();

        await fireEvent.press(screen.getAllByText("Πρόσθεσε αυτή την ώρα")[1]!);
        await fireEvent.changeText(screen.getByLabelText("Γράψε την περιοχή"), "ηρακλ");
        await fireEvent.press(screen.getByLabelText("Διάλεξε Νέο Ηράκλειο"));

        expect(screen.getByText("Περιοχή: Νέο Ηράκλειο")).toBeTruthy();
    });
});

describe("RegionPicker", () => {
    it("says where to add a region that is not among the teacher's", async () => {
        serverRoutes({
            "GET /api/week": answer(200, { ...WEEK, schoolRegionId: 1 }),
            "GET /api/regions": answer(200, REGIONS),
        });
        await renderSignedIn(<WeekScreen />);

        await fireEvent.changeText(await screen.findByLabelText("Άλλη περιοχή"), "Σταυρός");

        expect(screen.getByText(/«Οι περιοχές μου»/)).toBeTruthy();
    });
});
