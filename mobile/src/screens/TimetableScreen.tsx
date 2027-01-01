import { router } from "expo-router";

import { useLoadOnFocus } from "../api/hooks";
import { Timetable } from "../api/types";
import { today } from "../clock";
import { timetableHtml } from "../files/timetableHtml";
import { ChangesNotice } from "../ui/ChangesNotice";
import { Button, ErrorText, Loading, Paragraph, Screen } from "../ui/components";
import { useShownDay } from "../ui/DayPicker";
import { ExportButton } from "../ui/ExportButton";
import { TimetableView } from "../ui/TimetableView";
import { WishesNotice } from "../ui/WishesNotice";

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
    const timetable = active.data;
    return (
        <Screen>
            {active.error !== undefined && <ErrorText>{active.error}</ErrorText>}
            <ChangesNotice timetable={timetable} />
            <WishesNotice timetable={timetable} />
            <Button title="Στείλε τις ώρες στους μαθητές"
                onPress={() => router.push("/hours-emails")} />
            <Button title="Ακυρώσεις" secondary onPress={() => router.push("/cancellations")} />
            {timetable.lessons.length > 0 && (
                <ExportButton name="programma" html={() => timetableHtml(timetable)}
                    excelPath="/api/timetables/active/excel" />
            )}
            <TimetableView timetable={timetable} shown={shown} />
        </Screen>
    );
}
