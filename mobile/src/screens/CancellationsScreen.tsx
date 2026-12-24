import { router } from "expo-router";
import { useCallback, useState } from "react";
import { Alert } from "react-native";

import { useLoadOnFocus } from "../api/hooks";
import { TeachingWeek, TimetableLesson } from "../api/types";
import { CancelFailure, Proposal, useCancel } from "../api/useCancel";
import { missingItems } from "../missing";
import { datedSlotText, DAY_NAMES, weekDates, weekText } from "../texts";
import { dateOf, datePlus } from "../time";
import { Button, ErrorText, Loading, Paragraph, Screen, Title } from "../ui/components";
import { ListRow, Section } from "../ui/inputs";
import { LessonCard, lessonsByDay } from "../ui/TimetableView";
import { ChangeList, NotHeldList, whoText } from "../ui/WeekChanges";

/** Emails leave only when the teacher asks for it. */
const TELL_THEM = "Οι μαθητές δεν ειδοποιούνται μόνοι τους. Μετά, πάτησε «Στείλε τις αλλαγές "
    + "στους μαθητές».";

/** Asks whether the lesson is to be made up; a third button leaves everything as it is. */
function askHow(lesson: TimetableLesson, weekStart: string,
    onAnswer: (makeUp: boolean) => void) {
    const group = lesson.students.length > 1
        ? " Ακυρώνεται για όλη την ομάδα. Αν λείπει μόνο ένας μαθητής και οι άλλοι κάνουν "
            + "μάθημα, δεν χρειάζεται ακύρωση."
        : "";
    Alert.alert("Να αναπληρωθεί;",
        `${whoText(lesson)}, ${datedSlotText(weekStart, lesson)}.${group}`, [
            { text: "Όχι, άσ' το", style: "cancel" },
            { text: "Χωρίς αναπλήρωση", onPress: () => onAnswer(false) },
            { text: "Με αναπλήρωση", onPress: () => onAnswer(true) },
        ], { cancelable: true });
}

function Failure({ failure, onFix }: {
    failure: CancelFailure | undefined;
    /** The teacher goes to fill in what is missing: the message will not hold after that. */
    onFix: () => void;
}) {
    if (failure === undefined) {
        return null;
    }
    // A preference that no longer fits stops a new timetable, not a cancellation.
    const missing = failure.missing === undefined ? []
        : missingItems({ ...failure.missing, preferences: [] });
    return (
        <>
            <ErrorText>{failure.text}</ErrorText>
            {missing.map((item) => (
                <ListRow key={item.text} text={item.text} action="Διόρθωσε"
                    onAction={() => {
                        onFix();
                        router.push(item.href);
                    }} />
            ))}
        </>
    );
}

/** What would change, for the teacher to accept or leave. */
function ProposalScreen({ proposal, cancelling }: {
    proposal: Proposal;
    cancelling: ReturnType<typeof useCancel>;
}) {
    const { week, cancelled, makeUp } = proposal;
    const { weekStart, makeUps, moves, noMakeUp } = week;
    return (
        <Screen>
            <Title>Να γίνει έτσι;</Title>
            <Paragraph>Τίποτα δεν έχει αλλάξει ακόμα.</Paragraph>
            {!makeUp && (
                <NotHeldList title="Δεν θα γίνει" weekStart={weekStart} lessons={[cancelled]} />
            )}
            <NotHeldList title="Δεν βρέθηκε ώρα για αναπλήρωση" weekStart={weekStart}
                lessons={noMakeUp}
                hint="Αν συνεχίσεις, το μάθημα θα χαθεί για αυτή τη φορά." />
            <ChangeList title="Αναπλήρωση" weekStart={weekStart} changes={makeUps} />
            <ChangeList title="Αλλάζουν ώρα και αυτά" weekStart={weekStart} changes={moves} />
            {moves.length === 0 && <Paragraph>Κανένα άλλο μάθημα δεν αλλάζει ώρα.</Paragraph>}
            <Paragraph>{TELL_THEM}</Paragraph>
            <Button title="Ναι, να γίνει" busy={cancelling.busy}
                onPress={() => void cancelling.confirm(proposal)} />
            <Button title="Όχι, άσ' το όπως ήταν" secondary disabled={cancelling.busy}
                onPress={cancelling.drop} />
        </Screen>
    );
}

