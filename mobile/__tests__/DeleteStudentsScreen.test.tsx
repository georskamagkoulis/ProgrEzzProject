import { Alert } from "react-native";
import { act, fireEvent, screen } from "@testing-library/react-native";

import DeleteStudentsScreen from "../src/screens/DeleteStudentsScreen";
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

const LIST = "GET /api/students";
const DELETIONS = "POST /api/students/deletions";
const ANNA = {
    id: 1, fullName: "Άννα", grade: "LYK_C", region: "Γαλάτσι", changedSinceTimetable: false,
    emailConfirmed: true, addedAt: "2026-12-24T16:05:00Z", fromForm: true, inTimetable: true,
};
/** Added by the teacher, so never asked to confirm by the form. */
const ELENI = {
    ...ANNA, id: 2, fullName: "Ελένη", emailConfirmed: false, fromForm: false,
};
const FAKE = { ...ANNA, id: 3, fullName: "Ψεύτικος", emailConfirmed: false, inTimetable: false };
const FAKE_TOO = { ...FAKE, id: 4, fullName: "Ψεύτικος Δύο" };

const ALL = [ANNA, ELENI, FAKE, FAKE_TOO];

/** Presses the button that deletes, in the dialog shown last. */
async function confirm() {
    const buttons = jest.mocked(Alert.alert).mock.calls.at(-1)?.[2] ?? [];
    await act(async () => buttons.find(({ style }) => style === "destructive")?.onPress?.());
}

function row(name: string) {
    return screen.getByRole("checkbox", { name: new RegExp(`^${name}\\.`) });
}

describe("DeleteStudentsScreen", () => {
    beforeEach(() => {
        jest.spyOn(Alert, "alert").mockReset().mockImplementation(() => undefined);
        router.back.mockClear();
    });

    it("shows the newest first, with nobody chosen", async () => {
        serverRoutes({ [LIST]: answer(200, ALL) });
        await renderSignedIn(<DeleteStudentsScreen />);
        await screen.findByText("Άννα");

        const rows = screen.getAllByRole("checkbox");
        expect(rows.map((it) => it.props.accessibilityLabel.split(".")[0]))
            .toEqual(["Ψεύτικος Δύο", "Ψεύτικος", "Ελένη", "Άννα"]);
        rows.forEach((it) => expect(it).not.toBeChecked());
        expect(screen.getByRole("button", { name: "Δεν διάλεξες κανέναν" })).toBeDisabled();
    });

    it("chooses only those of the form who did not confirm, and deletes after a yes", async () => {
        const fake = serverRoutes({ [LIST]: answer(200, ALL), [DELETIONS]: answer(204) });
        await renderSignedIn(<DeleteStudentsScreen />);

        await fireEvent.press(await screen.findByText("Διάλεξε όσους δεν επιβεβαίωσαν (2)"));
        expect(row("Ελένη")).not.toBeChecked();
        expect(bodiesSentTo(fake, DELETIONS)).toEqual([]);
        await fireEvent.press(screen.getByText("Σβήσε 2 μαθητές"));
        expect(bodiesSentTo(fake, DELETIONS)).toEqual([]);
        expect(jest.mocked(Alert.alert).mock.calls[0]?.[1]).not.toContain("πρόγραμμα");
        await confirm();

        expect(bodiesSentTo(fake, DELETIONS)).toEqual([{ studentIds: [4, 3] }]);
        expect(router.back).toHaveBeenCalled();
    });

    it("leaves out who is in the timetable, who can still be ticked by hand", async () => {
        const real = { ...FAKE, id: 5, fullName: "Κώστας", inTimetable: true };
        serverRoutes({ [LIST]: answer(200, [...ALL, real]) });
        await renderSignedIn(<DeleteStudentsScreen />);

        await fireEvent.press(await screen.findByText("Διάλεξε όσους δεν επιβεβαίωσαν (2)"));
        expect(row("Κώστας")).not.toBeChecked();

        await fireEvent.press(row("Κώστας"));
        expect(screen.getByText("Σβήσε 3 μαθητές")).toBeTruthy();
    });

    it("says how many of the chosen are in the timetable", async () => {
        serverRoutes({ [LIST]: answer(200, ALL) });
        await renderSignedIn(<DeleteStudentsScreen />);
        await screen.findByText("Άννα");

        await fireEvent.press(row("Άννα"));
        await fireEvent.press(screen.getByText("Σβήσε 1 μαθητή"));
        await fireEvent.press(row("Ψεύτικος"));
        await fireEvent.press(screen.getByText("Σβήσε 2 μαθητές"));
        await fireEvent.press(row("Ελένη"));
        await fireEvent.press(screen.getByText("Σβήσε 3 μαθητές"));

        const texts = jest.mocked(Alert.alert).mock.calls.map(([, text]) => text);
        expect(texts[0]).toContain(" Είναι στο πρόγραμμά σου");
        expect(texts[1]).toContain("Ένας από αυτούς είναι στο πρόγραμμά σου");
        expect(texts[2]).toContain("2 από αυτούς είναι στο πρόγραμμά σου");
    });

    it("unticks one, or everyone", async () => {
        serverRoutes({ [LIST]: answer(200, ALL) });
        await renderSignedIn(<DeleteStudentsScreen />);
        await screen.findByText("Άννα");

        await fireEvent.press(row("Άννα"));
        await fireEvent.press(row("Ελένη"));
        await fireEvent.press(row("Άννα"));
        expect(screen.getByText("Σβήσε 1 μαθητή")).toBeTruthy();
        await fireEvent.press(screen.getByText("Μη διαλέξεις κανέναν"));

        expect(row("Ελένη")).not.toBeChecked();
        expect(screen.queryByText("Μη διαλέξεις κανέναν")).toBeNull();
    });

    it("reads the list again when it does not know whether they were deleted", async () => {
        serverRoutes({
            [LIST]: [answer(200, ALL), answer(200, [ANNA, ELENI, FAKE])],
            [DELETIONS]: answer(503),
        });
        await renderSignedIn(<DeleteStudentsScreen />);
        await screen.findByText("Άννα");

        await fireEvent.press(row("Ψεύτικος Δύο"));
        await fireEvent.press(row("Ψεύτικος"));
        await fireEvent.press(screen.getByText("Σβήσε 2 μαθητές"));
        await confirm();

        expect(await screen.findByText("Σβήσε 1 μαθητή")).toBeTruthy();
        expect(screen.queryByText("Ψεύτικος Δύο")).toBeNull();
        expect(screen.getByText(/από τη δική μας πλευρά/)).toBeTruthy();
        expect(router.back).not.toHaveBeenCalled();
    });

    it("says they are gone when only the answer was lost", async () => {
        serverRoutes({
            [LIST]: [answer(200, ALL), answer(200, [ANNA, ELENI, FAKE])],
            [DELETIONS]: answer(503),
        });
        await renderSignedIn(<DeleteStudentsScreen />);
        await screen.findByText("Άννα");

        await fireEvent.press(row("Ψεύτικος Δύο"));
        await fireEvent.press(screen.getByText("Σβήσε 1 μαθητή"));
        await confirm();

        expect(await screen.findByText("Οι μαθητές που διάλεξες έχουν σβηστεί.")).toBeTruthy();
        expect(screen.queryByText(/από τη δική μας πλευρά/)).toBeNull();
    });
});
