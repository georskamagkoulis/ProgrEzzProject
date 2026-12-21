import { ReactElement } from "react";
import { render, screen } from "@testing-library/react-native";

import { SessionProvider, useSession } from "../src/auth/session";
import { deleteToken, loadToken, saveToken } from "../src/auth/tokenStore";

/**
 * Shows a screen as app/_layout.tsx would: once the saved token has been read. The test file
 * must mock "../src/auth/tokenStore" and "../src/config".
 */
export async function renderSignedIn(element: ReactElement) {
    jest.mocked(loadToken).mockResolvedValue("the-token");
    jest.mocked(saveToken).mockResolvedValue();
    jest.mocked(deleteToken).mockResolvedValue();
    function Gate() {
        return useSession().signedIn ? element : null;
    }
    await render(<SessionProvider><Gate /></SessionProvider>);
    return screen;
}