/** The changes already confirmed for the week, and the way to take them all back. */
function Confirmed({ week, cancelling }: {
    week: TeachingWeek;
    cancelling: ReturnType<typeof useCancel>;
}) {
    const { weekStart, makeUps, moves, notHeld, canUndo } = week;
    if (makeUps.length + moves.length + notHeld.length === 0) {
        return null;
    }
    function askToUndo() {
        Alert.alert(`Να γυρίσει όπως ήταν η ${weekDates(weekStart)};`,
            "Βγαίνουν όλες οι αλλαγές της μαζί. Αν τις έχεις στείλει ή "
                + "πει στους μαθητές, πρέπει να τους ενημερώσεις ξανά.", [
                { text: "Όχι", style: "cancel" },
                { text: "Ναι, όπως ήταν", style: "destructive",
                    onPress: () => void cancelling.undo(weekStart) },
            ]);
    }
    return (
        <>
            <NotHeldList title="Δεν γίνονται" weekStart={weekStart} lessons={notHeld} />
            <ChangeList title="Αναπληρώσεις" weekStart={weekStart} changes={makeUps} />
            <ChangeList title="Άλλαξαν ώρα" weekStart={weekStart} changes={moves} />
            {canUndo
                ? <Button title="Γύρνα την εβδομάδα όπως ήταν" secondary
                    disabled={cancelling.busy} onPress={askToUndo} />
                : <Paragraph>
                    Οι αλλαγές δεν γυρίζουν πια πίσω: ήρθε η ώρα κάποιου από αυτά τα μαθήματα.
                </Paragraph>}
        </>
    );
}

/** Why no lesson has a button, if none has; nothing while some can still be cancelled. */
function limitText(week: TeachingWeek): string | undefined {
    if (week.lessons.length === 0) {
        return "Η εβδομάδα δεν έχει μαθήματα.";
    }
    if (week.lessons.every((lesson) => week.begunLessonIds.includes(lesson.id))) {
        return "Όλα τα μαθήματα της εβδομάδας έχουν ήδη ξεκινήσει ή γίνει.";
    }
    return week.cancellationsLeft <= 0
        ? "Η εβδομάδα έχει ήδη δύο ακυρώσεις. Παραπάνω δεν γίνονται."
        : undefined;
}

/** The lessons of a week as they take place, each with a button to cancel it. */
function WeekLessons({ week, cancelling }: {
    week: TeachingWeek;
    cancelling: ReturnType<typeof useCancel>;
}) {
    const madeUp = new Set(week.makeUps.map(({ lesson }) => lesson.id));
    const moved = new Set(week.moves.map(({ lesson }) => lesson.id));
    const markOf = (id: number) => (madeUp.has(id) ? "Αναπλήρωση"
        : moved.has(id) ? "Άλλαξε ώρα" : undefined);
    const canCancel = (lesson: TimetableLesson) => week.cancellationsLeft > 0
        && !week.begunLessonIds.includes(lesson.id);
    return lessonsByDay(week.lessons).map(([day, lessons]) => (
        <Section key={day} title={`${DAY_NAMES[day]} ${dateOf(week.weekStart, day)}`}>
            {lessons.map((lesson) => (
                <LessonCard key={lesson.id} lesson={lesson} mark={markOf(lesson.id)}>
                    {canCancel(lesson) && (
                        <Button title="Ακύρωση" secondary disabled={cancelling.busy}
                            busy={cancelling.proposingId === lesson.id}
                            label={`Ακύρωση: ${datedSlotText(week.weekStart, lesson)} · `
                                + whoText(lesson)}
                            onPress={() => askHow(lesson, week.weekStart, (makeUp) =>
                                void cancelling.propose(week.weekStart, lesson, makeUp))} />
                    )}
                    {cancelling.failure?.lessonId === lesson.id && (
                        <Failure failure={cancelling.failure} onFix={cancelling.forget} />
                    )}
                </LessonCard>
            ))}
        </Section>
    ));
}

