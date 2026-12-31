import { Alert } from "react-native";
import { act, fireEvent, screen } from "@testing-library/react-native";

import RegionsScreen from "../src/screens/RegionsScreen";
import { answer, bodiesSentTo, serverRoutes } from "../testing/fakeFetch";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));
jest.mock("expo-router", () => jest.requireActual("../testing/router").expoRouter);

const GALATSI = { id: 1, name: "Γαλάτσι", added: false };
const STAVROS = { id: 30, name: "Σταυρός", added: true };
const READY = [{ id: 1, name: "Γαλάτσι" }, { id: 2, name: "Νέο Ηράκλειο" }];
const NAME = "Όνομα περιοχής";

async function show(routes: Parameters<typeof serverRoutes>[0]) {
    const fake = serverRoutes({ "GET /api/regions/ready": answer(200, READY), ...routes });
    await renderSignedIn(<RegionsScreen />);
    await screen.findByLabelText(NAME);
    return fake;
}

const refused = (field: string, code: string) =>
    answer(400, { code: "INVALID_DATA", problems: [{ field, code }] });

/** Presses "Βγάλε" of a region, and then the button of the question that removes it. */
async function remove(name: string) {
    const alert = jest.spyOn(Alert, "alert").mockImplementation(() => undefined);
    await fireEvent.press(screen.getByLabelText(`Βγάλε: ${name}`));
    await act(async () => {
        alert.mock.calls.at(-1)?.[2]?.find((button) => button.text === "Βγάλ' την")?.onPress?.();
    });
}

