import { router } from "expo-router";

import { useLoadOnFocus } from "../api/hooks";
import { Readiness, TeacherProfile, Timetable, UnsentEmail } from "../api/types";
import { missingItems } from "../missing";
import { hasNews } from "../ui/ChangesNotice";
import { Card, ErrorText, Screen, Title } from "../ui/components";
import { UnsentNotice } from "../ui/UnsentNotice";

/**
 * The line of the timetable's card, and whether it asks the teacher to do something. None is
 * true only once the server said that there is no timetable: while it is not known, such as
 * without internet, the line must not say so.
 */
function scheduleNews(readiness?: Readiness, active?: Timetable, none = false) {
    const missing = readiness === undefined ? 0 : missingItems(readiness).length;
    if (missing > 0) {
        return {
            details: (missing === 1 ? "Λείπει 1 στοιχείο" : `Λείπουν ${missing} στοιχεία`)
                + (none ? " για να φτιαχτεί" : " για νέο πρόγραμμα"),
            attention: true,
        };
    }
    if (active !== undefined && hasNews(active)) {
        return { details: "Άλλαξαν στοιχεία μετά το πρόγραμμά σου", attention: true };
    }
    return {
        details: none ? "Φτιάξε το και διάλεξε" : "Οι ώρες σου, ακυρώσεις, νέο πρόγραμμα",
        attention: false,
    };
}

/** The first screen after signing in: a few cards, each opening everything about one thing. */
export default function HomeScreen() {
    // Read again on every return here, since the other screens fill in what was missing.
    const profile = useLoadOnFocus<TeacherProfile>("/api/me");
    const readiness = useLoadOnFocus<Readiness>("/api/readiness");
    const active = useLoadOnFocus<Timetable>("/api/timetables/active", {
        absentIfNotFound: true,
    });
    const unsent = useLoadOnFocus<UnsentEmail[]>("/api/emails/unsent");

    // One message is enough when several fail, such as without internet.
    const problem = profile.error ?? readiness.error ?? active.error ?? unsent.error;

    return (
        <Screen>
            <Title>
                {profile.data === undefined ? "Καλώς ήρθες"
                    : `Καλώς ήρθες, ${profile.data.displayName}`}
            </Title>
            {problem !== undefined && <ErrorText>{problem}</ErrorText>}
            <Card title="Πρόγραμμα" {...scheduleNews(readiness.data, active.data, active.absent)}
                onPress={() => router.push("/schedule")} />
            <Card title="Μαθητές" details="Η λίστα σου, και η φόρμα που συμπληρώνουν"
                onPress={() => router.push("/students")} />
            <Card title="Ώρες και μαθήματα" details="Πότε και τι διδάσκεις, διάρκειες, διαδρομές"
                onPress={() => router.push("/setup")} />
            {unsent.data !== undefined && <UnsentNotice emails={unsent.data} />}
            <Card title="Λογαριασμός" details="Αποσύνδεση"
                onPress={() => router.push("/account")} />
        </Screen>
    );
}
