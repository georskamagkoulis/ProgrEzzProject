import { fireEvent, render, screen } from "@testing-library/react-native";

import SetupScreen from "../src/screens/SetupScreen";
import { router } from "../testing/router";

jest.mock("expo-router", () => jest.requireActual("../testing/router").expoRouter);

it("opens each thing a teacher sets up", async () => {
    await render(<SetupScreen />);

    for (const [title, path] of [["Οι ώρες μου", "/week"], ["Μαθήματα", "/subjects"],
        ["Οι περιοχές μου", "/regions"], ["Οι προτιμήσεις μου", "/wishes"],
        ["Διάρκεια μαθημάτων", "/durations"], ["Χρόνοι μετακίνησης", "/travel"]] as const) {
        await fireEvent.press(screen.getByText(title));
        expect(router.push).toHaveBeenLastCalledWith(path);
    }
});
