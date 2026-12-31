import { router } from "expo-router";

import { useLoadOnFocus } from "../api/hooks";
import { Timetable } from "../api/types";
import { today } from "../clock";
import { ChangesNotice } from "../ui/ChangesNotice";
import { Button, ErrorText, Loading, Paragraph, Screen } from "../ui/components";
import { useShownDay } from "../ui/DayPicker";
import { TimetableView } from "../ui/TimetableView";

/**
 * The timetable in use, today first, with what changed since it was built. Read again on every
 * return here, since the other screens change the data it is compared with.
 */
export default function TimetableScreen() {
    const active = useLoadOnFocus<Timetable>("/api/timetables/active", {
        absentIfNotFound: true,
    });
    const shown = useShownDay(active.data?.lessons ?? [], today());

    if (active.absent) {
        return (
            <Screen>
                <Paragraph>Δεν έχεις διαλέξει πρόγραμμα ακόμα.</Paragraph>
                <Button title="Επιλογές προγράμματος" onPress={() => router.push("/build")} />
            </Screen>
        );
    }
    if (active.data === undefined) {
        return <Loading error={active.error} onRetry={() => void active.reload()} />;
    }
    return (
        <Screen>
            {active.error !== undefined && <ErrorText>{active.error}</ErrorText>}
            <ChangesNotice timetable={active.data} />
            <Button title="Στείλε τις ώρες στους μαθητές"
                onPress={() => router.push("/hours-emails")} />
            <Button title="Ακυρώσεις" secondary onPress={() => router.push("/cancellations")} />
            <TimetableView timetable={active.data} shown={shown} />
        </Screen>
    );
}