describe("RegionsScreen", () => {
    it("adds a region that is not among the ready ones", async () => {
        const fake = await show({
            "GET /api/regions": [answer(200, []), answer(200, [STAVROS])],
            "POST /api/regions": answer(201, STAVROS),
        });
        expect(screen.getByText("Δεν έχεις βάλει ακόμα περιοχές.")).toBeTruthy();

        await fireEvent.changeText(screen.getByLabelText(NAME), "Σταυρός");
        await fireEvent.press(screen.getByText("Πρόσθεσε"));

        expect(await screen.findByLabelText("Βγάλε: Σταυρός")).toBeTruthy();
        expect(bodiesSentTo(fake, "POST /api/regions")).toEqual([{ name: "Σταυρός" }]);
        expect(screen.getByLabelText(NAME).props.value).toBe("");
    });

    it("suggests the ready regions that are not there yet, whatever the accents", async () => {
        const fake = await show({
            "GET /api/regions": answer(200, [GALATSI]),
            "POST /api/regions": answer(201, { id: 2, name: "Νέο Ηράκλειο", added: false }),
        });

        await fireEvent.changeText(screen.getByLabelText(NAME), "ηρακ");
        expect(await screen.findByLabelText("Πρόσθεσε Νέο Ηράκλειο")).toBeTruthy();
        await fireEvent.changeText(screen.getByLabelText(NAME), "γαλατ");
        expect(screen.queryByLabelText("Πρόσθεσε Γαλάτσι")).toBeNull();
        await fireEvent.changeText(screen.getByLabelText(NAME), "ηρακ");
        await fireEvent.press(screen.getByLabelText("Πρόσθεσε Νέο Ηράκλειο"));

        expect(bodiesSentTo(fake, "POST /api/regions")).toEqual([{ name: "Νέο Ηράκλειο" }]);
    });

    it("says in its own words why a name was refused, until it is changed", async () => {
        await show({
            "GET /api/regions": answer(200, [STAVROS]),
            "POST /api/regions": [refused("name", "INVALID"), refused("name", "DUPLICATE"),
                refused("regions", "TOO_LONG")],
        });
        for (const text of [/χωρίς αριθμούς/, /Την έχεις ήδη/, /τις 40 περιοχές/]) {
            await fireEvent.changeText(screen.getByLabelText(NAME), "Κάτι");
            await fireEvent.press(screen.getByText("Πρόσθεσε"));
            expect(await screen.findByText(text)).toBeTruthy();

            await fireEvent.changeText(screen.getByLabelText(NAME), "Κάτι άλλο");
            expect(screen.queryByText(text)).toBeNull();
        }
    });

    it("renames only a region the teacher added", async () => {
        const fake = await show({
            "GET /api/regions": [answer(200, [GALATSI, STAVROS]),
                answer(200, [GALATSI, { ...STAVROS, name: "Σταυρός Λαμίας" }])],
            "PUT /api/regions/30": answer(204),
        });
        expect(screen.queryByLabelText("Διόρθωσε το όνομα: Γαλάτσι")).toBeNull();

        await fireEvent.press(screen.getByLabelText("Διόρθωσε το όνομα: Σταυρός"));
        await fireEvent.changeText(screen.getByLabelText("Σωστό όνομα"), "Σταυρός Λαμίας");
        await fireEvent.press(screen.getByText("Αποθήκευση"));

        expect(await screen.findByLabelText("Βγάλε: Σταυρός Λαμίας")).toBeTruthy();
        expect(bodiesSentTo(fake, "PUT /api/regions/30")).toEqual([{ name: "Σταυρός Λαμίας" }]);
        expect(screen.queryByLabelText("Σωστό όνομα")).toBeNull();
    });

    it("says who still needs a region that cannot be removed", async () => {
        await show({
            "GET /api/regions": answer(200, [STAVROS]),
            "DELETE /api/regions/30": answer(409, {
                code: "REGION_IN_USE", students: ["Άννα", "Βασίλης", "Γιάννης", "Δήμητρα",
                    "Ελένη", "Ζωή", "Ηλίας"], school: true, timetable: true, openForm: true,
            }),
        });

        await remove("Σταυρός");

        const text = await screen.findByText(/Δεν βγήκε/);
        expect(text).toHaveTextContent(/Άννα, Βασίλης, Γιάννης, Δήμητρα, Ελένη και 2 ακόμα\./);
        expect(text).toHaveTextContent(/φροντιστηρίου.*νέο πρόγραμμα.*κλείσε τη φόρμα/);
        expect(screen.getByLabelText("Βγάλε: Σταυρός")).toBeTruthy();
    });

    it("keeps every button off until the list was read again, and what is typed meanwhile",
        async () => {
            const fake = await show({
                "GET /api/regions": [answer(200, [GALATSI]), answer(200, [GALATSI, STAVROS])],
                "POST /api/regions": answer(201, STAVROS),
            });
            const served = globalThis.fetch;
            let release: () => void = () => undefined;
            const held = new Promise<void>((resolve) => { release = resolve; });
            // The first read after the addition waits.
            globalThis.fetch = (async (url: string, init: RequestInit) => {
                if (init.method === "GET") {
                    await held;
                }
                return served(url, init);
            }) as typeof fetch;

            await fireEvent.changeText(screen.getByLabelText(NAME), "Σταυρός");
            await fireEvent.press(screen.getByText("Πρόσθεσε"));
            expect(await screen.findByText("Μπήκε: Σταυρός.")).toBeTruthy();
            await fireEvent.changeText(screen.getByLabelText(NAME), "Ροδίτσα");

            expect(screen.getByLabelText("Βγάλε: Γαλάτσι")).toBeDisabled();
            await fireEvent.press(screen.getByText("Πρόσθεσε"));
            expect(bodiesSentTo(fake, "POST /api/regions")).toHaveLength(1);

            await act(async () => release());
            expect(await screen.findByLabelText("Βγάλε: Σταυρός")).toBeEnabled();
            expect(screen.getByLabelText(NAME).props.value).toBe("Ροδίτσα");
        });

    it("shows no list that may be old, when it cannot be read after a change", async () => {
        await show({
            "GET /api/regions": [answer(200, [STAVROS]), answer(500), answer(200, [])],
            "DELETE /api/regions/30": answer(204),
        });

        await remove("Σταυρός");
        await fireEvent.press(await screen.findByText("Δοκίμασε ξανά"));

        expect(await screen.findByText("Δεν έχεις βάλει ακόμα περιοχές.")).toBeTruthy();
    });

    it("reads the list again although the answer of a removal was lost", async () => {
        await show({
            "GET /api/regions": [answer(200, [GALATSI, STAVROS]), answer(200, [GALATSI])],
            "DELETE /api/regions/30": answer(500),
        });

        await remove("Σταυρός");

        expect(await screen.findByText("Η περιοχή έχει βγει.")).toBeTruthy();
        expect(screen.queryByLabelText("Βγάλε: Σταυρός")).toBeNull();
    });
});
