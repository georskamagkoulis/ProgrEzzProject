import { Share } from "react-native";
import { fireEvent, screen } from "@testing-library/react-native";

import { problemsOfList } from "../src/api/hooks";
import { Readiness } from "../src/api/types";
import { missingItems } from "../src/missing";
import DurationsScreen from "../src/screens/DurationsScreen";
import FormLinkScreen from "../src/screens/FormLinkScreen";
import TravelScreen, { tripsToShow } from "../src/screens/TravelScreen";
import { answer, bodiesSentTo, serverRoutes } from "../testing/fakeFetch";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));
jest.mock("expo-router", () => jest.requireActual("../testing/router").expoRouter);

describe("problemsOfList", () => {
    it("puts each problem at its row, and the list's own apart", () => {
        expect(problemsOfList({
            "work": "Λίστα",
            "work[2].end": "Τέλος",
            "work[2].start": "Αρχή",
            "makeup[0]": "Άλλη λίστα",
        }, "work")).toEqual({ ofList: "Λίστα", byRow: { 2: "Τέλος" } });
    });
});

describe("tripsToShow", () => {
    it("adds the missing trips, found by name, before the saved ones", () => {
        const report: Readiness = {
            weekMissing: false, durationsMissing: false, schoolRegionMissing: false, regionsMissing: false,
            preferences: [],
            missingTravelTimes: [{ region: "Γαλάτσι", otherRegion: "Παγκράτι" }],
        };
        const regions = [{ id: 1, name: "Γαλάτσι" }, { id: 2, name: "Νέο Ηράκλειο" },
            { id: 3, name: "Παγκράτι" }];

        expect(tripsToShow([{ regionId: 1, otherRegionId: 2, minutes: 20 }], report, regions))
            .toEqual([
                { regionId: 1, otherRegionId: 3, minutes: null },
                { regionId: 1, otherRegionId: 2, minutes: 20 },
            ]);
    });

    it("adds the trips that only cancellations wait for, each pair once", () => {
        const none = { weekMissing: false, durationsMissing: false, schoolRegionMissing: false, regionsMissing: false,
            preferences: [] };
        const regions = [{ id: 1, name: "Γαλάτσι" }, { id: 2, name: "Νέο Ηράκλειο" },
            { id: 3, name: "Παγκράτι" }];
        const forBuild = { ...none, missingTravelTimes: [
            { region: "Γαλάτσι", otherRegion: "Παγκράτι" }] };
        const forWeeks = { ...none, missingTravelTimes: [
            { region: "Παγκράτι", otherRegion: "Γαλάτσι" },
            { region: "Γαλάτσι", otherRegion: "Νέο Ηράκλειο" }] };

        expect(tripsToShow([], forBuild, regions, forWeeks)).toEqual([
            { regionId: 1, otherRegionId: 3, minutes: null },
            { regionId: 1, otherRegionId: 2, minutes: null, forWeeksOnly: true },
        ]);
    });
});

describe("TravelScreen", () => {
    it("sends only the trips the teacher timed: a guess never reaches the engine", async () => {
        const fake = serverRoutes({
            "GET /api/travel-times": answer(200, { travelTimes: [] }),
            "GET /api/readiness": answer(200, {
                weekMissing: false, durationsMissing: false, schoolRegionMissing: false, regionsMissing: false,
                preferences: [],
                missingTravelTimes: [
                    { region: "Γαλάτσι", otherRegion: "Νέο Ηράκλειο" },
                    { region: "Γαλάτσι", otherRegion: "Παγκράτι" },
                ],
            }),
            "GET /api/regions": answer(200, [{ id: 1, name: "Γαλάτσι" },
                { id: 2, name: "Νέο Ηράκλειο" }, { id: 3, name: "Παγκράτι" }]),
            "PUT /api/travel-times": answer(204),
        });
        await renderSignedIn(<TravelScreen />);

        await fireEvent.press((await screen.findAllByText("Βάλε χρόνο"))[0]!);
        await fireEvent(screen.getByLabelText("Χρόνος"), "accessibilityAction",
            { nativeEvent: { actionName: "increment" } });
        await fireEvent.press(screen.getByText("Αποθήκευση"));

        expect(bodiesSentTo(fake, "PUT /api/travel-times")).toEqual([{
            travelTimes: [{ regionId: 1, otherRegionId: 2, minutes: 20 }],
        }]);
    });
});

describe("DurationsScreen", () => {
    it("saves one length for each size of group, from one student up", async () => {
        const fake = serverRoutes({
            "GET /api/durations": answer(200, { durations: [{ groupSize: 1, minutes: 60 }] }),
            "PUT /api/durations": answer(204),
        });
        await renderSignedIn(<DurationsScreen />);
        await screen.findByText("Ατομικό μάθημα");

        await fireEvent(screen.getByLabelText("Μέχρι πόσοι μαθητές σε ομάδα"),
            "accessibilityAction", { nativeEvent: { actionName: "increment" } });
        await fireEvent.press(screen.getByText("Αποθήκευση"));

        expect(bodiesSentTo(fake, "PUT /api/durations")).toEqual([{
            durations: [{ groupSize: 1, minutes: 60 }, { groupSize: 2, minutes: 60 }],
        }]);
    });
});

describe("FormLinkScreen", () => {
    it("opens a closed form and then shares its address", async () => {
        const fake = serverRoutes({
            "GET /api/form-link": [
                answer(200, { token: null, open: false }),
                answer(200, { token: "abc", open: true }),
            ],
            "PUT /api/form-link": answer(200, { token: "abc", open: true }),
        });
        const share = jest.spyOn(Share, "share")
            .mockResolvedValue({ action: "sharedAction", activityType: undefined });
        await renderSignedIn(<FormLinkScreen />);

        await fireEvent.press(await screen.findByText("Άνοιξε τη φόρμα"));
        await fireEvent.press(await screen.findByText("Στείλε το link στους μαθητές"));

        expect(bodiesSentTo(fake, "PUT /api/form-link")).toEqual([{ open: true }]);
        expect(share).toHaveBeenCalledWith({
            message: expect.stringContaining("https://api.test/form#abc") as string,
        });
    });
});

describe("a teacher without regions", () => {
    it("is sent to add them, before the timetable and before the form opens", async () => {
        expect(missingItems({
            weekMissing: false, durationsMissing: false, schoolRegionMissing: false,
            regionsMissing: true, preferences: [], missingTravelTimes: [],
        }).map(({ href }) => href)).toEqual(["/regions"]);

        serverRoutes({
            "GET /api/form-link": answer(200, { token: null, open: false }),
            "PUT /api/form-link": answer(400, {
                code: "INVALID_DATA", problems: [{ field: "regions", code: "REQUIRED" }],
            }),
        });
        await renderSignedIn(<FormLinkScreen />);
        await fireEvent.press(await screen.findByText("Άνοιξε τη φόρμα"));

        expect(await screen.findByText(/Βάλε πρώτα τις περιοχές/)).toBeTruthy();
    });
});
