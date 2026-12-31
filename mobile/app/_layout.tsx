import { Stack } from "expo-router";
import { StatusBar } from "expo-status-bar";
import { useEffect } from "react";

import { SessionProvider, useSession } from "../src/auth/session";
import { clearExports } from "../src/files/share";
import { colors, sizes } from "../src/ui/theme";

/** Without it, a fault while a screen is drawn would close the app of a release build. */
export { ErrorScreen as ErrorBoundary } from "../src/screens/ErrorScreen";

export default function RootLayout() {
    return (
        <SessionProvider>
            <StatusBar style="dark" />
            <Screens />
        </SessionProvider>
    );
}

/**
 * Only the sign-in screen without a token; every screen of the teacher's group only with
 * one. A screen added to app/(teacher)/ is protected by being there.
 */
function Screens() {
    const { loading, signedIn } = useSession();
    // At the start, and as a teacher signs in or out: no names of students stay behind.
    useEffect(clearExports, [signedIn]);
    if (loading) {
        // Reading the Keychain takes a moment; nothing is shown meanwhile.
        return null;
    }
    return (
        <Stack screenOptions={{
            headerStyle: { backgroundColor: colors.background },
            headerTintColor: colors.text,
            headerTitleStyle: { fontSize: sizes.text + 2 },
            contentStyle: { backgroundColor: colors.background },
        }}>
            <Stack.Protected guard={signedIn}>
                <Stack.Screen name="(teacher)" options={{ headerShown: false }} />
            </Stack.Protected>
            <Stack.Protected guard={!signedIn}>
                <Stack.Screen name="login" options={{ title: "Σύνδεση" }} />
            </Stack.Protected>
        </Stack>
    );
}
