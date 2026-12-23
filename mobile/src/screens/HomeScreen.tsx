import { Href, router } from "expo-router";
import { useEffect, useState } from "react";
import { Alert } from "react-native";

import { startBuild, startFailureText } from "../api/build";
import { ApiError } from "../api/client";
import { useLoadOnFocus } from "../api/hooks";
import { Readiness, TeacherProfile, Timetable } from "../api/types";
import { useSession } from "../auth/session";
import { failureText, problemText, windowText } from "../texts";
import { hasNews } from "../ui/ChangesNotice";
import { Button, ErrorText, Paragraph, Screen, Title } from "../ui/components";
import { ListRow, Section } from "../ui/inputs";

/** One thing the timetable still needs, and the screen that fixes it. */
interface Missing {
    text: string;
    href: Href;
}

/** What the readiness report says, in the teacher's words, each with where to fix it. */
export function missingItems(report: Readiness): Missing[] {
    const items: Missing[] = [];
    if (report.weekMissing) {
        items.push({ text: "Δεν έχεις βάλει τις ώρες που κάνεις ιδιαίτερα.", href: "/week" });
    }
    if (report.schoolRegionMissing) {
        items.push({ text: "Λείπει η περιοχή του φροντιστηρίου.", href: "/week" });
    }
    if (report.durationsMissing) {
        items.push({ text: "Δεν έχεις βάλει πόσο κρατά ένα μάθημα.", href: "/durations" });
    }
    const trips = report.missingTravelTimes;
    const firstTrip = trips[0];
    if (firstTrip !== undefined) {
        items.push({
            text: trips.length === 1
                ? `Λείπει ο χρόνος από ${firstTrip.region} έως ${firstTrip.otherRegion}.`
                : `Λείπουν ${trips.length} χρόνοι μετακίνησης, όπως από ${firstTrip.region} `
                    + `έως ${firstTrip.otherRegion}.`,
            href: "/travel",
        });
    }
    for (const issue of report.preferences) {
        items.push({
            text: `${issue.fullName}: η ${issue.priority}η ώρα (${windowText(issue.window)}). `
                + problemText("preferences", issue.reason),
            href: { pathname: "/students/[id]", params: { id: String(issue.studentId) } },
        });
    }
    return items;
}

/** The first screen after signing in: what is missing, and where everything is set up. */
export default function HomeScreen() {
    const { call, signOut } = useSession();
    const [profile, setProfile] = useState<TeacherProfile>();
    const [error, setError] = useState<string>();
    const [busy, setBusy] = useState(false);
    const [building, setBuilding] = useState(false);
    const [buildError, setBuildError] = useState<string>();
    // Read again on every return here, since the other screens fill in what was missing.
    const readiness = useLoadOnFocus<Readiness>("/api/readiness");
    const active = useLoadOnFocus<Timetable>("/api/timetables/active", {
        absentIfNotFound: true,
    });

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

    /** Starts the build, and shows how it goes on its own screen. */
    async function build() {
        setBuilding(true);
        setBuildError(undefined);
        try {
            await startBuild(call);
            router.push("/build");
        } catch (failure) {
            setBuildError(startFailureText(failure));
            // The server found something missing that this phone did not know of yet.
            void readiness.reload();
        } finally {
            setBuilding(false);
        }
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

    const missing = readiness.data === undefined ? undefined : missingItems(readiness.data);

    return (
        <Screen>
            <Title>
                {profile === undefined ? "Καλώς ήρθες" : `Καλώς ήρθες, ${profile.displayName}`}
            </Title>
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            <Section title="Πρόγραμμα" hint={missing !== undefined && missing.length > 0
                ? "Για να φτιαχτεί πρόγραμμα, λείπουν:" : undefined}>
                {readiness.error !== undefined && <ErrorText>{readiness.error}</ErrorText>}
                {missing?.length === 0 && <Paragraph>Δεν λείπει τίποτα.</Paragraph>}
                {missing?.map((item) => (
                    <ListRow key={item.text} text={item.text} action="Διόρθωσε"
                        onAction={() => router.push(item.href)} />
                ))}
                {/* One message is enough when both fail, such as without internet. */}
                {active.error !== undefined && readiness.error === undefined && (
                    <ErrorText>{active.error}</ErrorText>
                )}
                {active.data !== undefined && (
                    <>
                        {hasNews(active.data) && (
                            <Paragraph>Άλλαξαν στοιχεία μετά το πρόγραμμά σου.</Paragraph>
                        )}
                        <Button title="Το πρόγραμμά μου"
                            onPress={() => router.push("/timetable")} />
                    </>
                )}
                <Button secondary={active.data !== undefined} busy={building}
                    title={active.data === undefined ? "Φτιάξε πρόγραμμα" : "Φτιάξε νέο πρόγραμμα"}
                    disabled={missing === undefined || missing.length > 0}
                    onPress={() => void build()} />
                {buildError !== undefined && <ErrorText>{buildError}</ErrorText>}
                <Button title="Επιλογές προγράμματος" secondary
                    onPress={() => router.push("/build")} />
            </Section>
            <Section title="Τα στοιχεία μου">
                <Button title="Μαθητές" onPress={() => router.push("/students")} />
                <Button title="Φόρμα για μαθητές" onPress={() => router.push("/form-link")} />
                <Button title="Οι ώρες μου" secondary onPress={() => router.push("/week")} />
                <Button title="Μαθήματα" secondary onPress={() => router.push("/subjects")} />
                <Button title="Διάρκεια μαθημάτων" secondary
                    onPress={() => router.push("/durations")} />
                <Button title="Χρόνοι μετακίνησης" secondary
                    onPress={() => router.push("/travel")} />
            </Section>
            <Section title="Σύνδεση">
                <Button title="Αποσύνδεση" onPress={() => void leave()} busy={busy} secondary />
                <Button title="Αποσύνδεση από όλες τις συσκευές" onPress={askToLeaveEverywhere}
                    disabled={busy} secondary />
            </Section>
        </Screen>
    );
}
