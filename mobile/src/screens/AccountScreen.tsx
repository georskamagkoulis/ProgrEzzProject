import { useState } from "react";
import { Alert } from "react-native";

import { ApiError } from "../api/client";
import { useSession } from "../auth/session";
import { failureText } from "../texts";
import { Button, ErrorText, Screen } from "../ui/components";

/** Signing out, of this phone or of every one. */
export default function AccountScreen() {
    const { call, signOut } = useSession();
    const [error, setError] = useState<string>();
    const [busy, setBusy] = useState(false);

    /**
     * Signing out of this phone never waits for the network: the teacher may hand the phone to
     * someone right after. The request leaves with the token before the phone forgets it, and if
     * it is lost, the server's copy expires by itself.
     */
    async function leave() {
        setBusy(true);
        call("POST", "/api/logout").catch(() => undefined);
        await signOut();
    }

    /**
     * Signing out everywhere is done by the server only. When it fails, the token stays, so
     * the teacher sees why and can try again; a 401 means this phone was signed out already,
     * and call() takes the app back to the sign-in screen.
     */
    async function leaveEverywhere() {
        setBusy(true);
        setError(undefined);
        try {
            await call("POST", "/api/logout/everywhere");
        } catch (failure) {
            if (!(failure instanceof ApiError && failure.signedOut)) {
                setError(`Δεν έγινε η αποσύνδεση παντού. ${failureText(failure)}`);
                setBusy(false);
            }
            return;
        }
        await signOut();
    }

    function askToLeaveEverywhere() {
        Alert.alert(
            "Αποσύνδεση παντού;",
            "Θα χρειαστεί νέος κωδικός σε κάθε συσκευή σου, και σε αυτήν. Χρήσιμο αν χάθηκε "
                + "ένα κινητό.",
            [
                { text: "Όχι", style: "cancel" },
                {
                    text: "Αποσύνδεση παντού",
                    style: "destructive",
                    onPress: () => void leaveEverywhere(),
                },
            ],
        );
    }

    return (
        <Screen>
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            <Button title="Αποσύνδεση" onPress={() => void leave()} busy={busy} secondary />
            <Button title="Αποσύνδεση από όλες τις συσκευές" onPress={askToLeaveEverywhere}
                disabled={busy} secondary />
        </Screen>
    );
}
