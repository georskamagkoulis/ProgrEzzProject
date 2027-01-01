import { act, fireEvent, screen } from "@testing-library/react-native";

import { Wishes } from "../src/api/types";
import WishesScreen from "../src/screens/WishesScreen";
import { answer, bodiesSentTo, serverRoutes } from "../testing/fakeFetch";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));

const REGIONS = [{ id: 1, name: "Γαλάτσι", added: false }, { id: 2, name: "Κυψέλη", added: false }];
const NONE: Wishes = { regions: [], days: [] };
const KYPSELI: Wishes["regions"][number] = {
    regionId: 2, rule: "ONLY_ON", days: ["TUESDAY", "THURSDAY"],
};
const FRIDAY: Wishes["days"][number] = { day: "FRIDAY", atMost: 2 };
const PUT = "PUT /api/wishes";
const ONLY = "Σε μια περιοχή, μόνο κάποιες μέρες";
const NOT = "Σε μια περιοχή, όχι κάποιες μέρες";
const FEW = "Λίγα ή κανένα μάθημα μια μέρα";

async function show(routes: Parameters<typeof serverRoutes>[0]) {
    const fake = serverRoutes({ "GET /api/regions": answer(200, REGIONS), ...routes });
    await renderSignedIn(<WishesScreen />);
    await screen.findByText("Τι έχεις ζητήσει");
    return fake;
}

const press = (label: string) => fireEvent.press(screen.getByLabelText(label));

