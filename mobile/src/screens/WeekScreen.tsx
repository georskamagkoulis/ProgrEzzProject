import { router } from "expo-router";
import { useState } from "react";

import { useLoad, useSave } from "../api/hooks";
import { Region, Week, Window } from "../api/types";
import { useSession } from "../auth/session";
import { shortWindow } from "../time";
import { Button, ErrorText, Loading, Paragraph, Screen } from "../ui/components";
import { RegionPicker } from "../ui/RegionPicker";
import { Section } from "../ui/inputs";
import { WindowList } from "../ui/WindowList";

/** The teacher's week: when they teach, the tutoring school's hours, and spare hours. */
export default function WeekScreen() {
    const week = useLoad<Week>("/api/week");
    const regions = useLoad<Region[]>("/api/regions");
    if (week.data === undefined || regions.data === undefined) {
        return <Loading error={week.error ?? regions.error}
            onRetry={() => void Promise.all([week.reload(), regions.reload()])} />;
    }
    return <WeekEditor saved={week.data} regions={regions.data} />;
}

function WeekEditor({ saved, regions }: { saved: Week; regions: Region[] }) {
    const { call } = useSession();
    const { saving, problems, error, save, forget } = useSave();
    const [work, setWork] = useState<Window[]>(saved.work.map(shortWindow));
    const [blocked, setBlocked] = useState<Window[]>(saved.blocked.map(shortWindow));
    const [makeup, setMakeup] = useState<Window[]>(saved.makeup.map(shortWindow));
    const [schoolRegionId, setSchoolRegionId] = useState(saved.schoolRegionId);

    /** Every edit makes the server's last problems out of date. */
    function edited<T>(set: (value: T) => void) {
        return (value: T) => {
            forget();
            set(value);
        };
    }

    async function store() {
        // The whole week at once, as the server replaces it.
        const done = await save(() => call("PUT", "/api/week",
            { work, blocked, makeup, schoolRegionId }));
        if (done) {
            router.back();
        }
    }

    return (
        <Screen>
            <Paragraph>
                Βάλε τις ώρες σου όπως είναι κάθε εβδομάδα. Οι αλλαγές μετρούν όταν πατήσεις
                «Αποθήκευση».
            </Paragraph>
            <WindowList title="Ώρες για ιδιαίτερα" list="work" windows={work}
                onChange={edited(setWork)} problems={problems}
                hint="Μέσα σε αυτές τις ώρες μπαίνουν τα μαθήματα."
                empty="Δεν έχεις βάλει ακόμα ώρες." />
            <WindowList title="Ώρες φροντιστηρίου" list="blocked" windows={blocked}
                onChange={edited(setBlocked)} step={15} problems={problems}
                hint={"Αν δουλεύεις και σε φροντιστήριο. Το πρόγραμμα υπολογίζει και τη "
                    + "διαδρομή ως εκεί."}
                empty="Καμία ώρα φροντιστηρίου." />
            {(blocked.length > 0 || schoolRegionId !== null) && (
                <Section title="Περιοχή φροντιστηρίου">
                    <RegionPicker label="Περιοχή" regions={regions} value={schoolRegionId}
                        onChange={edited(setSchoolRegionId)} error={problems.schoolRegionId} />
                </Section>
            )}
            <WindowList title="Ώρες για αναπληρώσεις" list="makeup" windows={makeup}
                onChange={edited(setMakeup)} problems={problems}
                hint={"Ελεύθερες ώρες, μόνο για μαθήματα που ακυρώθηκαν. Δεν πρέπει να πέφτουν "
                    + "πάνω στις άλλες σου ώρες."}
                empty="Καμία ώρα για αναπληρώσεις." />
            {error !== undefined && <ErrorText>{error}</ErrorText>}
            <Button title="Αποθήκευση" onPress={() => void store()} busy={saving} />
        </Screen>
    );
}