/**
 * One week of the timetable in use, this one first: cancel a lesson, see what the server
 * proposes, and confirm it for that week only. The timetable itself never changes here.
 */
export default function CancellationsScreen() {
    const [shownStart, setShownStart] = useState<string>();
    const current = useLoadOnFocus<TeachingWeek>("/api/weeks/current", {
        absentIfNotFound: true,
    });
    const other = useLoadOnFocus<TeachingWeek>(
        shownStart === undefined ? null : `/api/weeks/${shownStart}`);
    const { reload: reloadCurrent } = current;
    const { reload: reloadOther } = other;
    const cancelling = useCancel(useCallback(async () => {
        const read = await Promise.all([reloadCurrent(), reloadOther()]);
        return read.every(Boolean);
    }, [reloadCurrent, reloadOther]));

    if (cancelling.unread !== undefined) {
        return <Loading error={cancelling.unread} onRetry={() => void cancelling.readAgain()} />;
    }
    if (current.absent) {
        return (
            <Screen>
                <Paragraph>Δεν έχεις διαλέξει πρόγραμμα ακόμα.</Paragraph>
                <Button title="Επιλογές προγράμματος" onPress={() => router.push("/build")} />
            </Screen>
        );
    }
    const shown = shownStart === undefined ? current : other;
    const week = shown.data;
    // Never a week under the name of another, such as the last one when the next is not read.
    if (current.data === undefined || week === undefined
        || (shownStart !== undefined && week.weekStart !== shownStart)) {
        return <Loading error={current.data === undefined ? current.error : shown.error}
            onRetry={() => void Promise.all([reloadCurrent(), reloadOther()])} />;
    }
    if (cancelling.proposal !== undefined) {
        // A key of its own: it opens at its top, not where the teacher had scrolled.
        return <ProposalScreen key="proposal" proposal={cancelling.proposal}
            cancelling={cancelling} />;
    }
    const thisWeek = current.data.weekStart;
    const limit = limitText(week);
    const besideItsLesson = week.lessons
        .some((lesson) => lesson.id === cancelling.failure?.lessonId);

    function show(weekStart: string) {
        cancelling.forget();
        setShownStart(weekStart === thisWeek ? undefined : weekStart);
    }

    return (
        <Screen key={week.weekStart}>
            <Title>{weekText(week.weekStart, thisWeek)}</Title>
            <Button title="Επόμενη εβδομάδα" secondary disabled={cancelling.busy}
                onPress={() => show(datePlus(week.weekStart, 7))} />
            {week.weekStart > thisWeek && (
                <Button title="Προηγούμενη εβδομάδα" secondary disabled={cancelling.busy}
                    onPress={() => show(datePlus(week.weekStart, -7))} />
            )}
            {shown.error !== undefined && <ErrorText>{shown.error}</ErrorText>}
            {!besideItsLesson && (
                <Failure failure={cancelling.failure} onFix={cancelling.forget} />
            )}
            <Confirmed week={week} cancelling={cancelling} />
            {/* Without changes too: those taken back may have been told. */}
            <Button title="Στείλε τις αλλαγές στους μαθητές" secondary disabled={cancelling.busy}
                onPress={() => router.push("/week-emails")} />
            {limit !== undefined && <Paragraph>{limit}</Paragraph>}
            <WeekLessons week={week} cancelling={cancelling} />
        </Screen>
    );
}
