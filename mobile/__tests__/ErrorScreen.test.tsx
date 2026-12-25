import { fireEvent, render, screen } from "@testing-library/react-native";

import { ErrorScreen } from "../src/screens/ErrorScreen";

describe("ErrorScreen", () => {
    it("never shows the error itself, and lets the teacher try again", async () => {
        const retry = jest.fn().mockResolvedValue(undefined);
        await render(<ErrorScreen error={new TypeError("x is undefined")} retry={retry} />);

        expect(await screen.findByText(/Κάτι πήγε στραβά στην εφαρμογή/)).toBeTruthy();
        expect(screen.queryByText(/undefined/)).toBeNull();

        await fireEvent.press(screen.getByText("Δοκίμασε ξανά"));
        expect(retry).toHaveBeenCalled();
    });
});
