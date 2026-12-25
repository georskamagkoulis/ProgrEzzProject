import { router } from "expo-router";
import { useState } from "react";
import { Alert } from "react-native";

import { useLoadOnFocus, useSave } from "../api/hooks";
import { StudentSummary } from "../api/types";
import { useSession } from "../auth/session";
import { GRADE_NAMES } from "../texts";
import { momentText } from "../time";
import { Button, ErrorText, Loading, Notice, Paragraph, Screen } from "../ui/components";
import { CheckRow } from "../ui/inputs";

/**
 * Came by the form, and has not confirmed the email they have now. Maybe made up, but maybe
 * real: slow, not emailed because the form was flooded, or with an email the teacher corrected.
 */
function isUnconfirmed(student: StudentSummary): boolean {
    return student.fromForm && !student.emailConfirmed;
}

/**
 * Whom the button ticks. Not those in the timetable, made up or not: without them it needs
 * building again, so the teacher chooses them one by one.
 */
function isSuspect(student: StudentSummary): boolean {
    return isUnconfirmed(student) && !student.inTimetable;
}

/** What tells a made-up student from a real one, and what deleting them would cost. */
function detailsText(student: StudentSummary): string {
    return [
        `${GRADE_NAMES[student.grade]}, ${student.region}.`,
        `${student.fromForm ? "Ήρθε από τη φόρμα" : "Τον πρόσθεσες εσύ"} `
            + `${momentText(student.addedAt)}.`,
        ...(isUnconfirmed(student) ? ["Δεν έχει επιβεβαιώσει το email του."] : []),
        ...(student.inTimetable ? ["Είναι στο πρόγραμμά σου."] : []),
    ].join(" ");
}

function inTimetableText(count: number): string {
    if (count === 0) {
        return "";
    }
    return `${count === 1 ? " Ένας από αυτούς είναι" : ` ${count} από αυτούς είναι`} στο πρόγραμμά `
        + "σου, που μετά θα θέλει ξαναφτιάξιμο.";
}

/**
 * Deletes many students at once, such as after someone filled in the form with made-up names.
 * Newest first, as those came together. Nobody is ticked until the teacher asks for it.
 */
export default function DeleteStudentsScreen() {
    const { call } = useSession();
    const students = useLoadOnFocus<StudentSummary[]>("/api/students");
    const { saving, error, save, forget } = useSave();
    const [ticked, setTicked] = useState<ReadonlySet<number>>(new Set());

    if (students.data === undefined) {
        return <Loading error={students.error} onRetry={() => void students.reload()} />;
    }
    // The server gives ids in the order students are added.
    const newestFirst = [...students.data].sort((a, b) => b.id - a.id);
    // Of the list as it is now: one of those ticked may have been deleted meanwhile.
    const chosen = newestFirst.filter(({ id }) => ticked.has(id));
    const suspects = newestFirst.filter(isSuspect);

    function tick(ids: ReadonlySet<number>) {
        forget();
        setTicked(ids);
    }

    function toggle(id: number) {
        const next = new Set(ticked);
        if (!next.delete(id)) {
            next.add(id);
        }
        tick(next);
    }

    async function remove(studentIds: number[]) {
        if (await save(() => call("POST", "/api/students/deletions", { studentIds }))) {
            router.back();
        } else {
            // When the answer was lost they may be deleted: show who is really there.
            void students.reload();
        }
    }

    function askToRemove() {
        const one = chosen.length === 1;
        Alert.alert(
            one ? `Να σβηστεί ο μαθητής ${chosen[0]?.fullName};`
                : `Να σβηστούν ${chosen.length} μαθητές;`,
            `Σβήνονται όλα ${one ? "του" : "τους"} τα στοιχεία, και δεν γυρίζουν πίσω.`
                + (one && chosen[0]?.inTimetable
                    ? " Είναι στο πρόγραμμά σου, που μετά θα θέλει ξαναφτιάξιμο."
                    : inTimetableText(one ? 0
                        : chosen.filter(({ inTimetable }) => inTimetable).length)),
            [
                { text: "Όχι", style: "cancel" },
                {
                    text: one ? "Σβήσ' τον" : "Σβήσ' τους", style: "destructive",
                    onPress: () => void remove(chosen.map(({ id }) => id)),
                },
            ],
        );
    }

    return (
        <Screen footer={<>
            {/* Any tick clears the error: with nobody left ticked, all of them are gone. */}
            {error !== undefined && (chosen.length > 0 ? <ErrorText>{error}</ErrorText>
                : <Notice>Οι μαθητές που διάλεξες έχουν σβηστεί.</Notice>)}
            <Button title={deleteTitle(chosen.length)} onPress={askToRemove} busy={saving}
                disabled={chosen.length === 0} />
        </>}>
            {students.error !== undefined && <ErrorText>{students.error}</ErrorText>}
            <Paragraph>
                {newestFirst.length === 0 ? "Δεν έχεις μαθητές."
                    : "Διάλεξε ποιους θέλεις να σβήσεις. Πρώτοι είναι οι πιο πρόσφατοι."}
            </Paragraph>
            {suspects.length > 0 && (
                <>
                    <Button title={`Διάλεξε όσους δεν επιβεβαίωσαν (${suspects.length})`}
                        secondary disabled={saving}
                        onPress={() => tick(new Set([
                            ...ticked, ...suspects.map(({ id }) => id),
                        ]))} />
                    <Paragraph>
                        Κάποιοι από αυτούς μπορεί να είναι πραγματικοί μαθητές που δεν επιβεβαίωσαν
                        ακόμα το email τους. Δες τα ονόματα πριν σβήσεις. Όσους
                        είναι στο πρόγραμμά σου τους διαλέγεις εσύ, έναν έναν.
                    </Paragraph>
                </>
            )}
            {chosen.length > 0 && (
                <Button title="Μη διαλέξεις κανέναν" secondary disabled={saving}
                    onPress={() => tick(new Set())} />
            )}
            {newestFirst.map((student) => (
                <CheckRow key={student.id} title={student.fullName} details={detailsText(student)}
                    checked={ticked.has(student.id)} disabled={saving}
                    onToggle={() => toggle(student.id)} />
            ))}
        </Screen>
    );
}

function deleteTitle(count: number): string {
    if (count === 0) {
        return "Δεν διάλεξες κανέναν";
    }
    return count === 1 ? "Σβήσε 1 μαθητή" : `Σβήσε ${count} μαθητές`;
}
