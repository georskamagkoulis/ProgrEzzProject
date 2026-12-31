import { ReactNode } from "react";
import { StyleSheet, Text, View } from "react-native";

import { Timetable, TimetableLesson } from "../api/types";
import { DAY_NAMES, lessonsText } from "../texts";
import { minutesOf, timeOf } from "../time";
import { Paragraph } from "./components";
import { DayPicker, ShownDay } from "./DayPicker";
import { Section } from "./inputs";
import { colors, sizes } from "./theme";

/**
 * The lessons of one day in order of time, under the days to pick from. dayTitle is the
 * heading, for a week with dates; the lessons in marks stand out, and so do their days.
 */
export function DayLessons({ lessons, shown, dayTitle = DAY_NAMES[shown.day], marks, children }: {
    lessons: TimetableLesson[];
    shown: ShownDay;
    dayTitle?: string;
    marks: Map<number, string>;
    /** What goes under a lesson, such as its buttons. */
    children?: (lesson: TimetableLesson) => ReactNode;
}) {
    const ofDay = lessons
        .filter((lesson) => lesson.day === shown.day)
        .sort((a, b) => minutesOf(a.start) - minutesOf(b.start));
    return (
        <>
            <DayPicker lessons={lessons} marked={new Set(marks.keys())} shown={shown} />
            <Section title={dayTitle}>
                {ofDay.length === 0 && <Paragraph>Κανένα μάθημα.</Paragraph>}
                {ofDay.map((lesson) => (
                    <LessonCard key={lesson.id} lesson={lesson} mark={marks.get(lesson.id)}>
                        {children?.(lesson)}
                    </LessonCard>
                ))}
            </Section>
        </>
    );
}

/** "16:00–17:00 · Αρχαία". */
function lessonTitle(lesson: TimetableLesson): string {
    return `${timeOf(minutesOf(lesson.start))}–${timeOf(minutesOf(lesson.end))} · `
        + lesson.subject;
}

/** One lesson: when, who, where. mark is said first and stands out, such as "moved". */
function LessonCard({ lesson, mark, children }: {
    lesson: TimetableLesson;
    mark?: string;
    children?: ReactNode;
}) {
    return (
        <View style={[styles.card, mark !== undefined && styles.changed]}>
            {/* Read as one; the buttons stay outside, or a screen reader could not reach them. */}
            <View style={styles.about} accessible>
                {mark !== undefined && <Text style={styles.mark}>{mark}</Text>}
                <Text style={styles.cardTitle}>{lessonTitle(lesson)}</Text>
                <Text style={styles.text}>
                    {lesson.students.map((seat) => seat.fullName).join(", ")}
                </Text>
                <Text style={styles.muted}>{`Στο σπίτι: ${lesson.host}, ${lesson.region}`}</Text>
            </View>
            {children}
        </View>
    );
}

/**
 * A timetable, one day at a time, and what did not fit. A lesson that today's data no longer
 * matches is marked. actions() gives what goes under a lesson, such as its buttons.
 */
export function TimetableView({ timetable, shown, actions }: {
    timetable: Timetable;
    shown: ShownDay;
    actions?: (lesson: TimetableLesson) => ReactNode;
}) {
    const marks = new Map(timetable.changes
        .flatMap((change) => change.lessonIds.map((id) => [id, "Άλλαξαν στοιχεία"] as const)));
    return (
        <>
            {timetable.lessons.length === 0
                ? <Paragraph>Το πρόγραμμα δεν έχει μαθήματα.</Paragraph>
                : <DayLessons lessons={timetable.lessons} shown={shown} marks={marks}>
                    {actions}
                </DayLessons>}
            {timetable.gaps.length > 0 && (
                <Section title="Δεν χώρεσαν"
                    hint="Δεν βρέθηκε ώρα μέσα στις προτιμήσεις τους.">
                    {timetable.gaps.map((gap) => (
                        <Text key={`${gap.studentId} ${gap.subject}`} style={styles.text}>
                            {`${gap.fullName}: ${gap.subject}, ${lessonsText(gap.missingLessons)}`}
                        </Text>
                    ))}
                </Section>
            )}
        </>
    );
}

const styles = StyleSheet.create({
    card: {
        borderWidth: 1, borderColor: colors.border, borderRadius: sizes.radius, padding: 12,
        gap: 4,
    },
    about: { gap: 4 },
    changed: { borderColor: colors.text, borderWidth: 3 },
    mark: { fontSize: sizes.text, fontWeight: "700", color: colors.text },
    cardTitle: { fontSize: sizes.text + 2, fontWeight: "700", color: colors.text },
    text: { fontSize: sizes.text, color: colors.text },
    muted: { fontSize: sizes.text, color: colors.muted },
});
