import { useEffect, useState } from "react";
import { Alert } from "react-native";

import { ApiError } from "../api/client";
import { TeacherProfile } from "../api/types";
import { useSession } from "../auth/session";
import { failureText } from "../texts";
import { Button, ErrorText, Paragraph, Screen, Title } from "../ui/components";

/** The first screen after signing in. The timetable and the data come here in later steps. */
export default function HomeScreen() {
    const { call, signOut } = useSession();
    const [profile, setProfile] = useState<TeacherProfile>();
    const [error, setError] = useState<string>();
    const [busy, setBusy] = useState(false);

    useEffect(() => {
        call<TeacherProfile>("GET", "/api/me")
            .then(setProfile)
            .catch((failure: unknown) => setError(failureText(failure)));
    }, [call]);

    /**
     * Signing out of this phone works even without internet: forgetting the token is enough,
     * since nobody else has it.
     */
    async function leave() {
        setBusy(true);
        try {
            await call("POST", "/api/logout");
        } catch {
            // The server's copy expires by itself; the phone forgets the token below.
        }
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
            <Title>
                {profile === undefined ? "Καλώς ήρθες" : `Καλώς ήρθες, ${profile.displayName}`}
            </Title>
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            <Paragraph>
                Εδώ θα φτιάχνεις το πρόγραμμά σου. Τα στοιχεία και το κουμπί έρχονται σύντομα.
            </Paragraph>
            <Button title="Αποσύνδεση" onPress={() => void leave()} busy={busy} secondary />
            <Button title="Αποσύνδεση από όλες τις συσκευές" onPress={askToLeaveEverywhere}
                disabled={busy} secondary />
        </Screen>
    );
}
