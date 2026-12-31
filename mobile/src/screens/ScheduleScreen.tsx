import { router } from "expo-router";
import { useState } from "react";

import { startBuild, startFailureText } from "../api/build";
import { useLoadOnFocus } from "../api/hooks";
import { Readiness, Timetable } from "../api/types";
import { useSession } from "../auth/session";
import { missingItems } from "../missing";
import { hasNews } from "../ui/ChangesNotice";
import { Button, Card, ErrorText, Loading, Paragraph, Screen } from "../ui/components";
import { ListRow, Section } from "../ui/inputs";

/** Everything about the timetable: what it still needs, making it, and the one in use. */
export default function ScheduleScreen() {
    const { call } = useSession();
    const [building, setBuilding] = useState(false);
    const [buildError, setBuildError] = useState<string>();
    // Read again on every return here, since the other screens fill in what was missing.
    const readiness = useLoadOnFocus<Readiness>("/api/readiness");
    const active = useLoadOnFocus<Timetable>("/api/timetables/active", {
        absentIfNotFound: true,
    });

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

    // Both, before anything shows: cards that come in late would move the button that starts a
    // build under the teacher's finger.
    if (readiness.data === undefined || (active.data === undefined && !active.absent)) {
        return <Loading error={readiness.error ?? active.error}
            onRetry={() => void Promise.all([readiness.reload(), active.reload()])} />;
    }
    const missing = missingItems(readiness.data);

    return (
        <Screen>
            {readiness.error !== undefined && <ErrorText>{readiness.error}</ErrorText>}
            {/* One message is enough when both fail, such as without internet. */}
            {active.error !== undefined && readiness.error === undefined && (
                <ErrorText>{active.error}</ErrorText>
            )}
            {missing.length > 0 && (
                <Section title="Τι λείπει" hint="Για να φτιαχτεί πρόγραμμα, χρειάζονται:">
                    {missing.map((item) => (
                        <ListRow key={item.text} text={item.text} action="Διόρθωσε"
                            onAction={() => router.push(item.href)} />
                    ))}
                </Section>
            )}
            {active.data !== undefined && (
                <>
                    {hasNews(active.data) && (
                        <Paragraph>Άλλαξαν στοιχεία μετά το πρόγραμμά σου.</Paragraph>
                    )}
                    <Card title="Το πρόγραμμά μου" details="Ανά μέρα, και email με τις ώρες"
                        onPress={() => router.push("/timetable")} />
                    <Card title="Ακυρώσεις" details="Όταν ένα μάθημα δεν γίνεται μια εβδομάδα"
                        onPress={() => router.push("/cancellations")} />
                </>
            )}
            <Button secondary={active.data !== undefined} busy={building}
                title={active.data === undefined ? "Φτιάξε πρόγραμμα" : "Φτιάξε νέο πρόγραμμα"}
                disabled={missing.length > 0}
                onPress={() => void build()} />
            {buildError !== undefined && <ErrorText>{buildError}</ErrorText>}
            <Card title="Επιλογές προγράμματος" details="Όσα έφτιαξες τελευταία, για να διαλέξεις"
                onPress={() => router.push("/build")} />
        </Screen>
    );
}