describe("WishesScreen", () => {
    it("adds a region with its days, whatever the order they are tapped in", async () => {
        const fake = await show({
            "GET /api/wishes": [answer(200, NONE), answer(200, { ...NONE, regions: [KYPSELI] })],
            [PUT]: answer(204),
        });
        expect(screen.getByText("Τίποτα ακόμα.")).toBeTruthy();

        await press(ONLY);
        expect(screen.getByLabelText("Πρόσθεσε")).toBeDisabled();
        await press("Κυψέλη");
        for (const day of ["Πέμπτη", "Δευτέρα", "Τρίτη", "Δευτέρα"]) {
            await press(day);
        }
        await press("Πρόσθεσε");

        expect(await screen.findByLabelText("Βγάλε: Κυψέλη: μόνο Τρίτη και Πέμπτη")).toBeTruthy();
        expect(screen.getByText(/Μπήκε.*θα προσπαθήσει/)).toBeTruthy();
        expect(bodiesSentTo(fake, PUT)).toEqual([{ regions: [KYPSELI], days: [] }]);
        // The form is empty again.
        expect(screen.queryByLabelText("Πρόσθεσε")).toBeNull();
    });

    it("adds the most lessons of a day to what is there, down to a day off", async () => {
        const fake = await show({
            "GET /api/wishes": [answer(200, { regions: [KYPSELI], days: [FRIDAY] }),
                answer(200, { regions: [KYPSELI], days: [{ day: "MONDAY", atMost: 0 }, FRIDAY] })],
            [PUT]: answer(204),
        });

        await press(FEW);
        // It has a wish already.
        expect(screen.queryByLabelText("Παρασκευή")).toBeNull();
        await press("Δευτέρα");
        const most = screen.getByLabelText("Το πολύ");
        for (let i = 0; i < 2; i++) {
            await fireEvent(most, "accessibilityAction", {
                nativeEvent: { actionName: "decrement" },
            });
        }
        await press("Πρόσθεσε");

        expect(await screen.findByText(/Μπήκε/)).toBeTruthy();
        expect(bodiesSentTo(fake, PUT)).toEqual([{
            regions: [KYPSELI], days: [FRIDAY, { day: "MONDAY", atMost: 0 }],
        }]);
    });

    it("takes one out and sends the others", async () => {
        const fake = await show({
            "GET /api/wishes": [answer(200, { regions: [KYPSELI], days: [FRIDAY] }),
                answer(200, { regions: [KYPSELI], days: [] })],
            [PUT]: answer(204),
        });

        await press("Βγάλε: Παρασκευή: το πολύ 2 μαθήματα");

        expect(await screen.findByText(/Βγήκε/)).toBeTruthy();
        expect(screen.queryByLabelText(/Βγάλε: Παρασκευή/)).toBeNull();
        expect(bodiesSentTo(fake, PUT)).toEqual([{ regions: [KYPSELI], days: [] }]);
    });

    it("offers no region that has a wish, and refuses all seven days", async () => {
        await show({ "GET /api/wishes": answer(200, { ...NONE, regions: [KYPSELI] }) });

        await press(NOT);
        expect(screen.queryByLabelText("Κυψέλη")).toBeNull();
        await press("Γαλάτσι");
        for (const day of ["Δευτέρα", "Τρίτη", "Τετάρτη", "Πέμπτη", "Παρασκευή", "Σάββατο",
            "Κυριακή"]) {
            await press(day);
        }

        expect(screen.getByText(/Δεν μένει μέρα/)).toBeTruthy();
        expect(screen.getByLabelText("Πρόσθεσε")).toBeDisabled();
    });

    it("says that the teacher has no regions yet", async () => {
        await show({ "GET /api/wishes": answer(200, NONE), "GET /api/regions": answer(200, []) });

        await press(ONLY);

        expect(screen.getByText(/Δεν έχεις βάλει ακόμα περιοχές/)).toBeTruthy();
    });

    it("keeps what was chosen when it is refused, and says why", async () => {
        await show({
            "GET /api/wishes": answer(200, NONE),
            [PUT]: answer(400, {
                code: "INVALID_DATA",
                problems: [{ field: "regions[0].regionId", code: "UNKNOWN_REGION" }],
            }),
        });
        await press(ONLY);
        await press("Κυψέλη");
        await press("Τρίτη");
        await press("Πρόσθεσε");

        expect(await screen.findByText("Διάλεξε περιοχή από τη λίστα.")).toBeTruthy();
        expect(screen.getByLabelText("Τρίτη")).toBeChecked();

        await press("Πέμπτη");
        expect(screen.queryByText("Διάλεξε περιοχή από τη λίστα.")).toBeNull();
    });

    it("shows the wishes again although the answer of a change was lost", async () => {
        await show({
            "GET /api/wishes": [answer(200, { ...NONE, days: [FRIDAY] }), answer(200, NONE)],
            [PUT]: answer(500),
        });

        await press("Βγάλε: Παρασκευή: το πολύ 2 μαθήματα");

        expect(await screen.findByText("Τίποτα ακόμα.")).toBeTruthy();
        expect(screen.getByText(/Βγήκε/)).toBeTruthy();
    });

    it("counts an addition as made, when only its answer was lost", async () => {
        await show({
            "GET /api/wishes": [answer(200, NONE), answer(200, { ...NONE, regions: [KYPSELI] })],
            [PUT]: answer(500),
        });
        await press(ONLY);
        await press("Κυψέλη");
        await press("Τρίτη");
        await press("Πέμπτη");
        await press("Πρόσθεσε");

        expect(await screen.findByText(/Μπήκε/)).toBeTruthy();
        expect(screen.queryByText(/δική μας πλευρά/)).toBeNull();
        expect(screen.queryByLabelText("Πρόσθεσε")).toBeNull();
    });

    it("says beside its line that a wish was not taken out", async () => {
        await show({
            "GET /api/wishes": answer(200, { ...NONE, days: [FRIDAY] }), [PUT]: answer(500),
        });

        await press("Βγάλε: Παρασκευή: το πολύ 2 μαθήματα");

        expect(await screen.findByText(/δική μας πλευρά/)).toBeTruthy();
        expect(screen.getByLabelText(/Βγάλε: Παρασκευή/)).toBeEnabled();
    });

    it("offers nothing to change until the list was read after a lost change", async () => {
        await show({
            "GET /api/wishes": [answer(200, { ...NONE, days: [FRIDAY] }), answer(500),
                answer(200, NONE)],
            [PUT]: answer(500),
        });
        await press("Βγάλε: Παρασκευή: το πολύ 2 μαθήματα");
        const again = await screen.findByText("Δοκίμασε ξανά");
        const served = globalThis.fetch;
        let release: () => void = () => undefined;
        const held = new Promise<void>((resolve) => { release = resolve; });
        globalThis.fetch = (async (url: string, init: RequestInit) => {
            await held;
            return served(url, init);
        }) as typeof fetch;

        await fireEvent.press(again);
        // The old list would send Friday again.
        expect(screen.queryByLabelText(/Βγάλε/)).toBeNull();
        expect(screen.getByLabelText("Φορτώνει")).toBeTruthy();

        await act(async () => release());
        expect(await screen.findByText("Τίποτα ακόμα.")).toBeTruthy();
    });

    it("sends a second press only once, and forgets the days of the other sentence", async () => {
        const fake = await show({
            "GET /api/wishes": [answer(200, NONE), answer(200, { ...NONE,
                regions: [{ regionId: 2, rule: "NOT_ON", days: ["MONDAY"] }] })],
            [PUT]: answer(204),
        });
        await press(ONLY);
        await press("Κυψέλη");
        await press("Τρίτη");
        await press(NOT);
        await press("Δευτέρα");
        // Pressed again, the same sentence keeps its days.
        await press(NOT);
        const add = screen.getByLabelText("Πρόσθεσε");
        await act(async () => {
            void fireEvent.press(add);
            void fireEvent.press(add);
        });

        expect(await screen.findByLabelText("Βγάλε: Κυψέλη: όχι Δευτέρα")).toBeTruthy();
        expect(bodiesSentTo(fake, PUT)).toEqual([{
            regions: [{ regionId: 2, rule: "NOT_ON", days: ["MONDAY"] }], days: [],
        }]);
    });

    it("takes no more than ten", async () => {
        const days = (["MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY", "SATURDAY",
            "SUNDAY"] as const).map((day) => ({ day, atMost: 3 }));
        const regions = [1, 2, 3].map((regionId) => ({ ...KYPSELI, regionId }));
        await show({ "GET /api/wishes": answer(200, { regions, days }) });

        expect(screen.getByText(/Έφτασες τις 10/)).toBeTruthy();
        expect(screen.queryByText("Νέα προτίμηση")).toBeNull();
    });
});
