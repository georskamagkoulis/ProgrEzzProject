import { Alert, Share } from "react-native";
import { act, fireEvent, screen } from "@testing-library/react-native";

import StudentScreen from "../src/screens/StudentScreen";
import { answer, bodiesSentTo, serverRoutes } from "../testing/fakeFetch";
import { params, router } from "../testing/router";
import { renderSignedIn } from "../testing/signedIn";

jest.mock("../src/config", () => ({ apiUrl: () => "https://api.test" }));
jest.mock("../src/auth/tokenStore", () => ({
    loadToken: jest.fn(),
    saveToken: jest.fn(),
    deleteToken: jest.fn(),
}));
jest.mock("expo-router", () => jest.requireActual("../testing/router").expoRouter);

const SUBJECTS = [{ id: 3, name: "Αρχαία" }, { id: 4, name: "Φυσική" }];
const REGIONS = [{ id: 1, name: "Γαλάτσι" }, { id: 2, name: "Νέο Ηράκλειο" }];
const ANNA = {
    fullName: "Άννα", email: "anna@example.gr", grade: "LYK_C", regionId: 1,
    enrollments: [{ subjectId: 3, lessonsPerWeek: 2, groupPreference: "EITHER" }],
    preferences: [{ day: "TUESDAY", start: "17:00:00", end: "19:00:00" }],
    makeup: [],
};

function serve(extra: Parameters<typeof serverRoutes>[0] = {}) {
    return serverRoutes({
        "GET /api/subjects": answer(200, SUBJECTS),
        "GET /api/regions": answer(200, REGIONS),
        "GET /api/students/9": answer(200, ANNA),
        ...extra,
    });
}

describe("StudentScreen", () => {
    it("corrects a student, the region included, and goes back", async () => {
        params.id = "9";
        const fake = serve({ "PUT /api/students/9": answer(204) });
        await renderSignedIn(<StudentScreen />);
        await screen.findByDisplayValue("Άννα");

        await fireEvent.changeText(screen.getByLabelText("Άλλη περιοχή"), "ηρακλ");
        await fireEvent.press(screen.getByLabelText("Διάλεξε Νέο Ηράκλειο"));
        await fireEvent.press(screen.getByText("Αποθήκευση"));

        expect(bodiesSentTo(fake, "PUT /api/students/9")).toEqual([{
            ...ANNA,
            regionId: 2,
            preferences: [{ day: "TUESDAY", start: "17:00", end: "19:00" }],
        }]);
        expect(router.back).toHaveBeenCalled();
    });

    it("adds a new student with the subjects ticked", async () => {
        params.id = "new";
        const fake = serve({ "POST /api/students": answer(201, { id: 10 }) });
        await renderSignedIn(<StudentScreen />);
        await screen.findByText("Αρχαία");

        await fireEvent.changeText(screen.getByLabelText("Ονοματεπώνυμο"), "Νίκος");
        await fireEvent.press(screen.getAllByText("Το παίρνει")[1]!);
        await fireEvent.press(screen.getByText("Αποθήκευση"));

        expect(bodiesSentTo(fake, "POST /api/students")).toEqual([{
            fullName: "Νίκος", email: "", grade: null, regionId: null,
            enrollments: [{ subjectId: 4, lessonsPerWeek: 1, groupPreference: "EITHER" }],
            preferences: [], makeup: [],
        }]);
    });

    it("says that another student has the email", async () => {
        params.id = "9";
        serve({
            "PUT /api/students/9": answer(400, {
                code: "INVALID_DATA", problems: [{ field: "email", code: "DUPLICATE" }],
            }),
        });
        await renderSignedIn(<StudentScreen />);
        await screen.findByDisplayValue("Άννα");

        await fireEvent.press(screen.getByText("Αποθήκευση"));

        expect(await screen.findByText("Άλλος μαθητής σου έχει ήδη αυτό το email.")).toBeTruthy();
        expect(router.back).not.toHaveBeenCalled();
    });

    it("shares a new personal link after asking", async () => {
        params.id = "9";
        serve({ "POST /api/students/9/answer-link": answer(200, { token: "secret" }) });
        const share = jest.spyOn(Share, "share")
            .mockResolvedValue({ action: "sharedAction", activityType: undefined });
        const alert = jest.spyOn(Alert, "alert").mockImplementation(() => undefined);
        await renderSignedIn(<StudentScreen />);
        await screen.findByDisplayValue("Άννα");

        await fireEvent.press(screen.getByText("Νέο προσωπικό link"));
        await act(async () => {
            alert.mock.calls[0]?.[2]?.find((button) => button.text === "Νέο link")?.onPress?.();
        });

        expect(share).toHaveBeenCalledWith({
            message: expect.stringContaining("https://api.test/answer#secret") as string,
        });
    });

    /** Pressing the button only asks; the answer in the question sends. */
    async function sendLinkByEmail() {
        const alert = jest.spyOn(Alert, "alert").mockImplementation(() => undefined);
        await renderSignedIn(<StudentScreen />);
        await screen.findByDisplayValue("Άννα");
        await fireEvent.changeText(screen.getByLabelText("Email"), "typing@example.gr");
        await fireEvent.press(screen.getByText("Στείλε link με email"));
        await act(async () => {
            alert.mock.calls.at(-1)?.[2]?.find((button) => button.text === "Στείλ' το")?.onPress?.();
        });
    }

    it("emails a link to the address stored, not to the one being typed", async () => {
        params.id = "9";
        serve({ "POST /api/students/9/answer-link/email": answer(202) });

        await sendLinkByEmail();

        expect(await screen.findByText("Το email φεύγει σε λίγο για το anna@example.gr."))
            .toBeTruthy();
    });

    it("says that the student did not confirm the email stored", async () => {
        params.id = "9";
        serve({ "GET /api/students": answer(200, [
            { id: 8, emailConfirmed: true }, { id: 9, emailConfirmed: false },
        ]) });
        await renderSignedIn(<StudentScreen />);
        await screen.findByDisplayValue("Άννα");
        expect(await screen.findByText(/Δεν έχει επιβεβαιώσει το email του/)).toBeTruthy();

        await fireEvent.changeText(screen.getByLabelText("Email"), "new@example.gr");

        expect(screen.queryByText(/Δεν έχει επιβεβαιώσει/)).toBeNull();
    });

    it("says what a new address needs, only while it is different", async () => {
        params.id = "9";
        serve();
        await renderSignedIn(<StudentScreen />);
        await screen.findByDisplayValue("Άννα");
        expect(screen.queryByText(/Μετά την αποθήκευση/)).toBeNull();

        await fireEvent.changeText(screen.getByLabelText("Email"), "new@example.gr");

        expect(screen.getByText(/Μετά την αποθήκευση/)).toBeTruthy();
    });

    it("says where to look and when to try again after too many links in a day", async () => {
        params.id = "9";
        serve({
            "POST /api/students/9/answer-link/email":
                answer(429, { code: "TOO_MANY_REQUESTS" }, { "Retry-After": "7200" }),
        });

        await sendLinkByEmail();

        expect(await screen.findByText(/ανεπιθύμητα.*σε 2 ώρες/)).toBeTruthy();
        expect(screen.queryByText(/φεύγει σε λίγο/)).toBeNull();
    });

    it("does not say the link left when the server refused", async () => {
        params.id = "9";
        serve({ "POST /api/students/9/answer-link/email": answer(500) });

        await sendLinkByEmail();

        expect(screen.queryByText(/φεύγει σε λίγο/)).toBeNull();
    });
});
